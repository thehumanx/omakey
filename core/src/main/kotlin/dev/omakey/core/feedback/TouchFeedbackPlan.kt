package dev.omakey.core.feedback

/**
 * When each finger's keystroke sounds. A real key sounds when it's pressed, so the press plays on
 * pointer-down, before the gesture machine knows whether the touch is a tap or a swipe. A touch
 * that turns into a swipe keeps its press and adds the swipe's own sound; only a plain tap plays
 * a release on lift. Per pointer, so overlapping fingers in fast typing each get their own.
 */
class TouchFeedbackPlan {
    private val releasable = HashMap<Long, Boolean>()

    /** The press event for a key going down, or null for a key that makes no sound (a spacer). */
    fun down(pointerId: Long, code: Int, isCharacter: Boolean): FeedbackEvent? {
        if (code == 0) return null
        releasable[pointerId] = true
        return FeedbackEvents.forKeyDown(code, isCharacter)
    }

    /** True the first time this pointer's touch becomes a swipe: voice the swipe then, once. */
    fun swipeCommitted(pointerId: Long): Boolean {
        val wasTap = releasable[pointerId] == true
        releasable[pointerId] = false
        return wasTap
    }

    /** The touch became something other than a tap (long-press popup, spacebar trackpad). */
    fun suppressRelease(pointerId: Long) {
        if (pointerId in releasable) releasable[pointerId] = false
    }

    fun up(pointerId: Long, cancelled: Boolean): FeedbackEvent? {
        val tap = releasable.remove(pointerId) == true
        return if (tap && !cancelled) FeedbackEvent.RELEASE else null
    }
}
