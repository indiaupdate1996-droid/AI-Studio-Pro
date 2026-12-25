# AI Studio Pro Android Starter

Included:
- Text to Voice via Android's installed TextToSpeech engine (offline availability depends on installed voice data).
- Image to JPG conversion; output is stored in the app-specific ConvertedJPG folder.
- Voice Clone screen placeholder only. No voice-cloning model is integrated yet.

## Build with GitHub Actions
1. Create a new empty GitHub repository.
2. Upload all files and folders in this ZIP to the repository root.
3. Open Actions and run "Build AI Studio Pro APK", or push to main.
4. Download the `AI-Studio-Pro-debug-apk` artifact from the completed workflow.
5. Extract it to get `app-debug.apk` and install it on your Android phone.

This is starter source code and has not yet been built or tested on your phone. Genuine on-device voice cloning is a separate model integration and must be benchmarked on the target device.


## Version 0.5.0 update
- Added a starter Video Editor workspace with multi-photo selection, a text-layer dialog, audio selection, and a basic photo-montage MP4 export using the existing renderer.
- Added Android system Back handling: return to Home from app screens; press Back twice on Home to exit.
- Audio selection is currently a placeholder and is not mixed into exported MP4. Recording, AI tools, and full multi-track editing remain future work.
