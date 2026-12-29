# AI Studio Pro Android — Version 0.6.0

This update adds a practical first editing workflow while preserving the existing tools.

## Included
- Branded home screen using the AI Studio Pro logo.
- Project creation with name and aspect-ratio selection.
- Basic photo-based editor: select multiple photos, preview the first photo, arrange/remove photo clips, set per-photo duration, add a text line, choose an audio file, and export an MP4 photo montage.
- Audio track muxing for audio formats accepted by Android `MediaMuxer` (typically AAC/M4A; MP3 support varies by device and may be rejected).
- Existing News Video Maker, GIF, Text-to-Voice, Talking Photo selection screen, and Voice Library remain available.
- Bundled default news-anchor audio sample is available for preview and selection.

## Important limitations
- The editor currently edits photo clips, not arbitrary video clips. Full multi-track trimming, draggable timeline, transitions, keyframes, live playback and undo/redo are not implemented yet.
- The export is a photo montage with a simple title/text band. It is not a full nonlinear video editor.
- Audio muxing depends on the source audio codec supported by the Android MP4 muxer. AAC/M4A is the safest choice; MP3 may not be accepted on some devices.
- The bundled voice file is a sample recording. It is not a voice-cloning model and cannot generate new speech in that voice by itself.
- Talking Photo lip-sync and cinematic image-to-video still need separate AI models/services.

## Build with GitHub Actions
1. Extract this ZIP.
2. Upload the contents of `AI-Studio-Pro-main` to the root of your existing GitHub repository, replacing the old files.
3. Commit the changes to `main`.
4. Open **Actions** and wait for **Build AI Studio Pro APK** to finish successfully.
5. Download the `AI-Studio-Pro-debug-apk` artifact and install `app-debug.apk`.

Build and device testing must be completed by GitHub Actions and on the target phone. This source package has not been compiled in this environment.

## Free AI image generation fallback (experimental)

The news-video scene image pipeline now tries the volunteer-powered AI Horde API first using its documented anonymous key, then falls back to the existing Pollinations public routes, and finally creates the local news-card bitmap if remote generation is unavailable. AI Horde is free to use, but anonymous requests have the lowest queue priority; generation can be slow or time out when no compatible volunteer worker is available. A registered free AI Horde key can improve queue priority, but should be stored securely and never committed to source control.

Pollinations endpoints and model availability/rate limits can change; this fallback is best-effort and is not guaranteed to be free or continuously available. NVIDIA API Catalog trial access is for testing/evaluation and must not be treated as a free production backend. Cloudflare Workers AI has a daily free Neurons allowance, but production integration should be routed through a Cloudflare Worker that stores the account token as a server-side secret; do not put Cloudflare API tokens in the Android APK.

This update has not been built with Android Gradle Plugin in this environment. Run the repository's GitHub Actions APK workflow before installing the APK, and inspect build logs for any dependency or Kotlin compiler issues.
