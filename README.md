# VoxLive — Free, Ultra-Fast Live Captions & Translate for Android

**VoxLive** is a 100% free, ad-free, open-source native Android app (Kotlin + Jetpack Compose + Material 3) for ultra-fast **real-time live captions**, **instant translation**, **floating overlays**, **internal app audio captioning**, and **face-to-face dual-speaker voice interpretation**.

No subscriptions. No API keys. Works completely offline.

---

## Key Features

- **Background Streaming, Zero Dub Overlap & FFmpeg 8.1.9 GPL Fix (`v1.7.0`)**: Fixes all three real-device issues reported after testing v1.6.0. **1. True Background Streaming:** Moves `ExoPlayer`, `TeeAudioProcessor`, playback state, BLUE-segment smart skipping, and AI dubbing into an app-wide `StudioPlayerManager` singleton backed by **`StudioPlaybackService`** (`foregroundServiceType="mediaPlayback"`, `stopWithTask="false"`, persistent Play/Pause/`-10s`/`+10s`/Stop notification, and a bottom Now Playing mini-bar) so closing/backgrounding/switching apps never stops playback or resets to the Live homescreen. **2. Zero Original vs AI Dub Overlap:** Defaults original audio to **0% muted** while dubbing (with `0% Mute` / `8% Soft` / `18% Low` quick presets), holds ducking continuously between cues, briefly pauses the video while an uncached dub synthesizes or finishes speaking instead of cutting off sentences, and wires `UtteranceProgressListener` on OS TTS fallback. **3. Fixed FFmpeg Exports:** Upgrades to **`ffmpeg-kit-full-gpl 8.1.9 LTS`** (`libx264` + `h264_mediacodec` + `aac` + `https`), switches to `executeWithArgumentsAsync`, probes streams with `FFprobeKit`, uses `FFmpegKitConfig.getSafParameterForRead` for local `content://` files and OkHttp downloads for YouTube HTTPS streams, runs lossless **`-c copy` segment concat** first for Cut Lecture MP4 (with safe `yuv420p` even-dimension re-encode fallback), mixes unlimited AI dub clips in chunked 24 kHz stereo passes, and adds a 1-tap **Copy FFmpeg log** button.
- **Paste-Link Studio, Fixed Offline Neural Voices & Persistent Pre-Dub (`v1.6.0`)**: Removes YouTube Home/Trending/Comments/Related feed clutter in favor of a fast **Paste-Link-Only Video Dub & Cut Studio** (paste link, 1-tap clipboard paste, local file, and auto-saved Recent Videos). **NVIDIA EOL fix** replaces retired `meta/llama-3.3-70b-instruct` (HTTP 410) with live **`nvidia/nemotron-3.5-lightning-30b-a3b`** + automatic live fallback ladder, `/v1/models` refresh, and MagpieTTS `/v1/audio/list_voices` locale matching. **Offline neural voices fixed** by pinning **`sherpa-onnx v1.13.8`** (16 KB page aligned, restores full `espeak-ng-data` for Piper/Kokoro/Kitten alongside Supertonic-3), recursive file validation, 1-tap **Test** preview, app-scoped downloads, and a new **AI Voices** tab in **Models**. **Persistent pre-dub & resume** promotes `AiDubController` to a `VoxLiveApp` singleton with per-video disk cache (`filesDir/ai_dub_cache/<videoKey>/`) and restores your exact video, timestamp, captions, BLUE cuts, and pre-dubs after closing/reopening the app. Pins **AI Dub** & **Lecture Cut** into a 2×2 Studio Action Grid, the player top bar (portrait & fullscreen), and the `CC` menu, and fixes FFmpeg Share (`file_paths.xml`).
- **AI Voice Dubbing, Smart Lecture Cutter & FFmpeg 8.1 Studio (`v1.5.0`)**: Heavyweight `arm64-v8a` studio build engineered for 8/12 GB RAM Android devices — **Natural AI Voice Dubbing**, **Smart AI Lecture Cutter** (BLUE seekbar segments & skip-unless-user-lands-inside rule), and **FFmpeg 8.1.9 LTS** (16 KB page aligned, SDK 35) export.
- **Pure YouTube UI & Live PCM Captions (`v1.4.0`)**: Authentic `#0F0F0F` YouTube watch/feed UI inside the in-app player — **Trending feed**, **live Search**, **Description + Chapters**, **Like/View/Subscriber metadata**, **Comments preview + paginated Comments sheet**, and **Related/Up Next videos**. **Translate captions** (`Off` / `On-device ML Kit` / `Smart Hybrid` / optional `YouTube tlang=`) lives right inside the **Captions (`CC`)** menu. Includes the `-orig` auto-dubbed caption fix with HTTP 429 retry, Media3 **`TeeAudioProcessor` → Vosk** live PCM bridge for caption-less videos & local files (zero screen capture / zero mic), Next Player swipe gestures (brightness / volume / seek), Fit/Stretch/Crop, external `.SRT`/`.VTT` loader, and custom overlap-free controls.
- **Minimal Lucide UI (`v1.3.0`)**: Monochrome zinc design system with `1.dp` hairline borders, compact typography, and **80** geometric stroke icons from [Lucide](https://github.com/lucide-icons/lucide) (ISC License) — replacing `material-icons-extended`.
- **Compact R8 Per-ABI Builds (`v1.3.0+`)**: Release builds enable R8 minification, resource shrinking, and per-ABI splits (`arm64-v8a` / `armeabi-v7a`) for a dramatically smaller APK download (~31 MB arm64-v8a / ~25 MB armeabi-v7a).
- **Customizable Direct YouTube Player (`v1.3.0`)**: Freely drag subtitles anywhere on the video frame (portrait & fullscreen landscape), double-tap to center, lock position, and customize everything via a 3-tab sheet (**Position**, **Style**, **Playback**) including font size (`8.5–24 sp`), opacity (`0–100%`), color swatches, alignment, max lines, corners, padding, shadows, continuous speed (`0.25x–3.00x`), timing sync offset (`-5s` to `+5s`), and loop/audio-only toggles.

### Watch YouTube with Live Translated Subtitles

#### Method 1 — Direct NewPipe Tunnel (Recommended · **No Screen Capture Needed**)
Works on **every** Android 8.0+ device even when screen capture / `MediaProjection` is blocked:
1. Tap **Share → VoxLive** inside the YouTube app — or open the **"Watch YouTube with Live Subtitles"** banner and tap **"Open Direct YouTube Player"**.
2. VoxLive uses open-source **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0)** + **AndroidX Media3 ExoPlayer** to fetch direct video/audio streams and all built-in caption tracks (manual + auto-generated, VTT/TTML/XML/SRT).
3. A **look-ahead pre-translator** translates the active cue + next 8 cues via ML Kit offline / hybrid fallback for instant millisecond-synced bilingual subtitles, with speed toggle (`0.75x–2.0x`), audio-only mode, fullscreen landscape, seekable transcript (tap any line to jump), and `.SRT` / `.VTT` / `.TXT` / `.MD` / `.JSON` export.

