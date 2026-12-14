# LingoOverlay

Offline captions for Tagalog, English and mixed-language video on Android 10+ ARM64. LingoOverlay listens to eligible playback through Android, runs multilingual Whisper Base Q5_1 on the phone, and floats the result above the player. It never edits the video.

## Storage and speed

Allow about **65–85 MB installed** plus space for a downloaded installer if you keep it. The Android 11 debug build measured approximately 63.9 MB for the APK, including the 59.7 MB model, and about 64 MB for the installed package and initial private data. The model is read directly from the APK. Runtime RAM is separate from storage.

On one Android 11 ARM64 phone, a warm model decoded the same four-second English speech sample in **1.20 seconds with English selected** and **1.73 seconds in Auto**. The original full-context decoder took 3.28 seconds with English selected. The shorter context retains all four seconds of audio and reduces padding. These are single-run decoder timings. Initial buffering, the player, language detection and sustained thermal load also affect delay. Results more than eight seconds past the end of their audio window are discarded.

## Watch a video

1. Start a video or livestream, open LingoOverlay and pick **Tagalog** for Taglish, **English** for English or **Auto** for language detection per clip. Set the text size, color and background using the example caption.
2. Choose **Start captions**. In Android settings allow **Display over other apps** for LingoOverlay, then return. Allow audio access, optionally enable notifications, and approve the system sharing dialog for this session. Android labels audio permission as microphone access even when an app captures playback.
3. Return to the player and resume playback if needed. Allow a few seconds of dialogue for the first caption. Drag the text to reposition it. Stop from the notification or reopen the app and use **Stop captions**. Stop before editing settings.

### Names and expressions

Open **Names & expressions** and separate entries with commas or new lines. Try `Fiona, Kuya Berto, Jho = Joe`. The left side is the spelling you want, the right side is how Whisper usually writes it. Aliases can also be phrases. Use aliases for short nicknames. Remove a term if it causes unwanted changes.

The optional dictionary runs **after recognition**. It averages normalized edit similarity for literal spelling and for a rough pronunciation key (including Filipino sound pairs like F/P and V/B). A close match needs at least 0.88 and a clear lead. Very short words need exact matches. The score is a heuristic, not a confidence probability or a retrained acoustic model. Words can be missed or wrongly substituted. An empty list disables corrections.

## Privacy and limits

* No Internet permission, microphone source, screen frames, cloud service or saved transcript. Audio buffers and recognition results stay in memory. Only appearance, language and personal vocabulary persist locally. Captions are visible to anyone looking at the screen.
* Android [playback capture](https://developer.android.com/media/platform/av-capture) requires the same user profile and a source that allows capture. A silent stream can mean paused, quiet or blocked playback. Some apps also hide overlays. Try an ordinary local video to isolate player restrictions.
* Windows are four seconds long with one second of overlap. A simple energy gate skips quiet frames. One pending job replaces older work when the phone falls behind, so words can be missed. Music, many voices, code switching, heat and slow CPUs affect accuracy and delay. Recognition is approximate and can invent words.

## Build and verify

Use JDK 17, Android SDK platform 36, build tools 35.0.0, NDK 27.3.13750724 and SDK CMake 3.22.1. Set ANDROID_HOME and JAVA_HOME. Run from the repository root with the wrapper (use `gradlew.bat` on Windows).

```sh
sh gradlew testDebugUnitTest assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The first build needs network access. Gradle checks SHA-256 for the pinned [whisper.cpp](https://github.com/ggml-org/whisper.cpp/tree/96ec4d9823e9d0211944172da35f9f29134af990) archive and [model](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base-q5_1.bin) under `.external/`. Source and weights stay out of Git. The release and debug variants share an optimized ARM64 library. Third-party MIT notices ship in [NOTICE.txt](app/src/main/assets/NOTICE.txt).

On Windows run `./tools/verify-apk.ps1` in PowerShell to verify the packaged model digest and ARM64 library. For the real model smoke test, connect an authorized phone and run `sh gradlew connectedDebugAndroidTest`. The upstream English speech sample lives only in the test APK. The test exercises the packaged model and measures a four-second window. It does not certify Taglish accuracy or playback access.

For manual testing, cancel sharing once, retry, play eligible speech, drag the overlay, rotate the device, pause for 12 seconds, resume and stop from the notification. Repeat and revoke sharing from Android. Check for a clean stop and a fresh consent prompt next time. During a session, `adb shell dumpsys activity service dev.lingooverlay/.CaptionService` reports decoder readiness, the number of displayed captions and recent processing time without including the words.

[Design](docs/superpowers/specs/2026-12-14-captions-design.md) · [Implementation plan](docs/superpowers/plans/2026-12-14-captions.md) · Each commit records why its changes were made.

