# Veryon Ocean customization

This source tree contains the requested launcher changes:

- Ocean is the first-run/default launcher theme, with an ocean scene and matching default UI colors.
- The launcher Theme and Song Player floating shortcuts hide while the launcher Settings rail is open.
- The launcher About card and the red shortcut beside Launch Game are hidden.
- Streamer Mode uses a plain white label without emoji.
- The old 1280x720 toggle is replaced by in-game custom width/height controls outside Veryon Studio.
- Custom game resolution uses a centered, aspect-preserving crop and adjusts cursor mapping rather than stretching the rendered surface.
- Veryon Studio uses theme-accented translucent glass styling and includes an optional floating Start recording control.
- MP3 files can be imported into Song Player; Spotify playlist URLs can be opened in Spotify or a browser.
- Launcher Settings includes a Video Background picker.
- The Experimental tab is relabeled Veryon Performance and includes a reversible low-end preset.

Build:
`bash gradlew :ZalithLauncher:assembleDebug`

The build was not verified in this environment because the Gradle wrapper distribution could not be downloaded (network/DNS unavailable).

## Latest round

- Game Menu uses the glass look of the reference (pink section headings, glass cards, teal switches).
- Game Menu gained: Resolution presets (strong 1920x1080 / weak 1280x720), a Controls block (button transparency, hide controls on screen, hide mouse cursor on screen) and a Screen recording block (record button, noise suppression, microphone, quality, FPS, bitrate, shape, cursor). The Fake tier section was left out on purpose.
- Game sound is always recorded; the switch was removed.
- The floating record button is gone. One "Record" pill sits at the top centre of the game with a small × that hides it; turn it back on from Game Menu > Screen recording > Record button.
- The same Screen recording options are in the launcher Settings page.
- Home: icon rail restyled (round bubble for the selected item), version row and the right-hand panel made smaller.
- Sakura theme: added cherry trees to the scene.

## Round: smaller rail, recording/screenshot, Mali + FreeDreno boost

- Home rail (Home / Versions / Mods / Controls / Folder / Run .jar / Logs) is smaller: 46dp items, 20dp icons, 8sp labels.
- The "Made By ..." line under the rail is removed.
- Recording starts immediately with no Android capture dialog. The dialog only appears if
  Screen recording > "Record game sound (asks permission)" is turned on (off by default).
  The microphone switch still asks for the microphone permission once.
- Screenshot now covers the whole game area (same size as the screen area the game is shown in),
  including the black bars when a fixed game resolution is used, so nothing is cut off.
- New `feature/performance/GpuBoost.kt` + `GpuBoostUi.kt`:
  - Launcher Settings > Veryon Performance has two new menus: "Mali GPU settings" and
    "FreeDreno (Adreno) GPU settings". Each has a master "Fps Boost" and sub options
    (GL call overhead, Mesa glthread, uncap FPS / VSync off, lighter graphics preset,
    shader cache, Zink lazy descriptors, big CPU cores, sustained performance + max refresh).
  - A profile only applies if the detected GPU matches (or the GPU could not be detected).
  - "Fps Boost(Mali GPU Only)" switch added to the in-game Game Menu (Performance block)
    and to the launcher Game settings page.
  - The lighter graphics preset edits options.txt at game start and restores the player's old values
    when the boost is switched off (a value is only restored if the player did not change it since).
- Not built here (no Gradle/network). Build with `bash gradlew :ZalithLauncher:assembleDebug`.
