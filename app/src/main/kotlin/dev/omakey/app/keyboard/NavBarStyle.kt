package dev.omakey.app.keyboard

import android.os.Build
import android.view.Window
import androidx.core.view.WindowCompat
import dev.omakey.core.layout.KeyboardPlacement
import dev.omakey.core.theme.ColorSpec
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.ThemeDerivation

/** How the system navigation bar looks below the keyboard: [color] is always opaque. */
internal data class NavBarStyle(val color: ColorSpec, val darkButtons: Boolean)

/**
 * The navigation bar matching [theme], so the keyboard reads as one surface down to the edge of
 * the screen. Null while floating: the app is behind the bar there, not the keyboard, so its look
 * stays the system's.
 */
internal fun navBarStyle(theme: OmakeyTheme, placement: KeyboardPlacement): NavBarStyle? {
    if (placement == KeyboardPlacement.FLOATING) return null
    // A crafted theme's keyboardBackground is clear; its base is the solid colour.
    val background = theme.crafted?.base ?: theme.keyboardBackground
    val solid = ColorSpec(background.argb or 0xFF000000)
    return NavBarStyle(solid, darkButtons = !ThemeDerivation.isDark(solid))
}

/** Puts a [NavBarStyle] on the keyboard's [window], and the window's own look back for null. */
internal class KeyboardNavBar(private val window: Window) {
    private val controller = WindowCompat.getInsetsController(window, window.decorView)

    @Suppress("DEPRECATION")
    private val systemColor = window.navigationBarColor
    private val systemDarkButtons = controller.isAppearanceLightNavigationBars

    fun apply(style: NavBarStyle?) {
        // Android 15+ draws the keyboard behind the bar and ignores this colour; older versions
        // paint the bar with it.
        @Suppress("DEPRECATION")
        window.navigationBarColor = style?.color?.argb?.toInt() ?: systemColor
        // With 3-button navigation the system lays a translucent grey over a see-through bar
        // unless told not to: the shaded strip under the keyboard (user report).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = style == null
        // Without that grey the buttons need their own contrast with the keyboard.
        controller.isAppearanceLightNavigationBars = style?.darkButtons ?: systemDarkButtons
    }
}
