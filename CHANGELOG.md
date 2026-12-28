# Changelog

All notable changes to **RHD-3D** are documented here and synchronized with `version.properties`.

## [1.11.1] (Code 21) - 2026-12-28
- Sync Canvas fallback/thumbnail palette to concept art, add bone-locked procedural armor weathering and linear brushed-metal grain, sharpen industrial bevels/chest/head/ab sculpting, and fix upper-arm/thigh inner core clipping

## [1.11.0] (Code 20) - 2026-12-28
- Redesign default 3D mech geometry, proportions, and tactical desert palette (olive-khaki tan, weathered gunmetal, razor cyan micro-optics/vents, twin antennae, sculpted biceps, articulated fingers, rotary knee/ankle drums) to match concept art

## [1.10.0] (Code 19) - 2026-12-28
- Add glTF 2.0 binary (.glb) player mech importer, cached OpenGL ES metallic-roughness PBR shader pipeline, foot-to-ground normalization, U16 chunk splitting, honest rig/equipment status reporting, and safe procedural fallback (pending user-supplied .glb asset)

## [1.9.1] (Code 18) - 2026-12-28
- Refine 3D mech geometry with multi-segment rounded bevels, weighted hard-surface normals, rounded joint housings, sinusoidal bellows normals, smooth GGX bevel highlights, and OpenGL ES 3.0 MSAA with fallback

## [1.9.0] (Code 17) - 2026-12-28
- Implement genuine GPU OpenGL ES 3D mech renderer with skeletal kinematics, PBR material shaders, 5-slot equipment meshes, world occlusion, and safe Canvas fallback

## [1.8.0] (Code 16) - 2026-12-28
- Rework RHD-3D mech and 5 modular equipment slots with chamfered slab volume, recessed stepped panels, 10-12 sided segmented domes and cylinders, articulated bellows joints, physically grounded multi-material shading, and unified contact shadows

## [1.7.0] (Code 15) - 2026-12-28
- Upgrade 3D mech PBR lighting/shaders, desert world & hangar diorama rendering, and tactical UI polish

## [1.6.0] (Code 14) - 2026-12-27
- Integrate interactive Radar and Grouped Bar chart in the Guns garage detail panel comparing Damage, Fire Rate, and Range across all 5 weapon archetypes

## [1.5.3] (Code 13) - 2026-12-27
- Remove duplicate Garage button next to Play in the lobby while keeping the dock menu Garage button

## [1.5.2] (Code 12) - 2026-12-27
- Remove the 3-gun quick arm switcher displayed above the Play button in the lobby

## [1.5.1] (Code 11) - 2026-12-27
- Fix string lint errors, refine 30-weapon muzzle flashes, and implement live laser beams and unique firing behaviors for all 30 guns

## [1.5.0] (Code 10) - 2026-12-27
- Redesign all 30 guns across Automatic, Laser, Sniper, Magazine-fed, and Scatter types with unique shapes, palettes, and live combat traits

## [1.4.1] (Code 9) - 2026-12-27
- Enhance mecha canvas renderer with archetype-specific recoil animations, chassis kick/twist/squat reactions, 5 distinct multi-layer muzzle flashes, and grounded muzzle light spill

## [1.4.0] (Code 8) - 2026-12-27
- Add dedicated Guns garage tab with 30 unique procedural gun models across 5 archetypes, distinct 3D silhouettes, custom projectile visuals and ballistics, preview/equip separation, local persistence, and multi-size landscape layout tests

## [1.3.2] (Code 7) - 2026-12-27
- Redesign right-hand Modular Garage equipment panel into a compact Equipment Browser with fixed Selected Slot Header, scrollable procedural 20-variant geometry Model Grid, pinned Item Detail/Compare Panel with labeled stats and Equip button, and labeled 3-column Rig Modules switcher

## [1.3.1] (Code 6) - 2026-12-27
- Eliminate SurfaceSyncGroup startup timeout by deferring system-bar hiding until after setContent, removing redundant decor fits call, skipping cold-start save reload when absent, gating sandbox frame loop to active gameplay, and rendering cosmetic thumbnails asynchronously off the main thread

## [1.3.0] (Code 5) - 2026-12-27
- Add 30-design procedural cosmetic customization gallery to garage with distinct silhouettes, panel layouts, surface materials, palettes, free preview/confirm separation, local persistence, and multi-size landscape layout tests

## [1.2.1] (Code 4) - 2026-12-27
- Enable sticky immersive fullscreen mode to hide mobile status bar and system navigation buttons with transient edge swipe reveal

## [1.2.0] (Code 3) - 2026-12-27
- Redesign UI to clean, compact, icon-first layout with dark charcoal/yellow/cyan industrial style, uncluttered hangar with 5 side-column slot icons, visual item grids, selection-revealed detail panels, and multi-size landscape layout tests

## [1.1.0] (Code 2) - 2026-12-27
- Add complete 5-slot Mech Equipment System, Free Development Mode, RHD rarities & sets, Forge, Inventory, persistence, and authoritative game versioning

## [1.0.0] (Code 1)
- Initial RHD-3D 2.5D desert sandbox prototype with procedural world, day/night cycle, industrial humanoid mech, Desert Outpost lobby, and Modular Garage preview.
