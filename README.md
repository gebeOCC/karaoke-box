# Karaoke Box

A home karaoke player in a single HTML file, plus an Android app for phones, tablets and Android TV boxes.

Point it at a folder of your karaoke songs and sing: MIDI karaoke files with scrolling lyrics, MP3+G songs, and karaoke videos. It works offline, needs no installation or server, and stays fast with very large libraries (tens of thousands of songs).

> **No songs are included.** Karaoke Box plays the songs you already have on your own device.

## Features

- **Plays the usual karaoke formats**
  - MIDI karaoke: `.mid`, `.midi`, `.kar`, `.rmi`, with timed lyrics and a color wipe
  - MP3+G: an `.mp3` and a `.cdg` with the same name, side by side
  - Video: `.mp4`, `.webm`, `.mkv`, `.mov`, `.m4v`
  - Audio: `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.flac`
- **Two ways to play MIDI songs:** a built-in synthesizer, or a General MIDI SoundFont (`.sf2`) for realistic instruments.
- **Videoke-style controls**
  - Song numbers and a number pad
  - A reserve queue, with optional singer names
  - A score after each song, either random (like a videoke machine) or based on listening through the microphone
  - Optional beeps while typing a number, and a sound clip for the score
- **While singing**
  - Change the tempo, and the key of MIDI songs
  - Turn the guide vocal (melody) of MIDI songs on or off
  - Microphone echo through the speakers, with a howling guard
- **Library**
  - Search, favorites and recently sung songs
  - A printable songbook
- **Look**
  - Background videos or photos, or one of the built-in themes
  - Choice of lyrics size and colors
- **Works with a keyboard or a TV remote**, and has a layout made for phones.
- **Lighter sound for slow devices.** It turns on by itself when a phone or TV box can't keep up with the music.
- **Private**
  - Nothing is uploaded, and nothing is sent anywhere.
  - The microphone is only listened to while you sing. It is never recorded.

## Using it on a computer

1. Open `karaoke.html` in **Chrome** or **Edge**, for example by double-clicking it.
2. Click **Choose songs folder** and pick the folder that holds your songs. Subfolders are included.
3. Type a song number or search, then press **Enter** to sing.

Chrome and Edge remember the folder, so the songs are there the next time you open the page. Other browsers also work, but ask for the folder each visit.

### What to put in the songs folder

| What | How |
|---|---|
| Songs | Any of the formats above, in any subfolders |
| MP3+G songs | The `.mp3` and `.cdg` with the same name, in the same folder |
| SoundFont (optional) | A `.sf2` file. It loads by itself (the largest one, if there are several). |
| Backgrounds (optional) | Photos anywhere in the folder. Videos only in a subfolder named `Backgrounds`, `BG` or `BGV`, since other videos count as songs. You can also pick a separate backgrounds folder in the app. |
| Number and score sounds (optional) | `num_0` … `num_9`, `score_100`, `score_91_99`, `score_81_90`, `score_76_80`, `score_61_75` (`.mp3`, `.wav`, `.ogg`, …). The [Sounds](Sounds) folder has an example set. |

Song numbers are positions in the alphabetical list. When you add songs, the numbers after them change, so print the songbook again (Settings → Printable songbook).

### Keyboard and remote

| Key | While choosing a song | While singing |
|---|---|---|
| `0`–`9`, `Enter` | Sing a song by its number | Reserve a song by its number |
| `↑` `↓` | Move through the list | Volume |
| `←` `→` | Jump to the next or previous letter | Back or ahead 10 seconds |
| `Enter` | Sing the selected song | Pause or resume |
| `+` | Reserve the selected song | Key up (MIDI songs) |
| `-` | | Key down (MIDI songs) |
| `*` | Star or unstar the selected song | Star or unstar the song playing |
| `Space` | | Pause or resume |
| `[` `]` | | Slower or faster |
| `G` | | Guide vocal on or off (MIDI songs) |
| `C` | | Choose another melody channel, if the guess was wrong |
| `M` | | Microphone echo on or off |
| `<` `>` | | Microphone volume |
| `N` | | Next reserved song |
| `L` | | Open the song list |
| `F` | | Fullscreen |
| `Esc` | | Stop and go back to the list |

## The Android app

