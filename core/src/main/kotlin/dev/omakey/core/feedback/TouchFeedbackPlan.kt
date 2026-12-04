package dev.omakey.core.feedback

/**
 * When each finger's keystroke sounds. A real key sounds when it's pressed, so the press plays on
 * pointer-down, before the gesture machine knows whether the touch is a tap or a swipe. A touch
 * that turns into a swipe keeps its press and adds the swipe's own sound; only a plain tap plays
 * a release on lift. Per pointer, so overlapping fingers in fast typing each get their own.
 */
class TouchFeedbackPlan {
    private val releasable = HashMap<Long, Boolean>()
    private val resolvedEarly = HashSet<Long>()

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

    /** This finger was typed as a tap before it lifted (a second finger landed first), so its
     * real lift no longer resolves as one: it still gets its release. */
    fun resolvedTap(pointerId: Long) {
        if (releasable[pointerId] == true) resolvedEarly += pointerId
    }

    /** [tapResolved]: the lift resolved as a plain tap. */
    fun up(pointerId: Long, cancelled: Boolean, tapResolved: Boolean): FeedbackEvent? {
        val releasableTap = releasable.remove(pointerId) == true
        val early = resolvedEarly.remove(pointerId)
        return if (releasableTap && !cancelled && (tapResolved || early)) FeedbackEvent.RELEASE else null
    }

    /** Drops fingers whose lift was never seen (they outlasted the gesture that tracked them). */
    fun forgetAll() {
        releasable.clear()
        resolvedEarly.clear()
    }
}