#### Method 2 — Floating Cinema Overlay (Over Any Video App)
1. Tap **"Watch YouTube with Live Subtitles"** on the **Live** screen.
2. Follow the live 3-step readiness checklist right inside the sheet:
   - Allow **Display over other apps**
   - Pick **Phone Audio (Best)** (direct internal audio — works even with headphones & ignores room noise on Android 10+) or **Speaker / TV Mic** (for watching on a TV/laptop)
   - One-tap download the recommended **Vosk Offline Audio Pack** (e.g., English US 40 MB) & optional **ML Kit** translate pack
3. Tap **"Start Live Translate & Open YouTube"** — VoxLive launches a bottom-anchored **Cinema Subtitle Overlay** over YouTube videos, Shorts, and livestreams that auto-resizes in landscape fullscreen, auto-hides controls (tap bar to show `A−`/`A+`, swap, pause, collapse, close), and chunks nonstop speech cleanly via `SubtitleChunker`.

### Live Captions & Speed
- **Dual Speech Engine**:
  - **Fast Speech** (`SpeechRecognizer`) — zero setup, streaming word-by-word partials, optional beep muting and continuous auto-restart.
  - **On-Device OS** (`createOnDeviceSpeechRecognizer` on Android 12+) — private offline OS speech models.
  - **Vosk Offline PCM** (`com.alphacephei:vosk-android:0.3.75`) — downloadable compact offline models (~31–100 MB, Apache 2.0) for **zero-beep continuous offline captions** AND universal **Android 10+ Internal App Audio capture**.