The Android app is `karaoke.html` inside a thin native shell ([Capacitor](https://capacitorjs.com)). It runs on phones, tablets and Android TV boxes with Android 8.0 or newer.

**Installing.** Copy the APK to the device, allow installing apps from that source when Android asks, and open it. You can build the APK yourself (below), or attach it to a GitHub release so others can download it. The first time, choose your songs folder. Android remembers the permission, so you won't be asked again.

What the app adds to the web page:

- **Remembered folder:** the songs folder is opened through Android's own folder picker, and its song list is saved so the app starts quickly.
- **Screen:** it draws behind the status bar and into the camera notch, and keeps the screen on while open.
- **TV boxes:** it shows up in the Android TV launcher, and the remote works.
- **No surprises:** it plays the next reserved song without a tap, and only asks for the microphone if you turn it on in Settings.

### Building the APK

You need [Android Studio](https://developer.android.com/studio), which provides Java and the Android SDK, and [Node.js](https://nodejs.org).

**On Windows:**

```powershell
android-app\build-apk.cmd
```

The script installs the Node packages if needed, copies `karaoke.html` into the app and builds a debug APK. It saves the APK as `KaraokeBox.apk` next to `karaoke.html`. Everything is logged to `android-app/build.log`, which ends with `EXIT=0` on success. The first build downloads Gradle and takes a few minutes; later builds take a minute or two.

**Elsewhere** (or by hand):

```sh
cd android-app
npm install
npm run sync          # copies ../karaoke.html to www/index.html and updates the Android project
cd android
./gradlew assembleDebug
```

The APK is then in `android-app/android/app/build/outputs/apk/debug/app-debug.apk`.

The APK is signed with Android's debug key. That is fine for installing it yourself. To publish on Google Play, you would need a release build signed with your own key.

> Always edit `karaoke.html` at the top of the project. The copy inside `android-app` is replaced on every build.

## Project layout

```
karaoke.html             The whole app: page, styles and code in one file (no build step, no libraries)
Sounds/                  Example number and score sound clips (made with Windows text-to-speech)
android-app/
  build-apk.cmd          Builds KaraokeBox.apk on Windows
  capacitor.config.json  App id, name and Capacitor settings
  package.json           Capacitor packages and the "sync" script
  android/               The Android Studio project
    app/src/main/java/com/karaokebox/app/
      MainActivity.java          Splash screen, edge-to-edge screen, status bar and notch sizes for the page
      FolderPlugin.java          Picks and remembers the songs folder, lists it, serves its files to the page
      KaraokeWebViewClient.java  Answers the page's /_kb_/ requests and reports when the page is on screen
```

## How it works

Everything lives in `karaoke.html`, written in plain JavaScript:

- **Song list:** built from the chosen folder. Only names are read up front, so even very large libraries open quickly. The list is drawn virtually, one screen of rows at a time.
- **MIDI songs:** read by a built-in MIDI parser. The lyrics come from the file's lyric or text events.
- **Music:** made with the Web Audio API by a small synthesizer, or by a SoundFont reader that plays the `.sf2` samples. Notes are scheduled 0.3 seconds ahead.
- **MP3+G:** the `.cdg` graphics are decoded in the page and drawn on a canvas, kept in time with the audio.
- **Microphone:** the score listens to the microphone. The echo effect is a delay line with reverb and a safety limiter.
- **Saved data:** settings, favorites and recent songs are stored in `localStorage` under `karaokebox.*`. Remembered folders are stored in the IndexedDB database `karaokebox`.

### Lighter sound

On slow phones and TV boxes the processor may not make the music as fast as it plays. Android then plays silence, so the music stutters or goes quiet while the time keeps running. To catch this, Karaoke Box compares the audio clock with the real clock while a MIDI song plays. If the music falls behind by more than a quarter of a second, it switches to the lighter sound and remembers the choice.

The lighter sound:

- Makes the music at 24,000 samples a second instead of 48,000, which halves the work for every note.
- Plays one oscillator or one SoundFont sample per note, and at most 24 notes at once.
- Uses a simple soft limiter instead of the compressor.
- Turns off the reverb.
- Updates the lyrics 30 times a second instead of 60, and stops background animations.

If the device still can't keep up, it allows fewer notes at once, down to 12. You can also turn the lighter sound on or off in Settings → Music.

## Songs and copyright

This repository holds the player only. Karaoke songs are usually copyrighted, so keep your song library out of the repository. As a safety net, the `.gitignore` already excludes the common song, video and SoundFont formats.
