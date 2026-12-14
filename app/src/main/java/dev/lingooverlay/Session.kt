package dev.lingooverlay

enum class Step { OVERLAY, AUDIO, NOTIFICATIONS, SHARE }

fun nextStep(overlay: Boolean, audio: Boolean, askNotifications: Boolean) = when {
    !overlay -> Step.OVERLAY
    !audio -> Step.AUDIO
    askNotifications -> Step.NOTIFICATIONS
    else -> Step.SHARE
}

fun canContinue(step: Step, granted: Boolean) = granted || step == Step.NOTIFICATIONS

fun clampOffset(offset: Int, screen: Int, window: Int) =
    offset.coerceIn(0, (screen - window).coerceAtLeast(0))

fun idleText(quietMs: Long) =
    if (quietMs in 12000L..16999L) "No playback audio detected. Check your player." else ""

// Only accessed on Android's main thread. Never retain a transcript.
object Session {
    var observer: (() -> Unit)? = null
    var running = false
        private set
    var status = "Ready to start"
        private set

    fun update(active: Boolean, message: String) {
        running = active
        status = message
        observer?.invoke()
    }
}
