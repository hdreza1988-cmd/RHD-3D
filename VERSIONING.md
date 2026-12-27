# RHD-3D Game Versioning Policy

RHD-3D uses `/version.properties` at the repository root as the **single authoritative source** for the application version (`versionName` and `versionCode`).

## Structure
- `VERSION_MAJOR`: Incremented only for explicitly breaking changes.
- `VERSION_MINOR`: Incremented for new compatible features (e.g., Mech Equipment System).
- `VERSION_PATCH`: Incremented for bug fixes, tuning, and minor visual adjustments.
- `VERSION_CODE`: Monotonically increasing integer for Android builds (`defaultConfig.versionCode`).
- `LAST_BATCH_ID`: Identifier of the most recently applied change batch, preventing accidental duplicate increments for the same prompt/task.

## Build & UI Synchronization
1. `app/build.gradle.kts` reads `/version.properties` at configuration time to populate:
   - `android.defaultConfig.versionCode`
   - `android.defaultConfig.versionName` (`MAJOR.MINOR.PATCH`)
   - `BuildConfig.GAME_VERSION_NAME` and `BuildConfig.GAME_VERSION_CODE`
2. In-game UI (`GameLobbyScreen.kt`) reads `BuildConfig.GAME_VERSION_NAME` directly so displayed versions never drift from build metadata.

## How to Increment
Run the reusable version script **once** after completing and verifying a change batch:

```bash
python3 scripts/bump_version.py --type minor --batch-id "<unique-batch-id>" --summary "Short summary of changes"
```

Do **not** increment versions for read-only analysis, questions, failed builds, or intermediate test fixes inside the same change batch.
