package dev.omakey.app.keyboard.ui

import dev.omakey.app.keyboard.showsCandidatesOnKeys
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.keyboard.KeyboardFeedback
import dev.omakey.app.keyboard.KeyboardViewModel
import dev.omakey.core.theme.toComposeColor
import dev.omakey.core.feedback.FeedbackEvent
import dev.omakey.core.feedback.TouchFeedbackPlan
import dev.omakey.core.theme.toDp
import dev.omakey.core.theme.gridCellBorder
import dev.omakey.core.icons.PhosphorArrowLeft
import dev.omakey.core.icons.PhosphorArrowRight
import dev.omakey.core.gesture.BackspaceHold
import dev.omakey.core.icons.PhosphorBackspace
import dev.omakey.core.icons.PhosphorCheck
import dev.omakey.core.icons.PhosphorEnter
import dev.omakey.core.icons.PhosphorGear
import dev.omakey.core.icons.PhosphorGlobe
import dev.omakey.core.icons.PhosphorSmiley
import dev.omakey.core.icons.PhosphorSearch
import dev.omakey.core.icons.PhosphorSend
import dev.omakey.core.icons.PhosphorShift
import dev.omakey.core.icons.PhosphorShiftLocked
import dev.omakey.core.gesture.GestureEvent
import dev.omakey.core.gesture.GestureStateMachine
import dev.omakey.core.gesture.GestureThresholds
import dev.omakey.core.gesture.KeyHitTester
import dev.omakey.core.gesture.SpacebarTrackpad
import dev.omakey.core.layout.keySpans
import dev.omakey.core.gesture.SwipeDirection
import dev.omakey.core.gesture.TouchAction
import dev.omakey.core.gesture.TouchSample
import dev.omakey.core.layout.KeyDefinition
import dev.omakey.core.layout.KeyRow as LayoutKeyRow
import dev.omakey.core.layout.LayoutSettings
import dev.omakey.core.layout.Layouts
import dev.omakey.core.layout.SpecialKeyCode
import dev.omakey.core.layout.computeKeyWidthsPx
import dev.omakey.core.theme.ColorSpec
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.ThemeDerivation
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/*
 * The key grid: rows, per-key rendering, the long-press accent popup, and the gesture dispatch that
 * turns a swipe into a KeyboardViewModel call.
 *
 * Split out of KeyboardRoot.kt. This is the hot path — everything here runs per keystroke or per
 * pointer event, so prefer changes that avoid allocating in the gesture loop.
 */

/** Curated overflow tier reached only by dragging past a key's own `popupChars` — not shown until
 * then, so the popup starts small (matching the key's actual accent/punctuation variants) and only
 * grows for someone deliberately dragging further, rather than opening every key's popup at this
 * same wide size. Pulled from the same everyday symbol set as [dev.omakey.core.layout.Layouts.Symbols1]'s
 * top rows. */
internal val EXTENDED_POPUP_SYMBOLS = listOf(
    "@", "#", "$", "_", "&", "-", "+", "(", ")", "/", "*", "\"", ":", ";", "!", "?",
)

/** The long-press popup's cell sizes and side padding. One set of numbers for the overlay that
 * draws the cells and the gesture loop that picks one — see [dev.omakey.core.layout.PopupStripGeometry]. */
private val POPUP_PADDING = 8.dp

/** How far a Backspace slide moves for each further word it highlights: about a key's width. */
private val BACKSPACE_SLIDE_STEP = 30.dp

/** The same when it highlights letters: short enough to clear a word in one slide, long enough to
 * stop on the letter you mean. */
private val BACKSPACE_SLIDE_LETTER_STEP = 10.dp
private val POPUP_MIN_CELL = 36.dp
private val POPUP_MAX_CELL = 56.dp
private val POPUP_STRIP_HEIGHT = 56.dp