- **Internal App Audio Capture** (`AudioPlaybackCapture` + `MediaProjection` on Android 10+) — live caption YouTube, podcasts, meetings, games, and videos playing on your phone.
- **Live 32-Bar Audio Waveform & Telemetry** — real-time RMS dB meter, lightweight sound event tags (`[Speech]`, `[Music/Tone]`, `[Loud]`, `[Silence]`), and live latency badge (`ms`).

### Ultra-Fast Translation
- **Google ML Kit On-Device Neural Translation** — **59 offline languages** (~30 MB each, ~20–60ms local inference, zero API keys).
- **Bundled ML Kit Language Auto-Detection** — automatically detects spoken language (`Auto Detect` source mode).
- **1,024-Entry Bounded LRU Cache** — instant `0ms` translation for repeated phrases.
- **Free Online Hybrid Fallback** — zero-key HTTPS **MyMemory API** fallback (adds Malayalam, Punjabi, Nepali, Sinhala, Serbian, Burmese, Khmer, Amharic, Azerbaijani, Kazakh, Uzbek — 70+ languages total) + optional **custom self-hosted LibreTranslate** endpoint & API key.

### All-Features Modes
- **Floating Always-On-Top Overlay** (`SYSTEM_ALERT_WINDOW`) — draggable, collapsible, adjustable opacity/width/font size, click-through lock mode, quick language swap, pause/resume over any app.
- **Face-to-Face Split Conversation Mode** — top panel rotated 180° for the person sitting opposite you, turn-based push-to-talk in both languages, instant translation + automatic TTS read-aloud.
- **Quick Type & Translate** — type directly on the Live screen to translate and speak aloud without turning on the microphone.
- **Quick Settings Tile** — start or stop VoxLive directly from Android's swipe-down Quick Settings shade.
- **Background Foreground Service** — keeps live captions running across apps with persistent notification controls (Pause/Resume, Overlay, Stop).

### Transcripts, Export & Customization
- **Auto-Saved Transcript History** — atomic JSON storage, full-text search, starred bookmarks filter, rename/delete sessions.
- **Multi-Format Export** — share or save `.SRT`, `.VTT` (WebVTT), `.TXT`, `.MD` (Markdown), and `.JSON` with Original/Translated toggles via Android `FileProvider`.
- **Smart Text Processing** — custom glossary (`heard → replace` pairs), smart capitalization/punctuation, optional profanity filter, duplicate suppression.
- **Studio Accessibility & Themes** — **Studio Dark**, **OLED Black**, and **Daylight** themes, live style preview, font size 13–38sp, card opacity, bold mode, timestamps, speaker labels (`S1–S4`), Keep Screen On, and Text-to-Speech rate/pitch controls.

---

## Requirements
- **Android 8.0 (API 26) or newer** (Android 10+ for Internal App Audio capture; Android 12+ for OS On-Device recognizer).
- **Permissions** (all requested at runtime with clear prompts):
  - Microphone (`RECORD_AUDIO`)
  - Notifications (`POST_NOTIFICATIONS`, Android 13+)
  - Display Over Other Apps (`SYSTEM_ALERT_WINDOW`, optional — only for floating overlay)
  - Screen/Audio Capture (`MediaProjection`, optional — only for App Audio mode)

---

## Building the APK

### Option 1: GitHub Actions (Automatic CI Build)
Every push to `main` or `arena/**` runs `.github/workflows/build-apk.yml`, which:
1. Runs JVM unit tests (`gradle testDebugUnitTest`)
2. Runs Android Lint (`gradle lintDebug`)
3. Compiles both `VoxLive-v1.0.0-release.apk` and `VoxLive-v1.0.0-debug.apk`
4. Uploads both APKs as downloadable GitHub Actions artifacts.

To sign releases with your own persistent keystore in GitHub Secrets, configure:
`VOXLIVE_KEYSTORE_PATH`, `VOXLIVE_KEYSTORE_PASSWORD`, `VOXLIVE_KEY_ALIAS`, `VOXLIVE_KEY_PASSWORD`.

### Option 2: Local Build (Android Studio / CLI)
Open the repository in **Android Studio** (JDK 17, Android SDK 35) or run with Gradle 8.11.1:
```bash
gradle testDebugUnitTest assembleRelease
```
The compiled APK is output to:
`app/build/outputs/apk/release/app-release.apk`
