# RHD-3D Project Instructions for AI Studio Sessions

## Authoritative Versioning Workflow
1. `/version.properties` is the single authoritative source for `versionName` and `versionCode` (read directly by `app/build.gradle.kts` and exposed via `BuildConfig.GAME_VERSION_NAME` / `BuildConfig.GAME_VERSION_CODE`).
2. Read the current version in `/version.properties` before applying updates.
3. Perform **at most one** version increment per completed prompt/change batch, **after** implementation and verification succeed:
   - `patch` for fixes, refactors, or small adjustments
   - `minor` for new backward-compatible features
   - `major` only for explicitly breaking changes
4. Always use `python3 scripts/bump_version.py --type <patch|minor|major> --batch-id "<unique-id>" --summary "<changelog line>"`.
   - The `--batch-id` flag guarantees idempotency and prevents duplicate increments for the same completed change batch.
5. Never increment the version for read-only exploration, questions, unsuccessful builds, or intermediate test fixes within the same prompt.
6. Keep `/CHANGELOG.md` and `/VERSIONING.md` accurate alongside `/version.properties`.

## Preserved Engine & Design Constraints
- Keep camera tilt locked at `35°`, camera zoom locked at `0.99x`, landscape orientation, and the minimal 3-preset `SettingsOverlay`.
- Keep all equipment and Forge features free in Free Development Mode (`EquipmentConfig.isFreeDevelopmentMode`) unless explicitly instructed otherwise.
