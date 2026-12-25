# AI Studio Pro 0.5.0

Android Kotlin starter with:
- Hindi/English Text-to-Speech using the Android device's installed TTS voices.
- Image-to-GIF maker with duration, speed and quality controls.
- News Video Maker that exports silent MP4 slides from selected photos and headline/script overlays.
- Talking Photo screen for selecting an image and audio; AI lip-sync generation is not integrated yet.
- Voice Library screen with the supplied `default_news_anchor.mp3` bundled as the default News Anchor sample, plus audio preview and custom audio selection.

## Important capability notes
- The bundled MP3 is a voice sample, not a voice-cloning model. Generating new speech in that voice requires a compatible voice-cloning engine and a secure inference service or a suitable on-device model.
- The News Video Maker currently exports silent MP4. It does not mix narration into the video yet.
- Cinematic image-to-video generation and Talking Photo lip-sync require external AI models/services and are not falsely represented as working features.

## Build APK with GitHub Actions
1. Upload the project files to a GitHub repository.
2. Push to `main` or run **Build AI Studio Pro APK** from Actions.
3. Download the `AI-Studio-Pro-debug-apk` artifact from the completed workflow.
4. Extract and install `app-debug.apk` on an Android device.

The project has not been built on a physical Android device in this environment. Verify the GitHub Actions build before installing.
