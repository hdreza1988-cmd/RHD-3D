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
        varying vec3 vLocalPos;

        void main() {
            vec4 localPos = uBoneModel * vec4(aPosition, 1.0);
            mat3 boneRot = mat3(uBoneModel[0].xyz, uBoneModel[1].xyz, uBoneModel[2].xyz);
            vWorldNormal = normalize(uWorldRot * (boneRot * aNormal));
            vColor = aColor;
            vMat = aMaterial;
            vLocalPos = aPosition;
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
        varying vec3 vLocalPos;

        uniform vec3 uLightDir;
        uniform vec3 uViewDir;
        uniform vec3 uLightTint;
        uniform float uNightFactor;

        float hash31(vec3 p) {
            return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453123);
        }

        float noise3(vec3 p) {
            vec3 i = floor(p);
            vec3 f = fract(p);
            vec3 u = f * f * (3.0 - 2.0 * f);
            float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
            float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
            float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
            float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
            float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
            float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
            float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
            float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
            float nx00 = mix(n000, n100, u.x);
            float nx10 = mix(n010, n110, u.x);
            float nx01 = mix(n001, n101, u.x);
            float nx11 = mix(n011, n111, u.x);
            float nxy0 = mix(nx00, nx10, u.y);
            float nxy1 = mix(nx01, nx11, u.y);
            return mix(nxy0, nxy1, u.z);
        }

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

            // Bone-locked procedural armor weathering (mottled dust on paint, linear brush grain on metal)
            if (emissive < 0.25) {
                float nCoarse = noise3(vLocalPos * 14.0);
                float nMed = noise3(vLocalPos * 38.0 + vec3(3.1, 7.4, 2.2));
                float nFine = noise3(vLocalPos * 96.0 + vec3(11.3, 4.7, 9.5));
                float grit = nCoarse * 0.50 + nMed * 0.32 + nFine * 0.18;

                // Calm low-frequency stain & roughness blotching on high-metallic bare alloys
                float paintMask = clamp(1.0 - metallic * 0.96, 0.04, 1.0);
                float stain = mix(1.0, mix(0.84, 1.08, grit), paintMask);
                // Recess grime darkens crevasses & lower AO pockets naturally on painted/composite surfaces
                float grime = smoothstep(0.95, 0.68, ao) * (0.35 + 0.65 * nMed) * clamp(1.0 - metallic, 0.0, 1.0);
                albedo *= stain * (1.0 - grime * 0.28);

                // Break up roughness on matte painted plates without smudging glossy metals
                roughness = clamp(roughness + ((nMed - 0.5) * 0.16 + (nFine - 0.5) * 0.07) * paintMask + grime * 0.12, 0.12, 0.95);

                // Subtle chipped paint edge-wear revealing bare brushed steel on grazed bevel ridges
                float upMask = clamp(N.z * 0.5 + 0.5, 0.0, 1.0);
                float grazing = pow(clamp(1.0 - abs(dot(N, V)), 0.0, 1.0), 3.0);
                float chipSignal = smoothstep(0.62, 0.83, nFine * 0.55 + nMed * 0.45) * grazing * (0.45 + 0.55 * upMask);
                float wearAmt = chipSignal * (1.0 - metallic) * 0.58;
                vec3 wornSteel = vec3(0.38, 0.36, 0.32);
                albedo = mix(albedo, wornSteel, wearAmt);
                metallic = clamp(metallic + wearAmt * 0.72, 0.0, 1.0);
                roughness = clamp(roughness - wearAmt * 0.26, 0.12, 0.95);

                // Linear directional brushed metal grain on machined alloys / exposed steel
                if (metallic > 0.32) {
                    float brush = noise3(vec3(vLocalPos.x * 16.0, vLocalPos.y * 16.0, vLocalPos.z * 140.0));
                    float scratch = (brush - 0.5) * 0.10 + (nFine - 0.5) * 0.04;
                    albedo = clamp(albedo * (1.0 + scratch), 0.0, 1.0);
                    roughness = clamp(roughness + (brush - 0.5) * 0.05, 0.12, 0.95);
                }
            }

            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.02);
            float NdotH = max(dot(N, H), 0.0);
            float HdotV = max(dot(H, V), 0.0);

            // Restrained GGX microfacet specular + Schlick Fresnel
            float alpha = roughness * roughness;
            float a2 = alpha * alpha;
            float denom = (NdotH * NdotH) * (a2 - 1.0) + 1.0;
            float D = a2 / max(3.14159265 * denom * denom, 0.0028);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            float fPow = pow(clamp(1.0 - HdotV, 0.0, 1.0), 5.0);
            vec3 F = F0 + (vec3(1.0) - F0) * fPow;

            float k = ((roughness + 1.0) * (roughness + 1.0)) * 0.125;
            float gL = NdotL / (NdotL * (1.0 - k) + k);
            float gV = NdotV / (NdotV * (1.0 - k) + k);
            float G = gL * gV;

            vec3 specRaw = (D * G * F) / max(4.0 * NdotL * NdotV, 0.085);
            // Smooth soft-shoulder compression preserves tapered bevel highlights without flat clipping
            vec3 specSoft = specRaw / (vec3(1.0) + specRaw * 0.44);
            vec3 specular = specSoft * mix(0.36, 1.05, metallic);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);

            vec3 dayTint = pow(clamp(uLightTint, 0.0, 1.0), vec3(2.2));
            float sunStrength = mix(2.38, 0.96, uNightFactor);
            vec3 direct = (kD * albedo + specular) * dayTint * (NdotL * sunStrength);

            // Soft wrap-lit cool sky fill + warm desert sand bounce attenuated by baked contact AO
            float upFrac = clamp(N.z * 0.5 + 0.5, 0.0, 1.0);
            vec3 skyCol = mix(vec3(0.20, 0.27, 0.39), vec3(0.09, 0.14, 0.27), uNightFactor);
            vec3 groundBounce = mix(vec3(0.32, 0.24, 0.17), vec3(0.06, 0.08, 0.14), uNightFactor);
            vec3 hemiIrrad = mix(groundBounce, skyCol, upFrac);
            // Subtle directional ambient sheen on metals & painted armor bevels
            float reflWrap = pow(clamp(dot(reflect(-V, N), L) * 0.5 + 0.5, 0.0, 1.0), mix(2.0, 5.0, metallic));
            vec3 bevelEnv = mix(skyCol, dayTint * 0.60 + skyCol * 0.40, reflWrap) * F0 * mix(0.18, 0.44, metallic) * (1.0 - roughness * 0.72);
            vec3 ambient = (albedo * mix(0.90, 0.44, metallic) + bevelEnv) * (hemiIrrad * ao * mix(0.76, 0.94, uNightFactor) + vec3(0.04, 0.04, 0.05) * metallic);

            // Restrained edge grazing rim — enough for silhouette readability at night without bright outlines
            float fresnel = pow(clamp(1.0 - NdotV, 0.0, 1.0), 4.2);
            vec3 rimTint = mix(dayTint * 0.36 + vec3(0.19, 0.23, 0.30), vec3(0.30, 0.46, 0.72), uNightFactor);
            vec3 rimLight = rimTint * fresnel * mix(0.08, 0.24, metallic) * (0.45 + 0.55 * upFrac);

            // Crisp restrained emissive visor/vent micro-slits (zero radioactive bloom)
            vec3 emitLight = albedo * emissive * mix(0.84, 1.42, uNightFactor);

            vec3 linearColor = direct + ambient + rimLight + emitLight;

            // ACES-inspired filmic curve + sRGB encoding
            vec3 mapped = (linearColor * (2.51 * linearColor + 0.03)) /
                          (linearColor * (2.43 * linearColor + 0.59) + 0.14);
            vec3 srgb = pow(clamp(mapped, 0.0, 1.0), vec3(1.0 / 2.2));
            gl_FragColor = vec4(srgb, 1.0);
        }
    """

    /**
     * Vertex shader for imported glTF 2.0 binary (`.glb`) meshes using interleaved
     * `(position, normal, texcoord0, vertexColor)` attributes.
     */
    const val GLB_VERTEX_SHADER: String = """
        attribute vec3 aPosition;
        attribute vec3 aNormal;
        attribute vec2 aTexCoord;
        attribute vec3 aColor;

        uniform mat4 uViewProj;
        uniform mat4 uModel;
        uniform mat3 uWorldRot;

        varying vec3 vWorldNormal;
        varying vec2 vTexCoord;
        varying vec3 vColor;

        void main() {
            vec4 localPos = uModel * vec4(aPosition, 1.0);
            mat3 modelRot = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz);
            vWorldNormal = normalize(uWorldRot * (modelRot * aNormal));
            vTexCoord = aTexCoord;
            vColor = aColor;
            gl_Position = uViewProj * localPos;
        }
    """

    /**
     * Fragment shader implementing glTF 2.0 `pbrMetallicRoughness` materials (baseColor texture/factor,
     * metallic-roughness texture `G=roughness, B=metallic`, occlusion `R`, emissive, alpha OPAQUE/MASK/BLEND,
     * and double-sided normal flip) unified with the exact RHD-3D world lighting & ACES curve.
     */
    const val GLB_FRAGMENT_SHADER: String = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        varying vec3 vWorldNormal;
        varying vec2 vTexCoord;
        varying vec3 vColor;

        uniform vec3 uLightDir;
        uniform vec3 uViewDir;
        uniform vec3 uLightTint;
        uniform float uNightFactor;

        uniform vec4 uBaseColorFactor;
        uniform float uMetallicFactor;
        uniform float uRoughnessFactor;
        uniform float uOcclusionStrength;
        uniform vec3 uEmissiveFactor;
        uniform float uAlphaMode;
        uniform float uAlphaCutoff;
        uniform float uDoubleSided;

        uniform float uHasBaseColorTex;
        uniform sampler2D uBaseColorTex;
        uniform float uHasMrTex;
        uniform sampler2D uMetallicRoughnessTex;
        uniform float uHasOcclusionTex;
        uniform sampler2D uOcclusionTex;
        uniform float uHasEmissiveTex;
        uniform sampler2D uEmissiveTex;

        void main() {
            vec4 baseSample = vec4(1.0);
            if (uHasBaseColorTex > 0.5) {
                baseSample = texture2D(uBaseColorTex, vTexCoord);
                baseSample.rgb = pow(clamp(baseSample.rgb, 0.0, 1.0), vec3(2.2));
            }
            vec4 vColLin = vec4(pow(clamp(vColor, 0.0, 1.0), vec3(2.2)), 1.0);
            vec4 baseColor = baseSample * uBaseColorFactor * vColLin;

            float outAlpha = 1.0;
            if (uAlphaMode > 0.5 && uAlphaMode < 1.5) {
                if (baseColor.a < uAlphaCutoff) discard;
                outAlpha = 1.0;
            } else if (uAlphaMode >= 1.5) {
                outAlpha = clamp(baseColor.a, 0.0, 1.0);
            }

            vec3 albedo = baseColor.rgb;
            float metallic = clamp(uMetallicFactor, 0.0, 1.0);
            float roughness = clamp(uRoughnessFactor, 0.06, 0.96);
            if (uHasMrTex > 0.5) {
                vec3 mr = texture2D(uMetallicRoughnessTex, vTexCoord).rgb;
                roughness = clamp(roughness * mr.g, 0.06, 0.96);
                metallic = clamp(metallic * mr.b, 0.0, 1.0);
            }

            float ao = 1.0;
            if (uHasOcclusionTex > 0.5) {
                float occ = texture2D(uOcclusionTex, vTexCoord).r;
                ao = clamp(1.0 + uOcclusionStrength * (occ - 1.0), 0.35, 1.0);
            }

            vec3 emitTex = vec3(1.0);
            if (uHasEmissiveTex > 0.5) {
                emitTex = pow(clamp(texture2D(uEmissiveTex, vTexCoord).rgb, 0.0, 1.0), vec3(2.2));
            }
            vec3 emissiveCol = emitTex * uEmissiveFactor * mix(1.02, 1.55, uNightFactor);

            vec3 N = normalize(vWorldNormal);
            if (uDoubleSided > 0.5 && !gl_FrontFacing) {
                N = -N;
            }
            vec3 V = normalize(uViewDir);
            vec3 L = normalize(uLightDir);
            vec3 H = normalize(L + V);

            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.02);
            float NdotH = max(dot(N, H), 0.0);
            float HdotV = max(dot(H, V), 0.0);

            float alpha = roughness * roughness;
            float a2 = alpha * alpha;
            float denom = (NdotH * NdotH) * (a2 - 1.0) + 1.0;
            float D = a2 / max(3.14159265 * denom * denom, 0.0028);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            float fPow = pow(clamp(1.0 - HdotV, 0.0, 1.0), 5.0);
            vec3 F = F0 + (vec3(1.0) - F0) * fPow;

            float k = ((roughness + 1.0) * (roughness + 1.0)) * 0.125;
            float gL = NdotL / (NdotL * (1.0 - k) + k);
            float gV = NdotV / (NdotV * (1.0 - k) + k);
            float G = gL * gV;

            vec3 specRaw = (D * G * F) / max(4.0 * NdotL * NdotV, 0.085);
            vec3 specSoft = specRaw / (vec3(1.0) + specRaw * 0.44);
            vec3 specular = specSoft * mix(0.36, 1.02, metallic);
            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);

            vec3 dayTint = pow(clamp(uLightTint, 0.0, 1.0), vec3(2.2));
            float sunStrength = mix(2.38, 0.96, uNightFactor);
            vec3 direct = (kD * albedo + specular) * dayTint * (NdotL * sunStrength);

            float upFrac = clamp(N.z * 0.5 + 0.5, 0.0, 1.0);
            vec3 skyCol = mix(vec3(0.20, 0.27, 0.39), vec3(0.09, 0.14, 0.27), uNightFactor);
            vec3 groundBounce = mix(vec3(0.34, 0.25, 0.17), vec3(0.06, 0.08, 0.14), uNightFactor);
            vec3 hemiIrrad = mix(groundBounce, skyCol, upFrac);
            float reflWrap = pow(clamp(dot(reflect(-V, N), L) * 0.5 + 0.5, 0.0, 1.0), mix(2.0, 5.0, metallic));
            vec3 bevelEnv = mix(skyCol, dayTint * 0.60 + skyCol * 0.40, reflWrap) * F0 * mix(0.18, 0.42, metallic) * (1.0 - roughness * 0.72);
            vec3 ambient = (albedo * mix(0.90, 0.42, metallic) + bevelEnv) * (hemiIrrad * ao * mix(0.76, 0.94, uNightFactor) + vec3(0.04, 0.04, 0.05) * metallic);

            float fresnel = pow(clamp(1.0 - NdotV, 0.0, 1.0), 4.2);
            vec3 rimTint = mix(dayTint * 0.38 + vec3(0.20, 0.24, 0.32), vec3(0.30, 0.46, 0.72), uNightFactor);
            vec3 rimLight = rimTint * fresnel * mix(0.09, 0.22, metallic) * (0.45 + 0.55 * upFrac);

            vec3 linearColor = direct + ambient + rimLight + emissiveCol;
            vec3 mapped = (linearColor * (2.51 * linearColor + 0.03)) /
                          (linearColor * (2.43 * linearColor + 0.59) + 0.14);
            vec3 srgb = pow(clamp(mapped, 0.0, 1.0), vec3(1.0 / 2.2));
            gl_FragColor = vec4(srgb, outAlpha);
        }
    """
}
