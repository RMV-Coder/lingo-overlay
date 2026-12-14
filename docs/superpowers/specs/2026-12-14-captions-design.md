# LingoOverlay · Android playback captions

## Goal

Read Filipino and English dialogue while watching a video that has no subtitle track. The viewer can keep their usual player open and move the captions away from controls. No access to the video file is needed. The first milestone is live original-language captions on a physical phone, including mixed-language speech where the model can recognize it.

## Approaches

The proposed default is one offline ARM64 APK with multilingual Whisper Base Q5_1 (59.7 MB) bundled. Small Q5_1 (190 MB) is a candidate for future accuracy comparisons but costs more space and computation. Server inference requires connectivity and would send playback off the phone. A microphone fallback would capture the room and fail with headphones. Neither is in scope.

## Proposed behavior and engineering decisions

The control screen groups the playback state, a caption preview and the settings. The preview is marked as an example and never represents live recognition.

    LingoOverlay                        Offline
    Ready to start
    [ Start captions ]

    Preview
    “Sabi ko, wait lang muna.”

    Speech hint     [ Tagalog | Auto | English ]
    Text size       ━━━━━●━━━━   20 sp
    Background      ━━━━━━━●━━   80%
    Text color      White / Yellow

    Android asks for audio and screen sharing access.
    Only eligible playback audio is processed.

* Android 10 or later. A Kotlin settings screen previews an example and offers type size, foreground color, background opacity and a language hint (Tagalog for Taglish, auto, or English). Save preferences only. Start guides the viewer through drawing over other apps, audio permission, optional notifications where applicable and Android's sharing prompt for each session.
* While the app is visible, start a mediaProjection foreground service with a Stop action. Consume the fresh projection grant once. Request playback audio for eligible media, games and unknown audio only. Never open a microphone, create a virtual display, store dialogue or request Internet permission.
* Capture 16 kHz mono PCM. Skip quiet buffers, feed overlapping windows into a bounded worker, discard outdated work on overload and suppress repeated words on adjacent windows. Use pinned whisper.cpp over JNI with translation off. Read the bundled model directly to avoid keeping another copy. No latency or accuracy guarantees until measured on a phone.
* A floating text window starts near the bottom, follows drags, stays reachable after rotation and clears stale speech. Indicate when no audio arrives without claiming to know why. The app or notification can stop capture. On cancellation, projection revocation or errors, release capture resources and remove the overlay. Never resume automatically.
* Unsupported playback, protected content, overlays hidden by the player and noisy dialogue can prevent useful captions. No bypass. Translation, transcript storage, diarization, model downloads on device and training are deferred.

## Storage budget

Estimate 65–85 MB installed with Base or 195–215 MB with Small. Those estimates allow roughly 5–25 MB for the Android code, a single native ABI, compiled code and settings, with the model read in place. A separately saved installer takes additional space. Model weights and working RAM are different quantities. Check installed size in Android settings after installing and launching.

Model sizes come from the [whisper.cpp model index](https://huggingface.co/ggerganov/whisper.cpp/tree/main). The [Base Q5_1 asset](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base-q5_1.bin) is 59,707,625 bytes with SHA-256 `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898`. See [Android playback capture](https://developer.android.com/media/platform/av-capture) for eligibility and consent.

## Verification

The target is the viewer's own Android phone and usual player. A compatible test clip can demonstrate the pipeline, but only a separate check with the intended player can confirm it works there. If the phone or player is unavailable, deliver the APK and clearly identify the open device checks.

Run JVM tests for window timing, silence, overlap, overload, text and state transitions. Build an APK, inspect its permissions and model size, and check the native recognizer with a known sample where possible. Exercise consent, playback, drag, rotation, stop and revocation over ADB with a connected phone and user-granted permissions. Evaluate Taglish with actual playback separately from build and unit checks. Keep device identifiers, recordings, private content, signing keys and model weights out of source control. Record the rationale in each atomic Veyra commit and publish source on GitHub.

