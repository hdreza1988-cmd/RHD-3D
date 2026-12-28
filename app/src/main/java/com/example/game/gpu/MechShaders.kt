package com.example.game.gpu

/**
 * GLSL ES 1.00 shaders for genuine GPU-rendered volumetric 3D mech meshes with
 * hardware depth buffering, perspective-correct surface interpolation, and
 * physically inspired metallic/roughness material response.
 */
object MechShaders {

    const val VERTEX_SHADER: String = """
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        attribute vec4 aMaterial;

        uniform mat4 uViewProj;
        uniform mat4 uBoneModel;
        uniform mat3 uWorldRot;

        varying vec3 vWorldNormal;
        varying vec3 vColor;
        varying vec4 vMat;

        void main() {
            vec4 localPos = uBoneModel * vec4(aPosition, 1.0);
            mat3 boneRot = mat3(uBoneModel[0].xyz, uBoneModel[1].xyz, uBoneModel[2].xyz);
            vWorldNormal = normalize(uWorldRot * (boneRot * aNormal));
            vColor = aColor;
            vMat = aMaterial;
            gl_Position = uViewProj * localPos;
        }
    """

    const val FRAGMENT_SHADER: String = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        varying vec3 vWorldNormal;
        varying vec3 vColor;
        varying vec4 vMat;

        uniform vec3 uLightDir;
        uniform vec3 uViewDir;
        uniform vec3 uLightTint;
        uniform float uNightFactor;

        void main() {
            vec3 N = normalize(vWorldNormal);
            vec3 V = normalize(uViewDir);
            vec3 L = normalize(uLightDir);
            vec3 H = normalize(L + V);

            // Convert sRGB vertex albedo -> linear space
            vec3 albedo = pow(clamp(vColor, 0.0, 1.0), vec3(2.2));
            float metallic = clamp(vMat.x, 0.0, 1.0);
            float roughness = clamp(vMat.y, 0.06, 0.96);
            float ao = clamp(vMat.z, 0.35, 1.15);
            float emissive = clamp(vMat.w, 0.0, 1.0);

            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.02);
            float NdotH = max(dot(N, H), 0.0);
            float HdotV = max(dot(H, V), 0.0);

            // Restrained GGX microfacet specular + Schlick Fresnel
            float alpha = roughness * roughness;
            float a2 = alpha * alpha;
            float denom = (NdotH * NdotH) * (a2 - 1.0) + 1.0;
            float D = a2 / max(3.14159265 * denom * denom, 0.002);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            float fPow = pow(clamp(1.0 - HdotV, 0.0, 1.0), 5.0);
            vec3 F = F0 + (vec3(1.0) - F0) * fPow;

            float k = ((roughness + 1.0) * (roughness + 1.0)) * 0.125;
            float gL = NdotL / (NdotL * (1.0 - k) + k);
            float gV = NdotV / (NdotV * (1.0 - k) + k);
            float G = gL * gV;

            vec3 specRaw = (D * G * F) / max(4.0 * NdotL * NdotV, 0.08);
            // Keep highlights crisp and metallic without blowing out to plastic white
            vec3 specular = min(specRaw, vec3(1.45)) * mix(0.32, 0.95, metallic);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);

            vec3 dayTint = pow(clamp(uLightTint, 0.0, 1.0), vec3(2.2));
            float sunStrength = mix(2.35, 0.95, uNightFactor);
            vec3 direct = (kD * albedo + specular) * dayTint * (NdotL * sunStrength);

            // Secondary cool sky fill + warm desert sand bounce attenuated by baked contact AO
            float upFrac = clamp(N.z * 0.5 + 0.5, 0.0, 1.0);
            vec3 skyCol = mix(vec3(0.18, 0.25, 0.36), vec3(0.08, 0.13, 0.26), uNightFactor);
            vec3 groundBounce = mix(vec3(0.32, 0.24, 0.16), vec3(0.06, 0.08, 0.14), uNightFactor);
            vec3 hemiIrrad = mix(groundBounce, skyCol, upFrac);
            vec3 ambient = (albedo * mix(0.88, 0.42, metallic) + F0 * 0.32) * hemiIrrad * ao * mix(0.76, 0.94, uNightFactor);

            // Soft moonlight rim & silhouette separation
            float fresnel = pow(clamp(1.0 - NdotV, 0.0, 1.0), 3.6);
            vec3 rimTint = mix(dayTint * 0.45 + vec3(0.22, 0.27, 0.34), vec3(0.34, 0.50, 0.78), uNightFactor);
            vec3 rimLight = rimTint * fresnel * mix(0.14, 0.34, metallic) * (0.45 + 0.55 * upFrac);

            // Controlled emissive visor/reactor cores
            vec3 emitLight = albedo * emissive * mix(1.05, 1.65, uNightFactor);

            vec3 linearColor = direct + ambient + rimLight + emitLight;

            // ACES-inspired filmic curve + sRGB encoding
            vec3 mapped = (linearColor * (2.51 * linearColor + 0.03)) /
                          (linearColor * (2.43 * linearColor + 0.59) + 0.14);
            vec3 srgb = pow(clamp(mapped, 0.0, 1.0), vec3(1.0 / 2.2));
            gl_FragColor = vec4(srgb, 1.0);
        }
    """
}
