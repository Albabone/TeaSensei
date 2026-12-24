# AGENTS.md — TeaSensei

## Start here
- This is an existing Android app, not a new project or a web app. Repo: Albabone/TeaSensei.
- The 1.4.2 development branch is based on the 1.4.1 Codex changes (commit 68c3193eebbf9655b582abe346946a50d0530977). Check the latest approved branch and version before starting; main was still 1.3.0 at handoff.
- Read this file, README.md, ARCHITECTURE.md, CHANGELOG.md, DESIGN-REVIEW.md and the relevant source/tests before changes. Some older documentation describes earlier versions; trust current code and tests over stale prose.
- Communicate with the owner in Russian. Keep UI Russian, except approved brand/title and style names (TeaSensei, Tea time, Zen Gradient, Tea Immersion).
- Target phone: Samsung Galaxy S25 Ultra; support Android 10+ (API 29). Preserve offline-first, free, no ads, no account, no mandatory server.

## Build and verification
- Kotlin 2.1.21, AGP 8.9.2, Jetpack Compose/Material 3, Room, JDK 17, Android SDK 35, build-tools 35.0.0, Gradle 8.11.1. Use the existing Gradle wrapper (on Linux: bash gradlew if executable bit is absent).
- Setup Android SDK via normal Android tooling if absent. Dependencies may require Google Maven / Maven Central. Do not invent a successful build if SDK or network are unavailable.
- Run `./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug`. Debug APK: app/build/outputs/apk/debug/app-debug.apk.
- Existing GitHub Actions workflow .github/workflows/android.yml builds debug artifacts and uses tools/device_smoke.py on a fresh Android 15 emulator. Never run the destructive fresh-device smoke script on the owner's phone.
- Inspect actual CI results, logs and screenshots; report failures and untested items. Build/lint/unit tests alone do not prove physical-device behavior. Test affected paths, rotation, scaling, background return, permissions and storage.
- The current implementation uses SharedPreferences and native MediaPlayer/MediaSession, not DataStore/Media3. Do not wholesale migrate dependencies unless requested.

## Architecture / where to look
Source root: app/src/main/java/com/teasensei/app/
- MainActivity.kt: routing, Compose screens and integration.
- LivingEditorialHome.kt: approved 1.4 home composition and animation. TeaDesign.kt: design and navigation; PremiumScreens.kt: screens / brewing flow.
- ZenTimerVisual.kt: approved Zen Gradient and Tea Immersion visuals. TeapotScene.kt, PourMotion.kt: original Living Teapot scene and pouring motion.
- Timer.kt: durable ceremony state, deadlines, pause/resume, AlarmManager and notification delivery. Time is independent of animation.
- Domain.kt: tea catalogue/recipe calculation, manual and recommended infusion sequences, count-dependent schedules.
- Storage.kt: Room, local preferences, view model, JSON import/export. Music.kt: local audio and foreground playback.
- app/src/main/assets and app/src/main/res contain existing tea data, bundled audio, licenses, illustrations and launcher assets. Retain provenance.

## Product invariants
- Preserve the approved Living Editorial home, both timer designs and their layout/animation unless a task explicitly targets that part. Do not replace app with a mockup.
- Preserve 1.4.1 custom infusion count, manual per-infusion durations, previous/next infusion navigation, and time recommendations adapted to selected count. Keep original ready-to-use tea templates (including 8-infusion schedules where defined) as an option. No automatic start of next infusion without user confirmation.
- Keep existing brewing methods, catalog, collection, recipes, diary, vessel profiles, music and accessibility. Do not delete features to simplify an unrelated change.
- Preserve applicationId/namespace com.teasensei.app and existing data formats. No destructive Room migration, data reset, or backup incompatibility without explicit discussion; test migrations if necessary.
- Avoid speculative health claims and invented tea data. Respect licenses and Android notification/audio/Doze restrictions.

## Git and APK policy
- Use the latest approved development branch, including the 1.4.2 fixes when approved, as the handoff base. For each task create a new branch from the latest approved base, e.g. codex/<short-task>. Keep focused commits and open a PR against the correct development base.
- Never push directly to main, merge, publish a release, create a release tag, or change repo visibility without owner approval. Do not use force-push or overwrite another agent's work.
- Never commit keystores, passwords, tokens, local.properties, debug/release APKs or personal data. Do not request private signing keys in chat. Treat CI signing secrets as opaque. The sole update channel is Releases in Albabone/TeaSensei; do not create another update repository.
- An installable update requires the same signing certificate as the installed APK and a valid versionCode. Debug APK is for testing only; it cannot safely replace a differently signed installed release. Do not suggest uninstalling the user's app to work around signing.
- For release work, arrange signing with the existing key through the owner's secure signing workflow; if unavailable provide an unsigned release or debug artifact and explain limitations. Version bumps only when appropriate for requested release.
- At completion summarize changes, exact branch/commit/PR, checks actually run, known limitations and APK artifact location. Do not declare completion based on a concept or unverified build.

