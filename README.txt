TEMPLE GLOW PLAYER — ANDROID STUDIO PROJECT
Created by Philip Asuncion

PROJECT CONTENTS
- Native Android launcher (Kotlin + Android WebView)
- Animated night sky, aurora glow, and falling golden sparkles
- Stylized temple artwork drawn in SVG (no unrelated sample/photo image bundled)
- Animated gold lyrics and creator caption
- Audio-reactive equalizer while audio plays (ambient motion when idle)
- Select local audio, timestamped .LRC lyrics, and MP4 background from Android file picker
- Lyrics follow audio time and update after seeking

REQUIREMENTS TO BUILD
- Android Studio (current stable version)
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.6.1 / compatible Gradle 8.7
- Internet connection for the first Gradle sync to download dependencies

BUILD THE APK
1. Extract this ZIP completely.
2. In Android Studio choose Open, then select the folder named TempleGlowPlayer-Android (the folder containing settings.gradle).
3. Set Gradle JDK to JDK 17 if Android Studio asks.
4. Allow Gradle sync to finish. Install Android SDK Platform 35 if prompted.
5. Choose Build > Build Bundle(s) / APK(s) > Build APK(s).
6. The debug installer will be created at:
   app/build/outputs/apk/debug/app-debug.apk
7. Copy that APK to the phone and install it. If Android asks, allow installation from that file manager.

USE IN THE APP
1. Choose Audio.
2. Choose the matching .LRC file (timestamps should match that audio).
3. Optional: choose an MP4 to use as the moving background. It is muted so the selected audio remains the soundtrack.
4. Press Play. The equalizer responds to the playing audio.

IMPORTANT LIMITATIONS
- This ZIP is source code, not an APK installer.
- It has not been compiled or tested on a physical Android phone in this environment.
- The temple shown in the app is a stylized vector illustration, not a photograph of the user's exact church. The previously shown sample picture is not bundled.
- For accurate lyric timing, use a properly timestamped LRC file for the selected audio.
