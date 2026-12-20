# TeaSensei 1.2 — Premium redesign

## Audit and design decisions
| Screen | Before | Now |
|---|---|---|
| Home | Several equal-weight panels, multiple CTAs and repeated shortcuts | One ceramic hero, one main action, last recipe, then quiet list rows and tea of the day |
| Recipe | All modes, values, and every infusion field on one scroll | Tea → vessel → recipe summary (three metrics); full settings and duration fields in modal sheet |
| Ceremony | Large ring plus many persistent controls, permissions and full infusion grid | Ceramic scene, large count, one context-sensitive main action, compact controls in sheet; taste prompt after completion |
| Catalogue | 52 eager repeated cards with two buttons per item | Lazy list of names, category, flavour, artwork and favourite; detail is separate |
| Music | Controls and preferences in first large panel | Original cover, actual duration/position, three transport actions; preferences moved to sheet |
| Collection | All metadata displayed on every card | Search and concise record rows with tap-to-expand details and a filter sheet |
| Settings | All setting controls visible together | Five sections; individual sections expand on demand |

Design inspiration: Apple HIG Materials (https://developer.apple.com/design/human-interface-guidelines/materials), particularly separating the navigation layer from content. No Apple UI or assets copied. Android Compose Material 3 semantics and minimum 48 dp actions retained (https://developer.android.com/develop/ui/compose/accessibility/api-defaults). Navigation uses lightweight translucent material and elevation rather than expensive live background blur, which would add incompatible behavior on older Android and increase rendering cost. Light Ivory background and original green accent; dark Midnight and AMOLED; darker light-theme text accents for contrast. Typeface: native serif display + native sans body, no external fonts.

## Artwork and motion
- Blender original model by TeaSensei/ChatGPT; script `tools/render_ceramics.py` generates three transparent 900×550 layers. Rounded lathed body, hollow curved spout, swept handle, independently modelled lid and ivory cup. PBR procedural noise and soft area lights. No borrowed 3D models, photos, or textures.
- Compose Canvas draws the layers, spring-like smoothstep lift/tilt, a gravity-shaped stream, a final drop, ripples and the rising surface clipped to the opening. The artwork is independent of timer logic.
- Duration 2.7 s based on the saved completion deadline; late return from background displays the completed cup. Reduced motion skips the moving layer and shows the filled cup immediately; decorative frame updates are scoped to STARTED and isolated in Canvas draw reads. 60 FPS is a target, not a measured result.
- Music state publishes actual MediaPlayer playback position and duration; no fabricated progress.

## Validation
- Existing calculation/timer tests retained. Added pose boundaries, no flow before lift, monotonic fill, and new deadline-window tests.
- Verify unit tests, Android lint, release APK, certificate and zip alignment. Signed versionCode 3, versionName 1.2.0; identical package and certificate, Room schema and preferences kept.
- Device/Android emulator unavailable in the build environment. Manual device checklist: install over 1.1.0; verify saved recipes and collection; try light/dark/AMOLED and 1.3x/2x font size; TalkBack, portrait/landscape, back gestures; run all modes, background/exact-alarm permissions, pause/skip/feedback, complete and inspect pour, restart after completion, reduced motion; play/import music and verify queue/progress during navigation. Measure frame rate, jank, battery and memory on S25 Ultra using Android Studio profiler or Perfetto.

CI also includes an Android 15 emulator smoke scenario (`tools/device_smoke.py`): fresh install, home, tea selection, vessel and recipe, first infusion completion, second infusion background/return. Screenshots, gfxinfo and meminfo are uploaded as artifacts. The scenario needs a runner with hardware virtualization; results must be checked before claiming device validation.