@Composable
internal fun KeyGrid(
    viewModel: KeyboardViewModel,
    uiState: dev.omakey.app.keyboard.KeyboardUiState,
    theme: OmakeyTheme,
    layoutSettings: dev.omakey.core.layout.LayoutSettings,
    effectiveRows: List<LayoutKeyRow>,
    rowHeightDp: Int,
    gridHeightDp: Int,
    homeRowIndex: Int,
    accessibleMode: Boolean,
    touchSlopPx: Float,
    hitTester: KeyHitTester,
    keyLookupByCode: (Int) -> KeyDefinition?,
    keyBoundsState: androidx.compose.runtime.MutableState<Map<Int, Pair<KeyDefinition, Rect>>>,
    scope: kotlinx.coroutines.CoroutineScope,
    onKeyTapStable: (Int) -> Unit,
    ancestorCoordinatesStable: () -> androidx.compose.ui.layout.LayoutCoordinates?,
    onKeysAreaPositioned: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onPreviewKey: (Int) -> Unit,
    tapPreview: TapPreviewState,
    onOpenSettings: () -> Unit,
    feedback: KeyboardFeedback,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    /** The key-bounds entry (`row * 1000 + index`) of the held key, not its code: a split keyboard
     * has two G keys, and only the one under the finger should light up. */
    pressedKeyEntry: () -> Int?,
    /** Takes the held key's entry, or null when nothing is held. */
    onPressedKeyChange: (Int?) -> Unit,
    /** The key-bounds entry under a point, or null over a gap or outside every key. */
    keyEntryAt: (Float, Float) -> Int?,
    /** Tells the preview which copy of a key a second finger tapped (see onPreviewKey). */
    onPreviewEntry: (Int?) -> Unit = {},
) {
    val gestureSettings = uiState.gestureSettings
    // Compact mode hides the spacebar, so swipe right is the space there whatever the setting says.
    val swipeRightSpace = dev.omakey.core.layout.CompactMode.swipeRightTypesSpace(
        gestureSettings.swipeRightForSpace,
        dev.omakey.core.layout.CompactMode.applies(
            dev.omakey.core.layout.CompactMode.active(layoutSettings.compactMode, accessibleMode, tilePanelOpen = false),
            uiState.layout.id,
        ),
    )
    // Bumped on every swipe-left word delete — drives [shimmerProgress] below. A plain counter
    // rather than a boolean so repeated deletes in quick succession each restart the animation
    // (a `LaunchedEffect` keyed on an unchanging `true` wouldn't refire).
    var deleteShimmerTrigger by remember { mutableIntStateOf(0) }
    val onSwipeDeleteTriggeredStable = remember { { deleteShimmerTrigger += 1 } }
    // Owned here (not inside KeyRowView) specifically so it survives a layout switch — KeyGrid
    // itself never leaves composition when the layout swaps between ABC/Symbols (only the row
    // contents underneath change), unlike the old per-row `if (isHomeRow) LaunchedEffect(...)`
    // this replaced, which got torn down and remounted whenever `isHomeRow` flipped, causing the
    // shimmer to misfire on every trip back to ABC (real bug, see [KeyRowView]'s own doc on the
    // `shimmerProgress` param for the full explanation).
    val shimmerProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(deleteShimmerTrigger) {
        if (deleteShimmerTrigger == 0) return@LaunchedEffect
        shimmerProgress.snapTo(1f)
        shimmerProgress.animateTo(
            0f,
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 225,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
        )
    }
    // Long-press-and-drag special-character popup (see AccentDragState's own doc) — this whole
    // touch's "held key" and which of its options is currently under the finger, or null when no
    // long-press-with-popup-chars is in progress. Local to KeyGrid (not hoisted to KeyboardRoot)
    // since it's scoped to a single continuous touch that starts and ends inside this composable's
    // own pointerInput loop.
    var accentDragState by remember { mutableStateOf<AccentDragState?>(null) }
    // Symbol-mode fade (replaces the old floating popup/tooltip): a long-press-with-popupChars
    // now fades the whole key grid from ABC into a full-width symbol strip instead of popping a
    // small box above the held key, and fades back to ABC on release — see [SymbolModeOverlay].
    // [lastAccentDragState] retains the final state through the fade-*out* half of that animation,
    // since [accentDragState] itself already goes back to null the instant the finger lifts (see
    // the UP branch below) but the overlay still needs something to render while animating away.
    var lastAccentDragState by remember { mutableStateOf<AccentDragState?>(null) }
    // The symbols page's key bounds while a held letter peeks at it (SymbolPeekOverlay), in the
    // same coordinates as the finger, so the symbol drawn under it is the one picked.
    val peekBounds = remember { mutableStateOf<Map<Int, Pair<KeyDefinition, Rect>>>(emptyMap()) }
    if (accentDragState != null) lastAccentDragState = accentDragState
    val symbolModeAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    // The bar's number page swaps its digits for symbols while the peek shows (its first row is
    // the digits already), as it does on the real ?123 page.
    val peekShowing = accentDragState?.peekPage != null
    androidx.compose.runtime.LaunchedEffect(peekShowing) { viewModel.onSymbolPeekChanged(peekShowing) }
    androidx.compose.runtime.LaunchedEffect(accentDragState != null) {
        symbolModeAlpha.animateTo(
            if (accentDragState != null) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(160),
        )
    }
    // Spacebar trackpad (see SpacebarTrackpad): while the spacebar is held, the keys fade out and
    // TrackpadOverlay fades in with the "Select all" pill, a hint line and a circle under the finger.
    // [trackpadShown] is true while it is showing. The finger's spot lives in [trackpadFinger],
    // which only TrackpadOverlay's offset lambda reads (layout phase), so following the finger
    // never recomposes the key grid; it also keeps its last spot through the fade-out.
    var trackpadShown by remember { mutableStateOf(false) }
    var trackpadOnPill by remember { mutableStateOf(false) }
    // Select all already done in this hold (reaching the pill does it once).
    var trackpadSelectedAll by remember { mutableStateOf(false) }
    // Select mode: a second finger went down, or the finger reached the "Select" pill. Moving then
    // extends the selection instead of moving the cursor, for the rest of the hold.
    var trackpadSelecting by remember { mutableStateOf(false) }
    val trackpadFinger = remember { mutableStateOf(Offset.Zero) }
    val trackpadAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(trackpadShown) {
        trackpadAlpha.animateTo(
            if (trackpadShown) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(160),
        )
    }
    val isGridModeOuter = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(gridHeightDp.dp)
            .onGloballyPositioned(onKeysAreaPositioned)
            // Plain, official Modifier.border() directly on this same Box — real bug, fixed: a
            // region-level border on an *ancestor* Column kept getting silently covered by this
            // Box's own descendants' opaque key backgrounds (e.g. the top-left key's own fill
            // sits exactly at this Box's top-left corner, painting over anything an ancestor drew
            // there via drawBehind). border() draws on top of all descendant content regardless
            // of nesting depth, guaranteed, so applying it directly here has no such ambiguity.
            // Its own cells already draw right+bottom only (gridCellBorder), so this border's own
            // right/bottom edges just redundantly overlap those (same pixels, no visible
            // doubling) while its top/left edges are the only real contributor there.
            .let { m -> if (isGridModeOuter) m.border(theme.gridBorderWidth.toDp(), theme.gridBorderColor.toComposeColor()) else m }
            .let { base ->
                if (accessibleMode) {
                    base // gesture capture skipped entirely — keys below are individually clickable
                } else {
                    // sensitivity/showKeyPopup are keys here (not just captured) so a change made
                    // in Settings while the keyboard is open takes effect on the very next gesture,
                    // not only after the layout itself changes.
                    base.pointerInput(uiState.layout.id, uiState.currency, gestureSettings.twoThumbAction, gestureSettings.twoThumbDistance, gestureSettings.twoThumbDownHides, touchSlopPx, gestureSettings.swipeSensitivity, gestureSettings.relaxedSwipeAngle, gestureSettings.showKeyPopup, gestureSettings.longPressDelayMs, gestureSettings.backspaceRepeatMs, gestureSettings.backspaceSlideLetters, layoutSettings.secondarySymbolsShown, layoutSettings.popupSymbols, swipeRightSpace, effectiveRows.size, uiState.baseRowCount) {
                        val thresholds = GestureThresholds(
                            // Was previously hardcoded to 12f — smaller than the system's real
                            // touch slop, which meant ordinary finger movement during normal
                            // (esp. fast) typing crossed out of "pure tap" territory too easily,
                            // landing in SWIPE_CANDIDATE more often than intended.
                            touchSlopPx = touchSlopPx,
                            // Base fractions lowered from 0.18/0.25 — still tunable per-user via
                            // the sensitivity multiplier, but the out-of-the-box default should
                            // not require a near-full-width swipe just to delete a word.
                            minSwipeDistancePxHorizontal = dev.omakey.core.layout.SwipeDistance.horizontalPx(size.width.toFloat(), gestureSettings.swipeSensitivity),
                            // Against the full keyboard's height: compact draws a row fewer, and
                            // vertical swipes used to fire a quarter sooner there.
                            minSwipeDistancePxVertical = dev.omakey.core.layout.SwipeDistance.verticalPx(
                                size.height.toFloat(), effectiveRows.size, uiState.baseRowCount, gestureSettings.swipeSensitivity,
                            ),
                            relaxedHorizontal = gestureSettings.relaxedSwipeAngle,
                        )
                        val machine = GestureStateMachine(thresholds, hitTester)
                        // When each finger's keystroke sounds: on its down, as a real key does,
                        // with a release on lift only for a plain tap. See TouchFeedbackPlan.
                        val touchPlan = TouchFeedbackPlan()
                        fun keyDownFeedback(pointerId: Long, x: Float, y: Float) {
                            val code = hitTester.keyCodeAt(x, y)
                            val isCharacter = keyLookupByCode(code)?.keyType == dev.omakey.core.layout.KeyType.CHARACTER
                            touchPlan.down(pointerId, code, isCharacter) ?: return
                            // A grid position, not a key identity, so Kalimba plays in tune on any
                            // layout or language.
                            val column = (x / size.width.coerceAtLeast(1) * 10).toInt().coerceIn(0, 9)
                            val row = (y / size.height.coerceAtLeast(1) * 4).toInt().coerceIn(0, 3)
                            feedback.onKeyDown(code, isCharacter, column, row)
                        }
                        // Parent of the jobs a touch starts (held-Backspace repeat, swipe-and-hold
                        // delete), made a child of this handler's own coroutine. A touch's
                        // finger-up cancels them, but a touch can also end without one: this
                        // handler restarts whenever a key above changes (the long-press symbols
                        // field changes popupSymbols on every edit, so swipe-deleting in it did
                        // exactly that) or leaves composition. Launched in the outer `scope`
                        // alone, they kept deleting and vibrating forever, even with the
                        // keyboard closed; parented here they end with the handler.
                        val touchJobsParent = Job(currentCoroutineContext()[Job])
                        // A handler that restarts or leaves composition mid-hold never sees the
                        // finger lift; bring the keys back anyway so they can't stay hidden, and
                        // let go of the held key: a hold that switches language or opens a panel
                        // ends the handler itself, and left its key lit with its bubble up.
                        touchJobsParent.invokeOnCompletion {
                            onPressedKeyChange(null)
                            tapPreview.hide()
                            trackpadShown = false
                            trackpadOnPill = false
                            trackpadSelectedAll = false
                            trackpadSelecting = false
                        }

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // A new gesture starts with every finger up: drop any whose lift
                            // the last gesture never saw.
                            touchPlan.forgetAll()
                            val downTime = System.currentTimeMillis()
                            onPressedKeyChange(keyEntryAt(down.position.x, down.position.y))
                            machine.onTouch(TouchSample(down.position.x, down.position.y, downTime, TouchAction.DOWN))
                            keyDownFeedback(down.id.value, down.position.x, down.position.y)

                            // Long-press-and-drag-to-move-cursor (spacebar only): once engaged,
                            // this whole gesture is "consumed" by cursor dragging — the normal
                            // GestureStateMachine tap/swipe path below is skipped entirely for the
                            // rest of this touch (see the `if (!cursorDragActive)` guards), same
                            // idea as how held-BACKSPACE-repeat/held-SHIFT-caps-lock already
                            // short-circuit the generic long-press fallback.
                            var cursorDragActive = false
                            var cursorDragAnchorX = down.position.x
                            // The vertical twin of cursorDragAnchorX: up and down move a line.
                            var cursorDragAnchorY = down.position.y
                            // The last move's spot and time, for the speed that sets the step size.
                            var cursorLastPosition = down.position
                            var cursorLastMoveAtMs = 0L
                            // Where the finger is now, not where it landed: the hold engages [longPressDelayMs]
                            // later, by which time a thumb has usually drifted. The trackpad's circle
                            // and cursor anchor start here, so neither jumps on the first move.
                            var lastPointer = down.position
                            // Whether the held spacebar actually moved the cursor. Released
                            // without moving, the hold was just a slow tap and types a space, as a
                            // held letter types its letter. It used to type nothing, which made
                            // the spacebar feel less sensitive than the other keys.
                            var cursorDragMoved = false
                            // Cursor steps this touch, so a long slide's ticks get lighter.
                            var cursorSteps = 0
                            val cursorDragStepPx = 10.dp.toPx()
                            val cursorLineStepPx = TRACKPAD_LINE_STEP.toPx()

                            // Swipe-left-and-hold repeats the delete-word gesture, matching held-
                            // BACKSPACE's repeat-delete convention — started the instant the swipe
                            // itself commits (see the MOVE branch below), cancelled the moment the
                            // finger lifts or this touch resolves some other way, same lifecycle as
                            // [longPressJob].
                            var swipeDeleteHoldJob: Job? = null
                            // Whether the finger has moved since the accent popup opened. Until it
                            // has, the popup keeps its initial pick — the plain letter, or the hint
                            // when hints are shown — instead of whatever cell happens to be drawn
                            // under the spot the finger is already resting on.
                            var accentMoved = false
                            // Backspace slide (Reddit, 2026-12-20, as on Gboard): Backspace held,
                            // then slid left, highlights a word (or a letter, by setting) per
                            // step, back right gives them back, and lifting deletes what is
                            // highlighted. See BackspaceHold.
                            var backspaceHeldAt: androidx.compose.ui.geometry.Offset? = null
                            var backspaceRepeating = false
                            var backspaceSlide = false
                            var backspaceSlideAnchorX = 0f
                            val backspaceSlideStepPx = (if (gestureSettings.backspaceSlideLetters) BACKSPACE_SLIDE_LETTER_STEP else BACKSPACE_SLIDE_STEP).toPx()

                            val longPressJob: Job = scope.launch(touchJobsParent) {
                                delay(gestureSettings.longPressDelayMs.toLong())
                                if (isActive) {
                                    val event = machine.onLongPressTimerFired(down.position.x, down.position.y)
                                    val heldKey = (event as? GestureEvent.KeyLongPress)?.let { keyLookupByCode(it.keyCode) }
                                    if (heldKey?.code == SpecialKeyCode.BACKSPACE) {
                                        // Held: from here a slide left highlights. A tick says so.
                                        backspaceHeldAt = lastPointer
                                        feedback.play(FeedbackEvent.VARIANT_PICK)
                                        touchPlan.suppressRelease(down.id.value)
                                        delay(BackspaceHold.REPEAT_PAUSE_MS)
                                        backspaceRepeating = true
                                        // Repeat-delete while held, matching standard keyboard
                                        // convention — stops as soon as the finger lifts, since
                                        // that cancels this whole job (see the UP branch below).
                                        // Stops once there is nothing left to delete, so it
                                        // doesn't keep vibrating at an empty field.
                                        var repeats = 0
                                        while (isActive && viewModel.canDeleteBackward()) {
                                            // Each repeat a little lighter and quieter, so a
                                            // hold never builds into a buzz.
                                            feedback.play(FeedbackEvent.BACKSPACE, repeat = ++repeats)
                                            viewModel.onKeyTap(SpecialKeyCode.BACKSPACE)
                                            delay(gestureSettings.backspaceRepeatMs.toLong())
                                        }
                                    } else if (heldKey?.code == SpecialKeyCode.SHIFT) {
                                        // Holding shift engages caps lock (stays on until shift is
                                        // tapped again), distinct from a plain tap's one-shot
                                        // "capitalize just the next letter" — matches standard
                                        // mobile keyboard convention. Routing this through the
                                        // generic KeyLongPress -> onKeyTap fallback below would
                                        // just toggle one-shot shift a second time instead.
                                        touchPlan.suppressRelease(down.id.value)
                                        feedback.play(FeedbackEvent.MODIFIER)
                                        viewModel.enableCapsLock()
                                    } else if (heldKey?.code == SpecialKeyCode.SPACE) {
                                        touchPlan.suppressRelease(down.id.value)
                                        feedback.play(FeedbackEvent.VARIANT_PICK)
                                        cursorDragActive = true
                                        cursorDragAnchorX = lastPointer.x
                                        cursorDragAnchorY = lastPointer.y
                                        cursorLastPosition = lastPointer
                                        cursorLastMoveAtMs = android.os.SystemClock.uptimeMillis()
                                        // The keys hide into the trackpad: no key is pressed now.
                                        onPressedKeyChange(null)
                                        tapPreview.hide()
                                        trackpadOnPill = false
                                        trackpadSelectedAll = false
                                        trackpadSelecting = false
                                        trackpadFinger.value = lastPointer
                                        trackpadShown = true
                                    } else if (gestureSettings.showKeyPopup && heldKey != null && heldKey.popupChars.isNotEmpty() &&
                                        layoutSettings.popupSymbols.isEmpty() && heldKey.keyType == dev.omakey.core.layout.KeyType.CHARACTER &&
                                        heldKey.label.firstOrNull()?.isLetter() == true &&
                                        heldKey.popupChars.none { option -> option.any { it.isLetter() } }
                                    ) {
                                        // A letter whose long-press holds only symbols: the keys
                                        // turn into the ?123 page while it is held. Slide to any
                                        // symbol and lift to type it; the letters come back on
                                        // lift. A letter with accents (é on e) keeps its strip
                                        // below, and so does every key when the user set their own
                                        // long-press symbols — those are the whole popup.
                                        touchPlan.suppressRelease(down.id.value)
                                        feedback.play(FeedbackEvent.VARIANT_PICK)
                                        accentMoved = false
                                        tapPreview.hide()
                                        peekBounds.value = emptyMap()
                                        accentDragState = AccentDragState(
                                            key = heldKey,
                                            options = emptyList(),
                                            highlightedIndex = 0,
                                            peekPage = viewModel.symbolsPage(),
                                            // The key in the held letter's place on the page:
                                            // what the letter's corner hint advertises.
                                            peekText = heldKey.secondarySymbol,
                                        )
                                    } else if (gestureSettings.showKeyPopup && heldKey != null && heldKey.popupChars.isNotEmpty()) {
                                        // Enters accent-drag mode instead of the generic
                                        // KeyLongPress fallback below — see AccentDragState's doc
                                        // and the MOVE/UP handling further down for how the rest
                                        // of this same touch drives it.
                                        touchPlan.suppressRelease(down.id.value)
                                        feedback.play(FeedbackEvent.VARIANT_PICK)
                                        // With hints on keys, a plain hold-and-release types the
                                        // hint — the symbol the key advertises — as on keyboards
                                        // that draw these; sliding still reaches the others.
                                        val hintIndex = heldKey.secondarySymbol
                                            ?.takeIf { layoutSettings.secondarySymbolsShown }
                                            ?.let { heldKey.popupChars.indexOf(it) + 1 }
                                            ?.takeIf { it > 0 }
                                        accentMoved = false
                                        tapPreview.hide()
                                        accentDragState = AccentDragState(
                                            key = heldKey,
                                            options = listOf(heldKey.label) + heldKey.popupChars,
                                            highlightedIndex = hintIndex ?: 0,
                                            heldRect = keyEntryAt(down.position.x, down.position.y)?.let { keyBoundsState.value[it]?.second },
                                        )
                                    } else {
                                        handleGestureEvent(
                                            event, viewModel, keyLookupByCode, swipeRightSpace,
                                            onPreviewKey, onOpenSettings, feedback,
                                            onSwipeDeleteTriggered = onSwipeDeleteTriggeredStable,
                                        )
                                    }
                                }
                            }

                            // Two thumbs on opposite corner keys (TwoThumbSwipe): set once the
                            // second lands, and from then on this touch is only that swipe.
                            var twoThumb: TwoThumbTrack? = null

                            var settled = false
                            while (!settled) {
                                val event = awaitPointerEvent()

                                val now = System.currentTimeMillis()

                                val track = twoThumb
                                if (track != null) {
                                    for (c in event.changes) {
                                        if (c.id == down.id && c.pressed) track.yA = c.position.y
                                        if (c.id == track.otherId && c.pressed) track.yB = c.position.y
                                    }
                                    val up = track.start == dev.omakey.core.gesture.TwoThumbSwipe.Start.BOTTOM_CORNERS
                                    val sign = if (up) -1f else 1f
                                    if (!track.fired && dev.omakey.core.gesture.TwoThumbSwipe.reached(
                                            (track.yA - track.startA) * sign, (track.yB - track.startB) * sign,
                                            size.height.toFloat(), gestureSettings.twoThumbDistance,
                                        )
                                    ) {
                                        track.fired = true
                                        if (viewModel.onTwoThumbSwipe(up)) feedback.play(FeedbackEvent.PAGE_SWIPE)
                                    }
                                    // Done when both thumbs are off the glass.
                                    if (event.changes.none { (it.id == down.id || it.id == track.otherId) && it.pressed }) settled = true
                                    continue
                                }
                                if (!cursorDragActive && accentDragState == null && machine.isPendingTap() &&
                                    dev.omakey.core.gesture.TwoThumbSwipe.Action.of(gestureSettings.twoThumbAction) != dev.omakey.core.gesture.TwoThumbSwipe.Action.OFF
                                ) {
                                    val other = event.changes.firstOrNull { it.id != down.id && it.changedToDownIgnoreConsumed() }
                                    val primary = event.changes.firstOrNull { it.id == down.id }
                                    if (other != null && primary?.pressed == true) {
                                        val start = dev.omakey.core.gesture.TwoThumbSwipe.start(
                                            first = hitTester.keyCodeAt(down.position.x, down.position.y),
                                            second = hitTester.keyCodeAt(other.position.x, other.position.y),
                                            topRow = effectiveRows.first().keys.map { it.code },
                                            bottomRow = effectiveRows.last().keys.map { it.code },
                                            topAllowed = viewModel.twoThumbDownAvailable(),
                                        )
                                        if (start != null) {
                                            // Neither corner key types, and holding Enter can't
                                            // open emoji part-way through.
                                            longPressJob.cancel()
                                            machine.cancel()
                                            onPressedKeyChange(null)
                                            tapPreview.hide()
                                            touchPlan.suppressRelease(down.id.value)
                                            twoThumb = TwoThumbTrack(
                                                start = start,
                                                otherId = other.id,
                                                startA = primary.position.y,
                                                startB = other.position.y,
                                            )
                                            continue
                                        }
                                    }
                                }

                                // Multi-touch key rollover: this loop only tracks `down.id`, the
                                // pointer that started this gesture. Fast typists' fingers overlap
                                // in time — a second finger can land on another key before the
                                // first one lifts. Without this, that second touch is never seen as
                                // a "first down" by the next awaitEachGesture iteration (it already
                                // transitioned to pressed in the past) and its key press is silently
                                // dropped. Any other pointer that goes down mid-gesture is typed
                                // immediately as a plain tap — simultaneous secondary fingers during
                                // typing are never meant as swipes, so no need to route them through
                                // the swipe/long-press machine.
                                if (!cursorDragActive && accentDragState == null) {
                                    event.changes.forEach { other ->
                                        if (other.id != down.id && other.changedToDownIgnoreConsumed()) {
                                            val code = hitTester.keyCodeAt(other.position.x, other.position.y)
                                            if (code != 0) {
                                                // The primary touch (down.id) was pressed *first*
                                                // but, unless finalized here, only commits its own
                                                // character at its own eventual UP — which, during a
                                                // fast rollover, can easily land after this second
                                                // key's tap and silently transpose the two (e.g.
                                                // typing "so" fast committing "os"). If the primary
                                                // is still ambiguous (hasn't already resolved into a
                                                // swipe or long-press), a second finger landing
                                                // elsewhere is an unambiguous signal that it was just
                                                // a tap — finalize it as one right now, before this
                                                // key, so commit order matches press order.
                                                if (machine.isPendingTap()) {
                                                    touchPlan.resolvedTap(down.id.value)
                                                    longPressJob.cancel()
                                                    onPressedKeyChange(null)
                                                    val primaryPosition = event.changes.firstOrNull { it.id == down.id }?.position
                                                        ?: down.position
                                                    val primaryEvent = machine.onTouch(
                                                        TouchSample(primaryPosition.x, primaryPosition.y, now, TouchAction.UP),
                                                    )
                                                    handleGestureEvent(
                                                        primaryEvent, viewModel, keyLookupByCode, swipeRightSpace,
                                                        onPreviewKey, onOpenSettings, feedback,
                                                        onSwipeDeleteTriggered = onSwipeDeleteTriggeredStable,
                                                        keyAt = { x, y -> keyEntryAt(x, y)?.let { keyBoundsState.value[it] } },
                                                    )
                                                } else if (backspaceHeldAt != null && !backspaceRepeating && !backspaceSlide) {
                                                    // A held Backspace whose delete waits for the
                                                    // lift: now, or it would take this key's letter.
                                                    longPressJob.cancel()
                                                    backspaceHeldAt = null
                                                    feedback.play(FeedbackEvent.BACKSPACE)
                                                    viewModel.onKeyTap(SpecialKeyCode.BACKSPACE)
                                                }
                                                keyDownFeedback(other.id.value, other.position.x, other.position.y)
                                                // The copy this finger is on, so a split keyboard's
                                                // right-hand G previews over itself, not the left one.
                                                onPreviewEntry(keyEntryAt(other.position.x, other.position.y))
                                                onPreviewKey(code)
                                                tapKey(
                                                    viewModel, code, other.position.x, other.position.y,
                                                    keyEntryAt(other.position.x, other.position.y)?.let { keyBoundsState.value[it] },
                                                )
                                            }
                                        }
                                    }
                                }

                                // A second finger on the trackpad: select mode, as on iOS. Moving
                                // the first finger now extends a selection from the cursor.
                                if (cursorDragActive && !trackpadSelecting && !trackpadSelectedAll &&
                                    event.changes.any { it.id != down.id && it.changedToDownIgnoreConsumed() }
                                ) {
                                    trackpadSelecting = true
                                    feedback.play(FeedbackEvent.VARIANT_PICK)
                                }

                                // A rolled-over finger lifting: its release, if it was a plain tap.
                                event.changes.forEach { other ->
                                    if (other.id != down.id && (other.previousPressed && !other.pressed) &&
                                        touchPlan.up(other.id.value, cancelled = other.isConsumed, tapResolved = true) != null
                                    ) {
                                        feedback.onKeyUp()
                                    }
                                }

                                val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                if (change.pressed) lastPointer = change.position
                                val dragState = accentDragState
                                if (!change.pressed) {
                                    longPressJob.cancel()
                                    swipeDeleteHoldJob?.cancel()
                                    onPressedKeyChange(null)
                                    if (cursorDragActive) {
                                        // This loop never consumes the primary pointer, so a
                                        // consumed lift is Compose cancelling the touch.
                                        // Lifting in select mode keeps the selection; it never types a space.
                                        when (SpacebarTrackpad.onLift(trackpadOnPill, cursorDragMoved || trackpadSelecting, cancelled = change.isConsumed, selectedAll = trackpadSelectedAll)) {
                                            SpacebarTrackpad.Lift.SELECT_ALL -> {
                                                feedback.play(FeedbackEvent.ACTION)
                                                viewModel.onSelectAll()
                                            }
                                            SpacebarTrackpad.Lift.SPACE -> {
                                                onPreviewKey(SpecialKeyCode.SPACE)
                                                viewModel.onKeyTap(SpecialKeyCode.SPACE)
                                            }
                                            SpacebarTrackpad.Lift.NOTHING -> Unit
                                        }
                                        trackpadShown = false
                                        trackpadOnPill = false
                                        trackpadSelectedAll = false
                                        trackpadSelecting = false
                                        touchPlan.up(down.id.value, cancelled = true, tapResolved = false)
                                        settled = true
                                    } else if (backspaceSlide) {
                                        // A consumed lift is Compose cancelling the touch: give the
                                        // highlighted text back rather than delete them.
                                        if (viewModel.endBackspaceSelect(delete = !change.isConsumed)) {
                                            feedback.play(FeedbackEvent.SWIPE_DELETE)
                                            onSwipeDeleteTriggeredStable()
                                        }
                                        machine.onTouch(TouchSample(change.position.x, change.position.y, now, TouchAction.UP))
                                        touchPlan.up(down.id.value, cancelled = true, tapResolved = false)
                                        settled = true
                                    } else if (backspaceHeldAt != null) {
                                        if (BackspaceHold.liftDeletesOne(held = true, backspaceRepeating, cancelled = change.isConsumed)) {
                                            feedback.play(FeedbackEvent.BACKSPACE)
                                            viewModel.onKeyTap(SpecialKeyCode.BACKSPACE)
                                        }
                                        machine.onTouch(TouchSample(change.position.x, change.position.y, now, TouchAction.UP))
                                        touchPlan.up(down.id.value, cancelled = true, tapResolved = false)
                                        settled = true
                                    } else if (dragState != null) {
                                        // Commits whichever option is selected: the one the finger
                                        // slid onto, or — if it never moved — the plain letter, or
                                        // the hint when hints are shown on keys. In a peek, the
                                        // symbol under the finger (nothing over ABC and the like).
                                        if (dragState.peekPage != null) {
                                            // Before the finger moves: the held letter's own symbol.
                                            // After: whatever key is under it, special keys included.
                                            val lift = if (dragState.peekEntry == null) {
                                                dragState.peekText?.let { dev.omakey.core.layout.SymbolPeek.Lift.Type(it) }
                                                    ?: dev.omakey.core.layout.SymbolPeek.Lift.Cancel
                                            } else {
                                                dev.omakey.core.layout.SymbolPeek.liftOn(peekBounds.value[dragState.peekEntry]?.first)
                                            }
                                            when (lift) {
                                                is dev.omakey.core.layout.SymbolPeek.Lift.Type -> viewModel.onAccentSelected(lift.text)
                                                is dev.omakey.core.layout.SymbolPeek.Lift.Tap -> handleGestureEvent(
                                                    GestureEvent.KeyTap(lift.code, change.position.x, change.position.y),
                                                    viewModel, keyLookupByCode, swipeRightSpace,
                                                    onPreviewKey, onOpenSettings, feedback,
                                                    onSwipeDeleteTriggered = onSwipeDeleteTriggeredStable,
                                                )
                                                dev.omakey.core.layout.SymbolPeek.Lift.Cancel -> Unit
                                            }
                                        } else {
                                            dragState.options.getOrNull(dragState.highlightedIndex)
                                                ?.let { viewModel.onAccentSelected(it) }
                                        }
                                        accentDragState = null
                                        machine.onTouch(TouchSample(change.position.x, change.position.y, now, TouchAction.UP))
                                        touchPlan.up(down.id.value, cancelled = true, tapResolved = false)
                                        settled = true
                                    } else {
                                        val gestureEvent = machine.onTouch(
                                            TouchSample(change.position.x, change.position.y, now, TouchAction.UP),
                                        )
                                        handleGestureEvent(
                                            gestureEvent, viewModel, keyLookupByCode, swipeRightSpace,
                                            onPreviewKey, onOpenSettings, feedback,
                                            onSwipeDeleteTriggered = onSwipeDeleteTriggeredStable,
                                            keyAt = { x, y -> keyEntryAt(x, y)?.let { keyBoundsState.value[it] } },
                                        )
                                        // A release only for a plain tap; a held key that typed
                                        // its letter, a too-long press, a cancel stay quiet.
                                        val released = touchPlan.up(
                                            down.id.value,
                                            cancelled = change.isConsumed,
                                            tapResolved = gestureEvent is GestureEvent.KeyTap,
                                        )
                                        if (released != null) feedback.onKeyUp()
                                        settled = true
                                    }
                                } else if (cursorDragActive) {
                                    trackpadFinger.value = change.position
                                    // Read per move: the grid can be resized (floating, one-handed)
                                    // without this handler restarting.
                                    val pillBounds = SpacebarTrackpad.selectAllPill(
                                        gridWidth = size.width.toFloat(),
                                        pillWidth = TRACKPAD_PILL_WIDTH.toPx(),
                                        pillHeight = TRACKPAD_PILL_HEIGHT.toPx(),
                                        topMargin = TRACKPAD_PILL_TOP.toPx(),
                                        edgeMargin = TRACKPAD_PILL_EDGE.toPx(),
                                    )
                                    val nowOnPill = SpacebarTrackpad.onPill(
                                        change.position.x, change.position.y, pillBounds, TRACKPAD_PILL_SLOP.toPx(),
                                    )
                                    if (nowOnPill != trackpadOnPill) {
                                        trackpadOnPill = nowOnPill
                                        if (nowOnPill) {
                                            feedback.play(FeedbackEvent.VARIANT_PICK)
                                            // Selects the moment the finger gets there, as Fleksy does.
                                            if (SpacebarTrackpad.onReachPill(trackpadSelectedAll)) {
                                                trackpadSelectedAll = true
                                                // A trip to the pill is a move: lifting after it
                                                // never types a space.
                                                cursorDragMoved = true
                                                viewModel.selectAllKeepingPlace()
                                            }
                                        } else {
                                            // Select all lasts only while on the pill.
                                            if (SpacebarTrackpad.onLeavePill(trackpadSelectedAll)) {
                                                trackpadSelectedAll = false
                                                viewModel.undoSelectAll()
                                            }
                                            // Pick cursor movement up from here, so the slide made
                                            // while on the pill doesn't jump the cursor.
                                            cursorDragAnchorX = change.position.x
                                            cursorDragAnchorY = change.position.y
                                        }
                                    }
                                    // The finger's speed since the last move decides how many steps
                                    // one step's distance is worth (SpacebarTrackpad.stepMultiplier).
                                    val nowMs = android.os.SystemClock.uptimeMillis()
                                    val speed = (change.position - cursorLastPosition).getDistance() /
                                        (nowMs - cursorLastMoveAtMs).coerceAtLeast(1L).toFloat()
                                    cursorLastPosition = change.position
                                    cursorLastMoveAtMs = nowMs
                                    if (nowOnPill || trackpadSelectedAll) {
                                        // On the pill, movement aims at it, and moving the cursor
                                        // would undo the Select all it is showing.
                                    } else {
                                        val multiplier = SpacebarTrackpad.stepMultiplier(speed)
                                        val across = SpacebarTrackpad.stepsIn(change.position.x - cursorDragAnchorX, cursorDragStepPx)
                                        if (across != 0) {
                                            cursorDragMoved = true
                                            feedback.play(FeedbackEvent.CURSOR_STEP, repeat = ++cursorSteps)
                                            repeat(kotlin.math.abs(across) * multiplier) {
                                                viewModel.moveCursor(forward = across > 0, select = trackpadSelecting)
                                            }
                                            cursorDragAnchorX += across * cursorDragStepPx
                                        }
                                        // Lines need a longer slide than characters, so a sideways
                                        // slide that drifts a little doesn't change line. Not sped
                                        // up: a few lines at a time is easy to overshoot.
                                        val lines = SpacebarTrackpad.stepsIn(change.position.y - cursorDragAnchorY, cursorLineStepPx)
                                        if (lines != 0) {
                                            cursorDragMoved = true
                                            feedback.play(FeedbackEvent.CURSOR_STEP, repeat = ++cursorSteps)
                                            repeat(kotlin.math.abs(lines)) {
                                                viewModel.moveCursorLine(down = lines > 0, select = trackpadSelecting)
                                            }
                                            cursorDragAnchorY += lines * cursorLineStepPx
                                        }
                                    }
                                } else if (backspaceSlide) {
                                    // One word or letter per step left of where the slide began; the first
                                    // as soon as it begins, so a short slide still takes one.
                                    val steps = 1 + kotlin.math.floor((backspaceSlideAnchorX - change.position.x) / backspaceSlideStepPx).toInt()
                                    if (viewModel.backspaceSelectSteps(steps.coerceAtLeast(0))) feedback.play(FeedbackEvent.CURSOR_STEP)
                                } else if (dragState != null) {
                                    // The option drawn under the finger is the one selected — the
                                    // cells' positions come from the same PopupStripGeometry the
                                    // overlay draws them with. Real bug, reported for "ё": selection
                                    // used to go by drag *distance* from the held key while the cells
                                    // were drawn centred elsewhere, so sliding onto the option you
                                    // could see picked a different one, or none. Centred cells are
                                    // reachable from any key, including right-edge ones (P, L, М),
                                    // which is what the distance scheme was originally for.
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (!accentMoved && kotlin.math.abs(dx) < touchSlopPx && kotlin.math.abs(dy) < touchSlopPx) {
                                        // Still resting where the long-press landed.
                                    } else if (dragState.peekPage != null) {
                                        accentMoved = true
                                        val hit = peekBounds.value.entries.firstOrNull { it.value.second.contains(change.position) }
                                        if (hit != null && hit.key != dragState.peekEntry) {
                                            val key = hit.value.first
                                            // Type first: a special key's code is negative, and
                                            // asking it for its text throws (the crash sliding
                                            // over ABC or backspace).
                                            val text = if (key.keyType == dev.omakey.core.layout.KeyType.CHARACTER) key.committedText else null
                                            // A tick for every key that acts on lift: spacebar,
                                            // enter and the like do now (SymbolPeek); ABC doesn't.
                                            val acts = dev.omakey.core.layout.SymbolPeek.liftOn(key) != dev.omakey.core.layout.SymbolPeek.Lift.Cancel
                                            if (acts && (text == null || text != dragState.peekText)) feedback.play(FeedbackEvent.VARIANT_PICK)
                                            accentDragState = dragState.copy(peekEntry = hit.key, peekText = text)
                                        }
                                    } else {
                                        accentMoved = true
                                        val widthPx = size.width.toFloat()
                                        val paddingPx = POPUP_PADDING.toPx()
                                        val minCellPx = POPUP_MIN_CELL.toPx()
                                        val maxCellPx = POPUP_MAX_CELL.toPx()
                                        val maxCells = dev.omakey.core.layout.PopupStripGeometry.maxCells(widthPx, paddingPx, minCellPx)
                                        var options = dragState.options
                                        // options[0] is the plain letter, in the cell over the
                                        // held key, so a hold by mistake can slide back to it.
                                        var geometry = popupStripGeometry(widthPx, paddingPx, options.size, minCellPx, maxCellPx, dragState.heldRect)
                                        // Sliding on past the last cell reveals more symbols beyond
                                        // the key's own set, one per half-cell, while there is room —
                                        // unless the user set their own symbols, which are the whole
                                        // popup ("exact", see LayoutSettings.popupSymbols).
                                        val overflow = layoutSettings.popupSymbols.isEmpty()
                                        while (overflow && geometry.isPastFarEnd(change.position.x) && options.size < maxCells) {
                                            val next = EXTENDED_POPUP_SYMBOLS.map { if (it == "$") uiState.currency ?: it else it }.firstOrNull { it !in options } ?: break
                                            options = options + next
                                            geometry = popupStripGeometry(widthPx, paddingPx, options.size, minCellPx, maxCellPx, dragState.heldRect)
                                        }
                                        val index = geometry.indexAt(change.position.x)
                                        if (index != dragState.highlightedIndex) feedback.play(FeedbackEvent.VARIANT_PICK)
                                        if (options !== dragState.options || index != dragState.highlightedIndex) {
                                            accentDragState = dragState.copy(options = options, highlightedIndex = index)
                                        }
                                    }
                                } else if (backspaceHeldAt?.let { at ->
                                        BackspaceHold.slides(
                                            change.position.x - at.x, change.position.y - at.y, backspaceRepeating,
                                            slopPx = touchSlopPx, repeatingSlidePx = BACKSPACE_SLIDE_STEP.toPx(),
                                        )
                                    } == true && viewModel.beginBackspaceSelect()
                                ) {
                                    // The slide takes over from the repeated delete.
                                    longPressJob.cancel()
                                    tapPreview.hide()
                                    backspaceSlide = true
                                    backspaceSlideAnchorX = change.position.x
                                    if (viewModel.backspaceSelectSteps(1)) feedback.play(FeedbackEvent.CURSOR_STEP)
                                } else {
                                    val gestureEvent = machine.onTouch(
                                        TouchSample(change.position.x, change.position.y, now, TouchAction.MOVE),
                                    )
                                    if (gestureEvent is GestureEvent.Swipe) touchPlan.swipeCommitted(down.id.value)
                                    if (gestureEvent != null) {
                                        longPressJob.cancel()
                                        // A swipe, not a tap: the key under the finger isn't
                                        // being typed, so don't keep showing it.
                                        tapPreview.hide()
                                    }
                                    handleGestureEvent(
                                        gestureEvent, viewModel, keyLookupByCode, swipeRightSpace,
                                        onPreviewKey, onOpenSettings, feedback,
                                        onSwipeDeleteTriggered = onSwipeDeleteTriggeredStable,
                                    )
                                    // Swipe commits (and its single delete-word already fired,
                                    // above) the instant the gesture state machine crosses the
                                    // swipe-distance threshold — further MOVEs on this same touch
                                    // are ignored by the machine itself (SWIPE_COMMITTED). Keeping
                                    // the finger down past that point without lifting is "hold to
                                    // keep deleting," same convention as held-BACKSPACE.
                                    if (gestureEvent is GestureEvent.Swipe &&
                                        gestureEvent.direction == SwipeDirection.LEFT &&
                                        gestureEvent.downKeyCode != SpecialKeyCode.SPACE
                                    ) {
                                        swipeDeleteHoldJob = scope.launch(touchJobsParent) {
                                            delay(gestureSettings.longPressDelayMs.toLong())
                                            // Stops once there is nothing left to delete, so it
                                            // doesn't keep vibrating at an empty field.
                                            var repeats = 0
                                            while (isActive && viewModel.canDeleteBackward()) {
                                                feedback.play(FeedbackEvent.SWIPE_DELETE, repeat = ++repeats)
                                                onSwipeDeleteTriggeredStable()
                                                viewModel.onSwipeLeft()
                                                delay(150)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
    ) {
        val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
        val candidatesOnKeys = uiState.showsCandidatesOnKeys(accessibleMode)
        Column(
            Modifier
                .fillMaxWidth()
                // Grid mode is meant to be edge-to-edge — this 4dp gutter (harmless/invisible in
                // Normal mode, which has no border to reveal it) left a visible sliver of
                // unbordered background down both sides of the bordered grid otherwise.
                .let { m -> if (isGridMode) m else m.padding(PaddingValues(horizontal = 4.dp)) }
                // Fades out as symbol mode fades in (see symbolModeAlpha above) — alpha only, not
                // removed from composition, so keyBoundsState (needed by the drag-select math in
                // the pointer loop above, which reads the held key's own bounds throughout) keeps
                // updating underneath the overlay the whole time.
                // The spacebar trackpad hides the keys the same way.
                .alpha(1f - maxOf(symbolModeAlpha.value, trackpadAlpha.value)),
        ) {
            val rowCount = androidx.compose.runtime.rememberUpdatedState(effectiveRows.size)
            // With TalkBack the keys are plain buttons, so what the gesture handler does elsewhere
            // is given to them here: the Settings key (the view model can't open Settings, so it
            // did nothing) and the hold on the key left of the spacebar.
            val openSettings by androidx.compose.runtime.rememberUpdatedState(onOpenSettings)
            val onAccessibleTap = remember(onKeyTapStable) {
                { code: Int -> if (code == SpecialKeyCode.SETTINGS) openSettings() else onKeyTapStable(code) }
            }
            val leftKeyHold = if (accessibleMode) {
                remember(uiState.layout, uiState.layoutSettings, uiState.emojiSearch != null, uiState.clipboardSearch != null) {
                    viewModel.leftKeyHold()?.let { (held, target) ->
                        AccessibleHold(held, describeKey(KeyDefinition("", target))) {
                            actOnLeftKeyHold(target, viewModel, { openSettings() }, feedback)
                        }
                    }
                }
            } else {
                null
            }
            effectiveRows.forEachIndexed { rowIndex, row ->
                val onBoundsMeasuredStable = remember(rowIndex) {
                    { measured: List<Triple<Int, KeyDefinition, Rect>> ->
                        // Replaces this row's entries wholesale and drops rows no longer drawn, so
                        // a row that lost keys (split turned off) or a row that went away (compact)
                        // leaves no ghost key for a tap to land on. KeyBoundsCache.merge returns
                        // null when nothing changed: onGloballyPositioned fires on every frame of
                        // a floating drag, and writing anyway recomposed the key grid sixty times
                        // a second, the stutter in floating drags.
                        val next = dev.omakey.core.layout.KeyBoundsCache.merge(
                            keyBoundsState.value,
                            rowIndex,
                            measured.associate { (keyIndex, key, rect) -> keyIndex to (key to rect) },
                            rowCount.value,
                        )
                        if (next != null) keyBoundsState.value = next
                    }
                }
                KeyRowView(
                    rowKeys = row.keys,
                    rowHeightDp = rowHeightDp,
                    shiftOn = uiState.shiftOn,
                    theme = theme,
                    accessibleMode = accessibleMode,
                    showKeyBackgrounds = layoutSettings.showKeyBackgrounds,
                    isHomeRow = rowIndex == homeRowIndex,
                    stripeBleed = (if (isGridMode) 0.dp else 4.dp) +
                        if (layoutSettings.edgePadding && layoutSettings.placement == dev.omakey.core.layout.KeyboardPlacement.DOCKED) {
                            dev.omakey.core.layout.LayoutSettings.EDGE_PADDING_DP.dp
                        } else {
                            0.dp
                        },
                    homeRowTinted = layoutSettings.showMiddleRowStripe,
                    onKeyTap = if (accessibleMode) onAccessibleTap else onKeyTapStable,
                    accessibleHold = leftKeyHold,
                    ancestorCoordinates = ancestorCoordinatesStable,
                    onBoundsMeasured = onBoundsMeasuredStable,
                    fontFamily = fontFamily,
                    pressedKeyEntry = pressedKeyEntry,
                    rowIndex = rowIndex,
                    capsLockOn = uiState.capsLockOn,
                    enterAction = uiState.enterAction,
                    shimmerProgress = shimmerProgress.value,
                    liftPressedKey = layoutSettings.tapPreviewStyle == dev.omakey.core.layout.TapPreviewStyle.LIFT,
                    alwaysShowUppercaseLetters = layoutSettings.alwaysShowUppercaseLetters,
                    showSecondarySymbols = layoutSettings.secondarySymbolsShown,
                    candidatesShowing = rowIndex == 0 && candidatesOnKeys,
                )
            }
        }

        if (layoutSettings.tapPreviewStyle.showsBubble && trackpadAlpha.value == 0f) {
            TapPreviewBubble(
                tapPreview, theme, fontFamily, ancestorCoordinatesStable,
                slim = layoutSettings.tapPreviewStyle == dev.omakey.core.layout.TapPreviewStyle.SLIM,
            )
        }

        if (symbolModeAlpha.value > 0f) {
            lastAccentDragState?.takeIf { it.peekPage != null }?.let { state ->
                SymbolPeekOverlay(
                    state = state,
                    alpha = symbolModeAlpha.value,
                    theme = theme,
                    fontFamily = fontFamily,
                    gridHeightDp = gridHeightDp,
                    layoutSettings = layoutSettings,
                    enterAction = uiState.enterAction,
                    ancestorCoordinates = ancestorCoordinatesStable,
                    peekBounds = peekBounds,
                )
            }
            lastAccentDragState?.takeIf { it.peekPage == null }?.let { state ->
                SymbolModeOverlay(
                    state = state,
                    uppercase = uiState.shiftOn,
                    alpha = symbolModeAlpha.value,
                    theme = theme,
                    fontFamily = fontFamily,
                    gridHeightDp = gridHeightDp,
                )
            }
        }

        if (trackpadAlpha.value > 0f) {
            TrackpadOverlay(
                finger = trackpadFinger,
                onPill = trackpadOnPill,
                selecting = trackpadSelecting,
                selectedAll = trackpadSelectedAll,
                alpha = trackpadAlpha.value,
                theme = theme,
                fontFamily = fontFamily,
                gridHeightDp = gridHeightDp,
            )
        }
    }
}

private val TRACKPAD_PILL_WIDTH = 132.dp
private val TRACKPAD_PILL_EDGE = 12.dp
// Vertical slide per line: about a key row's worth of a thumb's travel, well over the 10 dp a
// character takes, so sideways slides don't wander between lines.
private val TRACKPAD_LINE_STEP = 32.dp
private val TRACKPAD_PILL_HEIGHT = 48.dp
private val TRACKPAD_PILL_TOP = 16.dp
private val TRACKPAD_PILL_SLOP = 12.dp
private val TRACKPAD_FINGER_CIRCLE = 48.dp

/** The spacebar trackpad: the keys are gone, leaving the keyboard background, the "SELECT ALL"
 * pill (at the bounds [SpacebarTrackpad.pill] gives the gesture loop) and a circle under the
 * finger. Purely a drawing; KeyGrid's gesture loop decides what the finger does. */
@Composable
private fun TrackpadOverlay(
    /** Read only inside the circle's offset lambda, so a moving finger re-lays-out the circle
     * instead of recomposing anything. */
    finger: androidx.compose.runtime.State<Offset>,
    onPill: Boolean,
    selecting: Boolean,
    selectedAll: Boolean,
    alpha: Float,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    gridHeightDp: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(gridHeightDp.dp)
            .alpha(alpha)
            .background(theme.solidBackground.toComposeColor()),
    ) {
        // The Select all pill, centred at the top (SpacebarTrackpad.selectAllPill measures the same).
        @Composable
        fun Pill(alignment: Alignment, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, lit: Boolean) {
            val pillShape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
            val pillContent = (if (lit) theme.onAccent else theme.labelOn(theme.keyBackground)).toComposeColor()
            Row(
                modifier = Modifier
                    .align(alignment)
                    .padding(top = TRACKPAD_PILL_TOP, start = TRACKPAD_PILL_EDGE, end = TRACKPAD_PILL_EDGE)
                    .widthIn(max = TRACKPAD_PILL_WIDTH)
                    .fillMaxWidth() // Up to the max width, as SpacebarTrackpad.selectAllPill measures it.
                    .height(TRACKPAD_PILL_HEIGHT)
                    .background((if (lit) theme.accent else theme.keyBackground).toComposeColor(), pillShape)
                    // An outline, so the pill stands out even on a theme whose keys are the
                    // background's colour (flat themes, key backgrounds off).
                    .border(1.dp, theme.fadedLabelOn(theme.keyboardBackground, 0.30f).toComposeColor(), pillShape),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                Icon(icon, contentDescription = null, tint = pillContent, modifier = Modifier.size(18.dp))
                Text(
                    text = label,
                    color = pillContent,
                    fontFamily = fontFamily ?: dev.omakey.app.design.Figtree,
                    fontSize = 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Pill(Alignment.TopCenter, dev.omakey.core.icons.OmakeyIcons.SelectAll, "Select all", lit = onPill)
        // What the trackpad does, in words, in the middle of the grid: at the bottom it sat under
        // the thumb, and a faint 12sp line was easy to miss (developer, 2026-12-10).
        Text(
            text = SpacebarTrackpad.hint(selecting, selectedAll),
            color = theme.fadedLabelOn(theme.solidBackground, if (selecting || selectedAll) 0.9f else 0.7f).toComposeColor(),
            fontFamily = fontFamily ?: dev.omakey.app.design.Figtree,
            fontSize = 14.sp,
            fontWeight = if (selecting || selectedAll) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
        )
        val circleColor = theme.accent.toComposeColor().copy(alpha = if (selecting) 0.6f else 0.35f)
        Box(
            modifier = Modifier
                .offset {
                    val half = TRACKPAD_FINGER_CIRCLE.roundToPx() / 2
                    val spot = finger.value
                    androidx.compose.ui.unit.IntOffset(spot.x.toInt() - half, spot.y.toInt() - half)
                }
                .size(TRACKPAD_FINGER_CIRCLE)
                .background(circleColor, androidx.compose.foundation.shape.CircleShape),
        )
    }
}

/**
 * A held letter's peek at the ?123 page ([AccentDragState.peekPage]): the real symbols page,
 * drawn with the same key views over the whole grid, fading in over the letters. The symbol under
 * the finger lights up as pressed and is what lifting types; KeyGrid's gesture loop does the
 * picking, against the [peekBounds] this measures in the grid's own coordinates.
 */
@Composable
private fun SymbolPeekOverlay(
    state: AccentDragState,
    alpha: Float,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    gridHeightDp: Int,
    layoutSettings: dev.omakey.core.layout.LayoutSettings,
    enterAction: Int,
    ancestorCoordinates: () -> androidx.compose.ui.layout.LayoutCoordinates?,
    peekBounds: androidx.compose.runtime.MutableState<Map<Int, Pair<KeyDefinition, Rect>>>,
) {
    val page = state.peekPage ?: return
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    val rowHeightDp = gridHeightDp / page.rows.size.coerceAtLeast(1)
    // Before the finger moves, the key typing the held letter's own symbol is the pressed one.
    val currentState = androidx.compose.runtime.rememberUpdatedState(state)
    val highlighted: () -> Int? = remember {
        {
            val s = currentState.value
            s.peekEntry ?: peekBounds.value.entries.firstOrNull { (_, value) ->
                value.first.keyType == dev.omakey.core.layout.KeyType.CHARACTER && value.first.committedText == s.peekText
            }?.key
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .height(gridHeightDp.dp)
            .alpha(alpha)
            .background(theme.solidBackground.toComposeColor())
            // The same side gutter as the letters, so each symbol sits where the keys do.
            .let { m -> if (isGridMode) m else m.padding(PaddingValues(horizontal = 4.dp)) },
    ) {
        page.rows.forEachIndexed { rowIndex, row ->
            KeyRowView(
                rowKeys = row.keys,
                rowHeightDp = rowHeightDp,
                shiftOn = false,
                theme = theme,
                accessibleMode = false,
                showKeyBackgrounds = layoutSettings.showKeyBackgrounds,
                isHomeRow = rowIndex == page.homeRow,
                homeRowTinted = layoutSettings.showMiddleRowStripe,
                onKeyTap = {},
                ancestorCoordinates = ancestorCoordinates,
                onBoundsMeasured = { measured ->
                    val rowEntries = measured.associate { (keyIndex, key, rect) -> (rowIndex * 1000 + keyIndex) to (key to rect) }
                    val next = peekBounds.value.filterKeys { it / 1000 != rowIndex } + rowEntries
                    if (next != peekBounds.value) peekBounds.value = next
                },
                fontFamily = fontFamily,
                pressedKeyEntry = highlighted,
                rowIndex = rowIndex,
                enterAction = enterAction,
                stripeBleed = if (isGridMode) 0.dp else 4.dp,
            )
        }
    }
}

/** The long-press strip's cells for [count] options: option 0 (the held letter) over the held
 * key, the rest toward the keyboard's middle; centred when the key's bounds aren't known. One
 * function for the overlay that draws and the gesture loop that picks, so they can't disagree. */
internal fun popupStripGeometry(
    widthPx: Float,
    paddingPx: Float,
    count: Int,
    minCellPx: Float,
    maxCellPx: Float,
    heldRect: androidx.compose.ui.geometry.Rect?,
): dev.omakey.core.layout.PopupStripGeometry =
    if (heldRect != null) {
        dev.omakey.core.layout.PopupStripGeometry.anchored(widthPx, paddingPx, count, minCellPx, maxCellPx, heldRect.center.x)
    } else {
        dev.omakey.core.layout.PopupStripGeometry.of(widthPx, paddingPx, count, minCellPx, maxCellPx)
    }

/** Full-width symbol-mode overlay for [AccentDragState] — supersedes the old small floating
 * popup/tooltip (real user feedback: "instead of a popup or tooltip, fade into symbol mode").
 * Rendered over the *entire* key grid (not anchored above the held key) and cross-fades against
 * the ABC keys underneath via [alpha], driven by KeyGrid's `symbolModeAlpha` — 0 at rest (this
 * composable isn't even called), fades to 1 across the whole gesture's long-press-triggers-it
 * moment, and back to 0 as the finger lifts, at which point KeyGrid stops calling this entirely.
 * Purely a rendering of [state]; all the actual drag-to-select tracking (which option is under the
 * finger) still lives in KeyGrid's own gesture loop, unchanged — only the visual presentation
 * moved from "small popup pointing at the key" to "the whole keyboard turns into symbol mode." */
@Composable
private fun SymbolModeOverlay(
    state: AccentDragState,
    /** Shift is on, so the options type in uppercase — draw them that way. Per character, as
     * the commit does: the popup must show what a release types ("Ё", not "ё"). */
    uppercase: Boolean,
    alpha: Float,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    gridHeightDp: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(gridHeightDp.dp)
            .alpha(alpha)
            .background(theme.solidBackground.toComposeColor()),
        contentAlignment = if (state.heldRect == null) Alignment.Center else Alignment.TopStart,
    ) {
        // On the held key's row, centred on it, where the finger already is; the middle of the
        // keyboard when the key's bounds aren't known. Kept inside the keyboard at the edges.
        val density = androidx.compose.ui.platform.LocalDensity.current
        val stripTopPx = state.heldRect?.let { rect ->
            with(density) {
                (rect.center.y - POPUP_STRIP_HEIGHT.toPx() / 2f).coerceIn(0f, (gridHeightDp.dp - POPUP_STRIP_HEIGHT).toPx().coerceAtLeast(0f))
            }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxWidth().let { m -> if (stripTopPx == null) m else m.offset { androidx.compose.ui.unit.IntOffset(0, stripTopPx.toInt()) } },
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            // state.options[0] is the held key's own letter, and has a cell too, over the key: a
            // letter held by mistake can slide back to it (issue #33). It used to have none, so any
            // movement after the popup opened made the plain letter unreachable.
            val displayOptions = state.options
            // The same geometry the gesture loop selects with, so each cell is drawn exactly where
            // a finger picks it. Cells shrink as the overflow tier adds options, within limits.
            val geometry = with(density) {
                popupStripGeometry(widthPx, POPUP_PADDING.toPx(), displayOptions.size, POPUP_MIN_CELL.toPx(), POPUP_MAX_CELL.toPx(), state.heldRect)
            }
            val cellWidthDp = with(density) { geometry.cellPx.toDp() }
            Box {
                val isGridModeOverlay = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
                displayOptions.forEachIndexed { index, option ->
                    val isHighlighted = index == state.highlightedIndex
                    // Cells beyond the key's own curated popupChars (the EXTENDED_POPUP_SYMBOLS
                    // overflow tier, reached only by dragging past the curated set) fade in the
                    // first time they're composed instead of appearing instantly — a subtle "this
                    // is a different tier now" cue for the mode shift, rather than a jump cut.
                    // Cells within the curated set (index < baseOptionCount, present from the
                    // moment symbol mode opens) skip the animation entirely.
                    val optionAlpha = if (index >= state.baseOptionCount) {
                        val animatable = remember(option, index) { androidx.compose.animation.core.Animatable(0f) }
                        androidx.compose.runtime.LaunchedEffect(animatable) {
                            animatable.animateTo(1f, animationSpec = androidx.compose.animation.core.tween(200))
                        }
                        animatable.value
                    } else {
                        1f
                    }
                    val cellShape = if (isGridModeOverlay) {
                        androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
                    } else {
                        androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                    }
                    Box(
                        modifier = Modifier
                            .offset { androidx.compose.ui.unit.IntOffset(geometry.cellStartPx(index).toInt(), 0) }
                            .width(cellWidthDp)
                            .height(POPUP_STRIP_HEIGHT)
                            .let { m -> if (isGridModeOverlay) m else m.padding(3.dp) }
                            .alpha(optionAlpha)
                            .let {
                                // The option the finger is on is "selected", so it takes the accent;
                                // the rest sit on the theme's own key colour.
                                if (isHighlighted) {
                                    it.background(theme.accent.toComposeColor(), cellShape)
                                } else {
                                    it.background(theme.keyBackground.toComposeColor(), cellShape)
                                }
                            }
                            .let { m ->
                                if (isGridModeOverlay) {
                                    m.border(theme.gridBorderWidth.toDp(), theme.gridBorderColor.toComposeColor(), cellShape)
                                } else {
                                    m
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (uppercase) LocalCasing.current.upper(option) else option,
                            color = (if (isHighlighted) theme.onAccent else theme.labelOn(theme.keyBackground)).toComposeColor(),
                            fontFamily = fontFamily,
                            fontSize = 20.sp,
                        )
                    }
                }
            }
        }
    }
}

/** Every key gets an icon now (shift/backspace always; Enter always, reflecting whatever the
 * focused field's [android.view.inputmethod.EditorInfo] action actually is — "Go" in a URL bar,
 * "Send" in a chat compose box, a plain return glyph otherwise) — a full, consistent Phosphor
 * "fill" icon family (see `PhosphorIcons.kt`) rather than the old mix of raw unicode glyphs
 * (`⇧`/`⌫`/`⏎`) plus ad-hoc emoji/text substitutions per Enter action ("🔍", "➤", "Go", "Next",
 * "Prev"). Every other key (letters, symbols, `?123`, emoji) keeps its plain text/emoji label —
 * only these two/three logical keys get icon treatment. */
private fun keyIcon(key: KeyDefinition, capsLockOn: Boolean, enterAction: Int): ImageVector? = when (key.code) {
    SpecialKeyCode.SHIFT -> if (capsLockOn) PhosphorShiftLocked else PhosphorShift
    SpecialKeyCode.BACKSPACE -> PhosphorBackspace
    SpecialKeyCode.ENTER -> enterIcon(enterAction)
    SpecialKeyCode.SETTINGS -> PhosphorGear
    SpecialKeyCode.VOICE -> dev.omakey.core.icons.OmakeyIcons.Mic
    SpecialKeyCode.LANGUAGE -> PhosphorGlobe
    // An icon, not the 😊 glyph the layouts carry as a label: a colour emoji ignores the theme's
    // text colour, so it was the one control key that didn't match the others.
    SpecialKeyCode.EXTENSIONS -> PhosphorSmiley
    // The number pad's small space key: an icon, not the "␣" glyph its layout carries.
    SpecialKeyCode.SPACE -> if (key.label == dev.omakey.core.layout.NumberPads.SPACE_LABEL) dev.omakey.core.icons.OmakeyIcons.SpaceBar else null
    else -> null
}

private fun enterIcon(enterAction: Int): ImageVector = when (enterAction) {
    android.view.inputmethod.EditorInfo.IME_ACTION_GO,
    android.view.inputmethod.EditorInfo.IME_ACTION_NEXT,
    -> PhosphorArrowRight
    android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH -> PhosphorSearch
    android.view.inputmethod.EditorInfo.IME_ACTION_SEND -> PhosphorSend
    android.view.inputmethod.EditorInfo.IME_ACTION_DONE -> PhosphorCheck
    android.view.inputmethod.EditorInfo.IME_ACTION_PREVIOUS -> PhosphorArrowLeft
    else -> PhosphorEnter // NONE/UNSPECIFIED — plain newline.
}

private fun enterDescription(enterAction: Int): String = when (enterAction) {
    android.view.inputmethod.EditorInfo.IME_ACTION_GO -> "Go"
    android.view.inputmethod.EditorInfo.IME_ACTION_NEXT -> "Next"
    android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH -> "Search"
    android.view.inputmethod.EditorInfo.IME_ACTION_SEND -> "Send"
    android.view.inputmethod.EditorInfo.IME_ACTION_DONE -> "Done"
    android.view.inputmethod.EditorInfo.IME_ACTION_PREVIOUS -> "Previous"
    else -> "Enter"
}

private fun describeKey(key: KeyDefinition, enterAction: Int = android.view.inputmethod.EditorInfo.IME_ACTION_NONE): String = when (key.code) {
    SpecialKeyCode.SHIFT -> "Shift"
    SpecialKeyCode.BACKSPACE -> "Backspace"
    SpecialKeyCode.ENTER -> enterDescription(enterAction)
    SpecialKeyCode.SYMBOLS -> "Symbols"
    SpecialKeyCode.LETTERS -> "Letters"
    SpecialKeyCode.EXTENSIONS -> "Emoji and extensions"
    SpecialKeyCode.SETTINGS -> "Settings"
    SpecialKeyCode.VOICE -> "Voice typing"
    SpecialKeyCode.LANGUAGE -> "Switch language"
    // The spacebar carries the language name while several are enabled; say both.
    // The number pad's small space key is drawn as "␣", which is no name to read out.
    SpecialKeyCode.SPACE -> if (key.label.isBlank() || key.label == dev.omakey.core.layout.NumberPads.SPACE_LABEL) "Space" else "Space, ${key.label}"
    else -> key.label
}

/** The key left of the spacebar was held: does [target], what the symbols page has in its place. */
private fun actOnLeftKeyHold(target: Int, viewModel: KeyboardViewModel, onOpenSettings: () -> Unit, feedback: KeyboardFeedback) {
    feedback.play(if (target == SpecialKeyCode.EXTENSIONS) FeedbackEvent.PANEL_OPEN else FeedbackEvent.ACTION)
    if (target == SpecialKeyCode.SETTINGS) onOpenSettings() else viewModel.onKeyTap(target)
}

/** Types [code], telling autocorrect where in [key] the finger came down when that is the key typed. */
private fun tapKey(viewModel: KeyboardViewModel, code: Int, x: Float, y: Float, key: Pair<KeyDefinition, Rect>?) {
    val rect = key?.takeIf { it.first.code == code }?.second
    if (rect == null || rect.width <= 0f || rect.height <= 0f) return viewModel.onKeyTap(code)
    viewModel.onKeyTap(code, dx = (x - rect.center.x) / rect.width, dy = (y - rect.center.y) / rect.height)
}

private fun handleGestureEvent(
    event: GestureEvent?,
    viewModel: KeyboardViewModel,
    keyLookupByCode: (Int) -> KeyDefinition?,
    swipeRightForSpace: Boolean,
    onPreviewKey: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    feedback: KeyboardFeedback,
    onSwipeDeleteTriggered: () -> Unit = {},
    /** The key drawn at a point, to tell where in it a tap landed. */
    keyAt: (Float, Float) -> Pair<KeyDefinition, Rect>? = { _, _ -> null },
) {
    when (event) {
        is GestureEvent.KeyTap -> {
            // Its sound and buzz already played on the key's down (KeyGrid's keyDownFeedback).
            if (event.keyCode != 0) {
                if (event.keyCode == SpecialKeyCode.SETTINGS) {
                    // Opens Settings directly — intercepted here rather than routed through KeyboardViewModel.
                    // onKeyTap(), which has no concept of "open the host Activity" (that
                    // callback lives at the UI layer, passed down from OmakeyInputMethodService).
                    onOpenSettings()
                } else {
                    onPreviewKey(event.keyCode)
                    tapKey(viewModel, event.keyCode, event.x, event.y, keyAt(event.x, event.y))
                }
            }
        }
        is GestureEvent.Swipe -> {
            // A quick swipe that starts on the spacebar switches language when that setting is on
            // (see SpacebarLanguageSwipe). Checked first: it takes the spacebar's left/right swipes
            // ahead of swipe-right-for-space and the spacebar's reserved swipe-left below.
            if (viewModel.onSpacebarLanguageSwipe(event.direction, event.downKeyCode)) {
                feedback.play(FeedbackEvent.SWIPE)
                return
            }
            // A thumb sliding along the spacebar as it taps: a space, not a gesture. Also keeps
            // swipe-left off word-delete from the spacebar, so it can't race the hold-to-move-
            // cursor gesture there (see SpacebarSwipe).
            if (dev.omakey.core.gesture.SpacebarSwipe.typesSpace(event.direction, event.downKeyCode)) {
                onPreviewKey(SpecialKeyCode.SPACE)
                viewModel.onKeyTap(SpecialKeyCode.SPACE)
                return
            }
            // Off by default (see GestureSettings.swipeRightForSpace) — a disabled swipe-right is
            // a full no-op, not just a suppressed action, so it doesn't fire haptic/popup-dismiss
            // feedback for a gesture that visibly did nothing.
            if (event.direction == SwipeDirection.RIGHT && !swipeRightForSpace) return
            if (event.direction == SwipeDirection.LEFT) {
                // No swoosh or buzz for a delete with nothing to delete.
                if (viewModel.canDeleteBackward()) {
                    feedback.play(FeedbackEvent.SWIPE_DELETE)
                    onSwipeDeleteTriggered()
                }
            } else {
                feedback.play(FeedbackEvent.SWIPE)
            }
            when (event.direction) {
                SwipeDirection.LEFT -> viewModel.onSwipeLeft()
                SwipeDirection.RIGHT -> viewModel.onSwipeRight()
                SwipeDirection.UP -> viewModel.onSwipeUp()
                SwipeDirection.DOWN -> viewModel.onSwipeDown()
            }
        }
        is GestureEvent.KeyLongPress -> {
            val key = keyLookupByCode(event.keyCode)
            val leftKeyTarget = viewModel.leftKeyHoldTarget(event.keyCode)
            when {
                // The key left of the spacebar: what the symbols page has in its place. Before the
                // globe's own hold, which that replaces.
                leftKeyTarget != null -> actOnLeftKeyHold(leftKeyTarget, viewModel, onOpenSettings, feedback)
                key?.code == SpecialKeyCode.LANGUAGE -> {
                    feedback.play(FeedbackEvent.PANEL_OPEN)
                    viewModel.openLanguagePicker()
                }
                // Held Enter opens emoji (or is a plain Enter where emoji don't belong).
                key?.code == SpecialKeyCode.ENTER -> {
                    if (viewModel.onEnterLongPress()) feedback.play(FeedbackEvent.PANEL_OPEN) else onPreviewKey(event.keyCode)
                }
                // A key with popupChars is intercepted earlier, in KeyGrid's own long-press-timer
                // handling, which enters accent-drag mode directly instead of ever emitting this
                // KeyLongPress event for it — so by the time one reaches here, it's guaranteed to
                // be a key with nothing to pop up (or popups disabled in Settings).
                event.keyCode != 0 -> {
                    // No accent variants (or popups disabled in Settings): a held key still types
                    // its base character rather than silently doing nothing once the tap-resolution
                    // window has passed. Its sound already played on the key's down.
                    onPreviewKey(event.keyCode)
                    viewModel.onKeyTap(event.keyCode)
                }
            }
        }
        GestureEvent.GestureCancelled, null -> Unit
    }
}

// internal (not private) so the Settings height editor can render real keys instead of a mock
// preview — visual accuracy matters there, and this composable has no dependency on the IME's
// InputConnection/prediction/extension graph, only on layout+theme data, so it's safe to reuse
// outside the keyboard service.
@Composable
internal fun KeyRowView(
    rowKeys: List<KeyDefinition>,
    rowHeightDp: Int,
    shiftOn: Boolean,
    theme: OmakeyTheme,
    accessibleMode: Boolean,
    showKeyBackgrounds: Boolean,
    // Structural: is this *the* home row of this layout. Deliberately separate from
    // [homeRowTinted], which is the user's "Home row highlight" setting. Conflating the two meant
    // turning the highlight off also silenced the swipe-left delete shimmer below, which is a
    // different feature that merely happens to be drawn on the same row — real bug, fixed.
    isHomeRow: Boolean,
    homeRowTinted: Boolean = true,
    onKeyTap: (Int) -> Unit,
    /** The one key with a hold in accessible mode, where the gesture handler is off. */
    accessibleHold: AccessibleHold? = null,
    ancestorCoordinates: () -> androidx.compose.ui.layout.LayoutCoordinates?,
    onBoundsMeasured: (List<Triple<Int, KeyDefinition, Rect>>) -> Unit,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    /** Which key is held, read lazily so a press recomposes only the keys it changes. */
    pressedKeyCode: () -> Int? = { null },
    /** When given, the held key is matched by its key-bounds entry (`rowIndex * 1000 + index`)
     * instead of [pressedKeyCode], so of a split keyboard's two G keys only the one under the
     * finger lights up. */
    pressedKeyEntry: (() -> Int?)? = null,
    rowIndex: Int = 0,
    capsLockOn: Boolean = false,
    enterAction: Int = android.view.inputmethod.EditorInfo.IME_ACTION_NONE,
    // Right-to-left gradient shimmer along the home row's top/bottom borders — a quick, purely
    // decorative "something got swept away" cue timed with swipe-left's delete-word gesture (see
    // the SWIPE_DELETE sound). 1f = just-triggered (band at the right
    // edge), animates down to 0f (band swept off the left edge); 0 also means "not currently
    // shimmering." Owned and animated by [KeyGrid] (see its own `shimmerProgress`), just drawn
    // here — it used to be owned locally in this composable via its own `remember`d `Animatable`
    // + `LaunchedEffect(deleteShimmerTrigger)`, gated behind `if (isHomeRow)`. That was a real bug
    // (fixed): switching to the Symbols layout makes `isHomeRow` false for every row (no row is
    // "home" there), which unmounted that conditional `LaunchedEffect` entirely; switching back to
    // ABC remounted it fresh, and a `LaunchedEffect` keyed on an already-nonzero trigger value
    // fires immediately just from *entering* composition — so the shimmer visibly replayed on
    // every trip back to ABC, even with no delete in between. Hoisting the animation up to
    // KeyGrid (which never unmounts across a layout switch) keeps its `LaunchedEffect` alive the
    // whole time, so it only ever restarts on a real new trigger.
    // True (default, matches omakey's original look) keeps letter keycaps uppercase no matter
    // what; false switches to the conventional mobile-keyboard behavior — keycaps track actual
    // case (shiftOn/capsLockOn), same as what's about to be typed. See LayoutSettings's doc.
    alwaysShowUppercaseLetters: Boolean = true,
    shimmerProgress: Float = 0f,
    // False only for NumbersTabContent — a single row sitting directly above KeyGrid inside
    // TopStrip, whose own top self-border already owns that shared seam (see gridCellBorder's
    // own doc on includeBottom). Every other caller is a row inside a real multi-row grid, where
    // each row still needs to own the seam to the row below it.
    gridCellBottomBorder: Boolean = true,
    // "Show secondary symbols": each character key's [KeyDefinition.secondarySymbol], drawn small
    // above its label. See LayoutSettings.showSecondarySymbols.
    showSecondarySymbols: Boolean = false,
    /** The "Key lift" tap preview: a pressed letter key rises and grows instead of a bubble. */
    liftPressedKey: Boolean = false,
    /** How far the keyboard's real edges are beyond this row's (side margins, "Add padding"):
     * the home-row stripe runs out to them, so padding moves the keys, not the stripe's ends. */
    stripeBleed: androidx.compose.ui.unit.Dp = 0.dp,
    /** Candidates are showing over this row now: secondary symbols hide, as they share the space. */
    candidatesShowing: Boolean = false,
) {
    // Where the keys are across the row: one span, or two on a split keyboard. The stripe and the
    // shimmer below are drawn per span, so they stop at the split's gap instead of bridging it.
    val keySpans = remember(rowKeys) { LayoutKeyRow(rowKeys).keySpans() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(rowHeightDp.dp)
            .let { m ->
                if (isHomeRow && homeRowTinted) {
                    val stripe = theme.middleRowStripeColor.toComposeColor()
                    m.drawBehind {
                        val bleed = stripeBleed.toPx()
                        keySpans.forEach { (from, to) ->
                            // An outer end runs on to the keyboard's edge; an inner end (a split's
                            // gap) stays where the keys stop.
                            val left = size.width * from - if (from <= 0f) bleed else 0f
                            val right = size.width * to + if (to >= 1f) bleed else 0f
                            drawRect(stripe, topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(right - left, size.height))
                        }
                    }
                } else {
                    m
                }
            }
            .let { m ->
                if (isHomeRow && shimmerProgress > 0f) {
                    m.then(
                        Modifier.drawWithContent {
                            drawContent()
                            val barHeightPx = 2.dp.toPx()
                            val bandWidth = 0.28f
                            // Gradient's fraction axis runs start(right)->end(left) below, so
                            // fraction = 1 - progress puts the bright band at the right edge when
                            // progress is 1 (just triggered) and sweeps it to the left edge as
                            // progress falls to 0.
                            val bandFraction = 1f - shimmerProgress
                            // spacebarAccentColor is deliberately neutral (same as keyBackground)
                            // on most dark themes/presets unless the user opts into a system
                            // accent color (see OmakeyTheme's own doc on the field) — great for the
                            // spacebar itself, but it made this decorative shimmer nearly invisible
                            // against an equally dark row background (real bug report). Lightened
                            // toward white on dark themes only, so the shimmer stays visible without
                            // touching the spacebar's own neutral-by-default look.
                            // The theme's accent, like every other "something happened" cue. It used
                            // to be the spacebar colour lightened toward white on dark themes — the
                            // spacebar is neutral on most themes, so the sweep was a washed-out grey
                            // that ignored the theme entirely.
                            val shimmerColor = theme.accent.toComposeColor()
                            val brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                colorStops = arrayOf(
                                    (bandFraction - bandWidth).coerceIn(0f, 1f) to Color.Transparent,
                                    bandFraction.coerceIn(0f, 1f) to shimmerColor,
                                    (bandFraction + bandWidth).coerceIn(0f, 1f) to Color.Transparent,
                                ),
                                start = Offset(size.width, 0f),
                                end = Offset(0f, 0f),
                            )
                            keySpans.forEach { (from, to) ->
                                val left = size.width * from
                                val width = size.width * (to - from)
                                drawRect(
                                    brush = brush,
                                    topLeft = Offset(left, 0f),
                                    size = androidx.compose.ui.geometry.Size(width, barHeightPx),
                                )
                                drawRect(
                                    brush = brush,
                                    topLeft = Offset(left, size.height - barHeightPx),
                                    size = androidx.compose.ui.geometry.Size(width, barHeightPx),
                                )
                            }
                        },
                    )
                } else {
                    m
                }
            }
            .onGloballyPositioned { coordinates ->
                val ancestor = ancestorCoordinates() ?: return@onGloballyPositioned
                val originInAncestor = ancestor.localPositionOf(coordinates, Offset.Zero)
                val widths = LayoutKeyRow(rowKeys).computeKeyWidthsPx(coordinates.size.width.toFloat())
                var x = originInAncestor.x
                val top = originInAncestor.y
                val bottom = top + coordinates.size.height.toFloat()
                // Collected into one list and reported in a single onBoundsMeasured call rather
                // than once per key — the caller folds this into keyBoundsState with one map
                // copy per row instead of one per key (was O(keysInRow) separate MutableState
                // writes + map copies per row layout pass, each copy O(current map size); real
                // cost on rotation/keyboard-resize/first show, not per-keystroke, but still
                // avoidable work on slower devices).
                val measured = ArrayList<Triple<Int, KeyDefinition, Rect>>(rowKeys.size)
                rowKeys.forEachIndexed { index, key ->
                    val w = widths[index]
                    // A spacer (the split keyboard's gap, an indent) is no key: left out, so a tap
                    // there finds nothing, rather than a key with code 0.
                    if (key.keyType != dev.omakey.core.layout.KeyType.SPACER) {
                        measured += Triple(index, key, Rect(x, top, x + w, bottom))
                    }
                    x += w
                }
                onBoundsMeasured(measured)
            },
    ) {
        // Borderless/flat is the default (matches Fleksy's style); showKeyBackgrounds opts back
        // into a boxed-key look for users who prefer it. The spacebar always gets its accent
        // color regardless of this setting, so it stays visually distinguishable either way.
        Row(Modifier.fillMaxWidth().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            rowKeys.forEachIndexed { index, key ->
                if (key.keyType == dev.omakey.core.layout.KeyType.SPACER) {
                    // Blank space only: no fill, no label, nothing for TalkBack to announce.
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(key.widthWeight).fillMaxHeight())
                    return@forEachIndexed
                }
                // Per key, and only flips when *this* key's pressed-ness does: a keystroke used to
                // pass the pressed key down as a plain value, so every press and release
                // recomposed every key on the keyboard. Now only the key going down and the key
                // coming up redraw — the rest skip.
                val entry = rowIndex * 1000 + index
                val isPressedState = remember(key.code, entry, pressedKeyCode, pressedKeyEntry) {
                    androidx.compose.runtime.derivedStateOf {
                        if (pressedKeyEntry != null) pressedKeyEntry() == entry else pressedKeyCode() == key.code
                    }
                }
                KeyCell(
                    key = key,
                    isPressedState = isPressedState,
                    shiftOn = shiftOn,
                    capsLockOn = capsLockOn,
                    theme = theme,
                    accessibleMode = accessibleMode,
                    showKeyBackgrounds = showKeyBackgrounds,
                    isHomeRow = isHomeRow,
                    homeRowTinted = homeRowTinted,
                    onKeyTap = onKeyTap,
                    accessibleHold = accessibleHold?.takeIf { it.code == key.code },
                    fontFamily = fontFamily,
                    enterAction = enterAction,
                    alwaysShowUppercaseLetters = alwaysShowUppercaseLetters,
                    gridCellBottomBorder = gridCellBottomBorder,
                    rowHeightDp = rowHeightDp,
                    showSecondarySymbols = showSecondarySymbols && !candidatesShowing,
                    liftWhenPressed = liftPressedKey && key.keyType == dev.omakey.core.layout.KeyType.CHARACTER,
                    modifier = Modifier.weight(key.widthWeight),
                )
            }
        }
    }
}

/** What holding the key [code] does with TalkBack on, and how that is announced. */
internal class AccessibleHold(val code: Int, val label: String, val action: () -> Unit)

/** One key of [KeyRowView]. Its own composable so that a press or release recomposes just this
 * key: [isPressedState] is read only here. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun KeyCell(
    key: KeyDefinition,
    isPressedState: androidx.compose.runtime.State<Boolean>,
    shiftOn: Boolean,
    capsLockOn: Boolean,
    theme: OmakeyTheme,
    accessibleMode: Boolean,
    showKeyBackgrounds: Boolean,
    isHomeRow: Boolean,
    homeRowTinted: Boolean,
    onKeyTap: (Int) -> Unit,
    accessibleHold: AccessibleHold? = null,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    enterAction: Int,
    alwaysShowUppercaseLetters: Boolean,
    gridCellBottomBorder: Boolean,
    /** The row's height: the gap between keys grows with it (see KeyInsets). */
    rowHeightDp: Int = 0,
    showSecondarySymbols: Boolean,
    liftWhenPressed: Boolean,
    modifier: Modifier,
) {
    val casing = LocalCasing.current
    val label = key.label.let {
        if (it.length != 1) return@let it
        if (alwaysShowUppercaseLetters || shiftOn || capsLockOn) casing.upper(it) else casing.lower(it)
    }
    // Scaled by the user's key text size (Settings → Keys); the space bar's label stays small.
    val textScale = LocalKeyTextScale.current
    val fontSize = when {
        key.label.length == 1 -> (24 * textScale).sp
        key.code == SpecialKeyCode.SPACE -> 12.sp
        else -> (15 * textScale).sp
    }
    val isSpace = key.code == SpecialKeyCode.SPACE
    val isCapsLockKey = key.code == SpecialKeyCode.SHIFT && capsLockOn
    val isPressed = isPressedState.value
    val isGridMode = dev.omakey.core.theme.LocalKeyboardLayoutMode.current == dev.omakey.core.theme.LayoutMode.GRID
    // Kept as a ColorSpec rather than resolved straight to a Compose Color, because
    // the label colour below has to be chosen against whatever this works out to —
    // see theme.labelOn. Null means the key paints no fill of its own.
    val keyBackgroundSpec = when {
        // Grid mode's whole point is a solid fill on press, so it takes priority over
        // every other background rule here (including the spacebar's own accent color
        // and the "borderless" showKeyBackgrounds toggle, which is a Normal-mode-only
        // preference — a borderless grid isn't a grid).
        // Every key fills with the theme's key tap colour while held, in both layout
        // modes and whether or not key backgrounds are shown — it used to happen in Grid
        // mode only, so the same theme looked different to tap depending on a layout
        // toggle, and "key tap colour" meant nothing in Normal mode.
        isPressed -> theme.keyBackgroundPressed
        isSpace -> theme.spacebarAccentColor
        // Caps lock gets its own persistent highlight, same visual language as a
        // physical caps-lock LED — distinguishes "locked on" from a plain momentary
        // press, which only brightens the icon (see isPressed below). Uses
        // keyBackgroundPressed (the same accent-ish color isActiveShift's icon tint
        // and the accent-drag popup's highlighted cell already use), not
        // keySpecialBackground — on a custom theme, keySpecialBackground is only a
        // small nudge off the base key color (see buildCustomTheme's smallNudge),
        // which read as flat, barely-distinguishable "weird grey" instead of a clear
        // locked-on indicator (real bug report).
        isCapsLockKey -> theme.accent
        !isGridMode && !showKeyBackgrounds -> null
        // Grid mode deliberately has only 4 meaningfully distinct colors — background,
        // border, spacebar accent, and the home-row tint below — not a separate "key
        // color"/"special key color" on top. Real user feedback: keeping keyBackground
        // and keySpecialBackground as distinct fields there just meant two theme
        // settings doing the same visual job (every cell is "boxed" by its border
        // regardless of key type), for no benefit.
        isGridMode -> theme.keyboardBackground
        key.keyType == dev.omakey.core.layout.KeyType.SPECIAL -> theme.keySpecialBackground
        else -> theme.keyBackground
    }
    val keyBackground = keyBackgroundSpec?.toComposeColor() ?: Color.Transparent
    val keyDescription = if (key.code == SpecialKeyCode.ENTER) describeKey(key, enterAction) else describeKey(key)
    // Grid mode: no gap between cells, square corners, and a hairline border in
    // theme.gridBorderColor — the same single color, at full opacity, on every key
    // regardless of type (shift/backspace/symbols/emoji/enter included). Previously
    // derived two different alpha levels from keyTextColor (dimmer for special keys),
    // which read as an inconsistency/bug rather than an intentional cue — real user
    // feedback, removed.
    // 10 dp: the one radius for everything on the keyboard (keys, chips, tiles, symbol cells).
    val keyShapeForMode = if (isGridMode) {
        androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    } else {
        craftedKeyShape(theme) ?: androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    }
    val gridBorderColor = theme.gridBorderColor.toComposeColor()
    Box(
        modifier = modifier
            .fillMaxHeight()
            // "Key lift": the pressed key rises and grows over its neighbours, drawn above them.
            // Scale and offset are draw-phase only; the key's touch area is unchanged.
            .let { m ->
                if (liftWhenPressed && isPressed) {
                    m.zIndex(1f).graphicsLayer {
                        scaleX = KEY_LIFT_SCALE
                        scaleY = KEY_LIFT_SCALE
                        translationY = -KEY_LIFT_RISE.toPx()
                        // No shadow: the rise and the size say "pressed"; a shadow made it muddy.
                        shape = keyShapeForMode
                    }
                } else {
                    m
                }
            }
            .let { m ->
                if (accessibleMode) {
                    m.combinedClickable(
                        onClickLabel = keyDescription,
                        onLongClickLabel = accessibleHold?.label,
                        onLongClick = accessibleHold?.action,
                    ) { onKeyTap(key.code) }
                        .semantics { contentDescription = keyDescription }
                } else {
                    m.semantics { contentDescription = keyDescription }
                }
            }
            // Drawing inset only; the touch area is the whole cell. Grows with the row height,
            // so a tall keyboard gets space between rows instead of thick slabs (see KeyInsets).
            .padding(
                horizontal = if (isGridMode) 0.dp else dev.omakey.core.layout.KeyInsets.HORIZONTAL_DP.dp,
                vertical = if (isGridMode) 0.dp else dev.omakey.core.layout.KeyInsets.verticalDp(rowHeightDp).dp,
            )
            .craftedKeyFace(theme, keyBackground, keyShapeForMode, drawsFace = keyBackgroundSpec != null && !isGridMode, isPressed = isPressed)
            // Home-row tint layered on top of the cell's own opaque fill, not
            // instead of the row's own background behind it. Real bug, fixed:
            // middleRowStripeColor previously only ever painted the row's own
            // container Box, which every key's opaque fill completely covers once
            // keys have solid backgrounds (Grid mode, or Normal mode's "Key
            // backgrounds" toggle) — the home-row highlight was invisible in both
            // cases. middleRowStripeColor is a low-alpha tint by design (see
            // OmakeyTheme's own preset values), so drawing it as a second background
            // layer composites correctly over whatever's already filled.
            .let { m -> if (isGridMode && isHomeRow && homeRowTinted) m.background(theme.middleRowStripeColor.toComposeColor(), keyShapeForMode) else m }
            .let { m -> if (isGridMode) m.gridCellBorder(gridBorderColor, theme.gridBorderWidth.toDp(), includeBottom = gridCellBottomBorder) else m },
        contentAlignment = Alignment.Center,
    ) {
        val isActiveShift = key.code == SpecialKeyCode.SHIFT && shiftOn
        // Fleksy-style treatment: special (non-space) keys sit dimmed by default and
        // light up to full brightness the moment they're actually held — makes the
        // letter keys (always full brightness) read as the primary content and the
        // control keys as secondary, plus gives a clear "yes, I registered your
        // press" cue for keys like backspace that have no other visual feedback.
        val isDimmable = key.keyType == dev.omakey.core.layout.KeyType.SPECIAL && !isSpace
        // Resolved against whatever this key's background actually turned out to be:
        // the spacebar, a pressed grid cell and the caps-lock key can all be carrying a
        // system accent colour that theme.keyTextColor was never chosen against, and
        // drawing the label in it regardless is how a label ends up invisible. For
        // every preset this returns keyTextColor unchanged — see OmakeyTheme.labelOn.
        val labelSurface = keyBackgroundSpec ?: theme.keyboardBackground
        val labelSpec = theme.labelOn(labelSurface)
        val labelColor = labelSpec.toComposeColor()
        // Fades are worked out against the real surface and stop at the WCAG floor
        // (3:1 for the control-key icons, 4.5:1 for text) — flat alphas fell well
        // below it on light themes. See OmakeyTheme.fadedLabelOn.
        val tint = when {
            // Caps lock sits on the accent fill, so its icon takes the on-accent colour.
            // Checked before active shift, which is also true while caps lock is on:
            // the old order drew the icon in the same colour as its own background.
            isCapsLockKey -> theme.onAccent.toComposeColor()
            // The accent as a tint on this key, lifted to 3:1 against it if needed.
            isActiveShift -> theme.accentOn(labelSurface).toComposeColor()
            isDimmable && !isPressed -> theme.fadedLabelOn(labelSurface, 0.5f, ThemeDerivation.MIN_UI_CONTRAST).toComposeColor()
            // The language name on the spacebar is a quiet reminder, not a label to
            // read on every keystroke — faded so it doesn't compete with the letters.
            isSpace -> theme.fadedLabelOn(labelSurface, SPACEBAR_LABEL_ALPHA).toComposeColor()
            else -> labelColor
        }
        val icon = keyIcon(key, capsLockOn, enterAction)
        val hint = if (showSecondarySymbols && icon == null) key.secondarySymbol else null
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = keyDescription, tint = tint, modifier = Modifier.size(20.dp))
        } else {
            Text(
                text = label,
                color = tint,
                fontFamily = fontFamily,
                fontSize = fontSize,
                // Nudged down to leave the top of the key to the hint.
                modifier = if (hint != null) Modifier.padding(top = 10.dp) else Modifier,
            )
        }
        if (hint != null) {
            Text(
                // A letter hint (ъ on х) follows the keycaps' case, like the label does.
                text = if (hint.length == 1 && (alwaysShowUppercaseLetters || shiftOn || capsLockOn)) LocalCasing.current.upper(hint) else hint,
                // Faded from the key's label, but never below 4.5:1 (hints only
                // appear on keys without an icon, so labelSpec is what it sits beside).
                color = theme.fadedLabelOn(labelSurface, SECONDARY_SYMBOL_ALPHA).toComposeColor(),
                fontFamily = fontFamily,
                fontSize = (10 * textScale).sp,
                maxLines = 1,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp),
            )
        }
    }
}

/** How much a pressed letter grows and rises with the "Key lift" tap preview. */
private const val KEY_LIFT_SCALE = 1.18f
private val KEY_LIFT_RISE = 6.dp

/** How faded the language name on the spacebar is — see KeyRowView's tint. */
private const val SPACEBAR_LABEL_ALPHA = 0.4f

/** How faded a key's secondary symbol is: readable, but clearly second to the letter. */
private const val SECONDARY_SYMBOL_ALPHA = 0.55f

/** A crafted theme's own key corners (Typewriter round, Terminal square); null keeps the
 * keyboard's one 10 dp radius, which every other theme uses. */
internal fun craftedKeyShape(theme: dev.omakey.core.theme.OmakeyTheme): androidx.compose.ui.graphics.Shape? {
    if (theme.crafted == null) return null
    return when (theme.keyShape) {
        dev.omakey.core.theme.KeyShape.PILL -> androidx.compose.foundation.shape.RoundedCornerShape(50)
        dev.omakey.core.theme.KeyShape.SQUARE -> androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
        dev.omakey.core.theme.KeyShape.ROUNDED -> androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    }
}

/**
 * The key's face. Every theme but a crafted one: its fill, as always. A crafted theme adds its
 * look when the key draws a face at all (not in Grid mode, not with key backgrounds off):
 * FROSTED a hairline edge, lighter at the top, so a see-through key still reads as a key;
 * KEYCAP a 2 dp darker lip along the bottom that the press sinks into; OUTLINE a 1 dp stroke.
 */
private fun Modifier.craftedKeyFace(
    theme: dev.omakey.core.theme.OmakeyTheme,
    fill: Color,
    shape: androidx.compose.ui.graphics.Shape,
    drawsFace: Boolean,
    isPressed: Boolean,
): Modifier {
    val look = theme.crafted?.keyLook
    if (look == null || !drawsFace) return background(fill, shape)
    val label = theme.keyTextColor.toComposeColor()
    return when (look) {
        dev.omakey.core.theme.crafted.KeyLook.FROSTED -> background(fill, shape).let { m ->
            if (isPressed) m else m.border(
                0.75.dp,
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(label.copy(alpha = 0.20f), label.copy(alpha = 0.06f))),
                shape,
            )
        }
        dev.omakey.core.theme.crafted.KeyLook.KEYCAP -> if (isPressed) background(fill, shape) else drawBehind {
            val lip = 2.dp.toPx()
            val shade = androidx.compose.ui.graphics.lerp(fill, Color.Black, 0.22f)
            drawOutline(shape.createOutline(size, layoutDirection, this), shade)
            drawOutline(shape.createOutline(androidx.compose.ui.geometry.Size(size.width, size.height - lip), layoutDirection, this), fill)
        }
        dev.omakey.core.theme.crafted.KeyLook.OUTLINE -> background(fill, shape).let { m ->
            if (isPressed) m else m.border(1.dp, theme.gridBorderColor.toComposeColor(), shape)
        }
        dev.omakey.core.theme.crafted.KeyLook.SOLID -> background(fill, shape)
    }
}

/** The user's key text size as a factor ([dev.omakey.core.layout.KeyTextSize]), provided by the
 * keyboard and by Settings' previews. A local rather than a parameter: it reaches every key label
 * without threading through each row and grid call. */
internal val LocalKeyTextScale = androidx.compose.runtime.staticCompositionLocalOf { 1f }

/** The active language's casing, so key labels drawn in capitals use its rules (Turkish i → İ,
 * ı → I). Provided by the keyboard; root rules elsewhere (Settings' previews). */
internal val LocalCasing = androidx.compose.runtime.staticCompositionLocalOf { dev.omakey.core.locale.Casing.ROOT }


/**
 * The candidates for the word in focus, in small text over the top of the first letter row:
 * the active one (what space types, or where a swipe moved to) in the middle, the previous and
 * next either side. All of them sit on one track a third of the width apart, and a swipe slides
 * the track so the next one glides into the middle. See [dev.omakey.core.predict.CandidatePlacement].
 *
 * The text grows with the phone's text size only up to [CANDIDATE_MAX_FONT_SCALE]: the point is
 * that a large text size no longer cuts the words, and a third of the keyboard fits a long word
 * at this size. One that still doesn't fit loses letters from its middle, keeping its ending.
 */
@Composable
internal fun CandidateLine(
    candidates: List<String>,
    activeIndex: Int,
    /** The active candidate is only the word as it stands, which space keeps: its slot is left
     * blank. No quote marks on the keys: the bold already says which one is active. */
    blankActive: Boolean,
    /** A fill behind the whole line (Grid mode's border colour), or none. */
    band: dev.omakey.core.theme.ColorSpec? = null,
    surface: dev.omakey.core.theme.ColorSpec,
    theme: OmakeyTheme,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    modifier: Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val fontSize = (CANDIDATE_TEXT_SP * minOf(density.fontScale, CANDIDATE_MAX_FONT_SCALE) / density.fontScale).sp
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .height(CANDIDATE_LINE_HEIGHT_DP.dp)
            .let { m -> if (band != null) m.background(band.toComposeColor()) else m }
            .clipToBounds(),
    ) {
        val slot = maxWidth / 3
        // The track's left edge, so that candidate [activeIndex] lands in the middle third.
        val trackOffset by androidx.compose.animation.core.animateDpAsState(
            targetValue = slot * (1 - activeIndex),
            animationSpec = androidx.compose.animation.core.tween(CANDIDATE_SLIDE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            label = "candidate-track",
        )
        val slotPx = with(density) { slot.toPx() } - with(density) { CANDIDATE_SLOT_PADDING_DP.dp.toPx() }
        Row(
            Modifier
                .offset(x = trackOffset)
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            candidates.forEachIndexed { index, word ->
                val isActive = index == activeIndex
                val weight = if (isActive) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal
                val style = androidx.compose.ui.text.TextStyle(fontFamily = fontFamily, fontSize = fontSize, fontWeight = weight)
                val label = if (isActive && blankActive) "" else word
                val shown = remember(label, fontSize, slotPx, weight) {
                    dev.omakey.core.layout.WholeWordFit.cutMiddle(label) { measurer.measure(it, style, maxLines = 1).size.width <= slotPx }
                }
                // The colours animate with the slide, so the bold moves with the word.
                val color by androidx.compose.animation.animateColorAsState(
                    (if (isActive) theme.labelOn(surface) else theme.fadedLabelOn(surface, SUGGESTION_FADED_ALPHA)).toComposeColor(),
                    androidx.compose.animation.core.tween(CANDIDATE_SLIDE_MS),
                    label = "candidate-color",
                )
                Text(
                    text = shown,
                    style = style,
                    color = color,
                    maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.width(slot),
                )
            }
        }
    }
}

/** Candidate text size before the phone's text size, which it follows only up to [CANDIDATE_MAX_FONT_SCALE]. */
private const val CANDIDATE_TEXT_SP = 12f
private const val CANDIDATE_MAX_FONT_SCALE = 1.25f

/** The band the candidates sit in, centred on the seam between the bar and the first row. */
internal const val CANDIDATE_LINE_HEIGHT_DP = 18

/** Room either side of a candidate within its third. */
private const val CANDIDATE_SLOT_PADDING_DP = 8

/** How long a swipe's slide takes. */
private const val CANDIDATE_SLIDE_MS = 200

/** The two thumbs of a [dev.omakey.core.gesture.TwoThumbSwipe] in progress, in the key grid's
 * pixels: where each started, where each is now, and whether the swipe has already fired. */
private class TwoThumbTrack(
    val start: dev.omakey.core.gesture.TwoThumbSwipe.Start,
    val otherId: androidx.compose.ui.input.pointer.PointerId,
    val startA: Float,
    val startB: Float,
) {
    var yA = startA
    var yB = startB
    var fired = false
}

