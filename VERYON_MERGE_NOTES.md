# Veryon merged source

This archive is the Veryon-glass project with the Veryon-Ocean-Patch overlay applied.

Additional requested cleanup:
- Removed the "Open Theme Settings" button from Launcher Settings (layout and click binding).
- Removed the Spotify playlist action from Song Player; local MP3 import/playback remains.

Build verification:
- `bash gradlew :ZalithLauncher:assembleDebug --no-daemon` was attempted.
- Build could not start because Gradle 8.11.1 could not be downloaded (`UnknownHostException: services.gradle.org`).
- Therefore this archive is source-merged, not a verified APK.

Not implemented in this merge:
- Full iOS-style Liquid Glass redesign across all screens.
- Left-side square home navigation and Mods browser/download manager.
- Draggable Streamer Mode overlays and draggable floating recording control.
- Discord Rich Presence.
- Offline/Microsoft/Ely.by skin preview and in-launcher skin/cape editor.
- Launcher Effects selector (Snow/Rain/Sakura/None) and Disable Launcher Effects.
- In-game Button Transparency slider.
- Additional FPS optimizations beyond the low-end preset included by Ocean Patch.

These require additional UI, persistence, platform integration, and testing beyond the two supplied archives.
