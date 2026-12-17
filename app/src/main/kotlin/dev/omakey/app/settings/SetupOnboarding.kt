package dev.omakey.app.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.omakey.app.design.ButtonKind
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.OmakeyButton
import dev.omakey.app.design.OmakeyField
import dev.omakey.core.icons.OmakeyIcons

/**
 * The first thing a new install shows: turn omakey on, choose it, try it. Android keeps these two
 * steps in its own screens, and a keyboard that isn't both does nothing, so a new user used to
 * land on the full Settings list with only a small card at the top saying so (developer request,
 * 2026-12-17).
 *
 * Each step follows the system's real state ([rememberSetupStatus]), so coming back from the
 * keyboard list moves on by itself. Shown until the user finishes or skips it once; an install
 * that is already set up (an update) never sees it.
 */
object SetupOnboarding {
    private const val PREFS = dev.omakey.core.settings.InstallDefaults.PREFS_NAME
    private const val KEY_DONE = "setup_onboarding_done"

    fun shouldShow(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return false
        if (isOmakeyEnabled(context) && isOmakeyDefaultIme(context)) {
            markDone(context)
            return false
        }
        return true
    }

    fun markDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply()
    }
}

@Composable
internal fun SetupOnboardingScreen(
    onOpenSystemSettings: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onFinish: () -> Unit,
) {
    val (isEnabled, isDefault) = rememberSetupStatus()
    val c = Omakey.colors
    // Back skips, like the Skip button: the user can always come back from the card in Settings.
    BackHandler(onBack = onFinish)
    Surface(modifier = Modifier.fillMaxSize(), color = c.ground) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (!(isEnabled && isDefault)) OmakeyButton("Skip", onFinish, kind = ButtonKind.Quiet, height = 40.dp)
            }
            Text(
                if (isEnabled && isDefault) "You're all set" else "Set up omakey",
                style = Omakey.type.headline,
                color = c.ink,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                if (isEnabled && isDefault) {
                    "omakey is your keyboard now. Give it a try below, then make it yours in Settings."
                } else {
                    "Two quick steps in your phone's settings, and omakey is your keyboard in every app."
                },
                style = Omakey.type.body,
                color = c.muted,
            )
            SetupStep(
                number = 1,
                title = "Turn on omakey",
                body = "In your phone's keyboard list, switch omakey on. Android warns that a keyboard " +
                    "can collect what you type: omakey works offline, and what you type stays on your phone.",
                done = isEnabled,
                current = !isEnabled,
                action = "Open keyboard list",
                onAction = onOpenSystemSettings,
            )
            SetupStep(
                number = 2,
                title = "Choose omakey",
                body = "Pick omakey in the keyboard switcher, so it opens whenever you type.",
                done = isEnabled && isDefault,
                current = isEnabled && !isDefault,
                action = "Choose keyboard",
                onAction = onSwitchKeyboard,
            )
            if (isEnabled && isDefault) {
                var text by remember { mutableStateOf("") }
                OmakeyField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = false,
                    minLines = 3,
                    placeholder = "Try it: type anything",
                    modifier = Modifier.fillMaxWidth(),
                )
                OmakeyButton("Done", onFinish, kind = ButtonKind.Primary, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** One step: a number (a check once done), what to do, and its button while it's the step to do. */
@Composable
private fun SetupStep(
    number: Int,
    title: String,
    body: String,
    done: Boolean,
    current: Boolean,
    action: String,
    onAction: () -> Unit,
) {
    val c = Omakey.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.surface, RoundedCornerShape(dev.omakey.app.design.Radius.card))
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(32.dp).background(if (done || current) c.ink else c.tonal, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(OmakeyIcons.Check, contentDescription = "Done", tint = c.onInk, modifier = Modifier.size(18.dp))
            } else {
                Text("$number", style = Omakey.type.label, color = if (current) c.onInk else c.muted)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = Omakey.type.row, color = if (done || current) c.ink else c.muted)
            if (!done) Text(body, style = Omakey.type.body, color = c.muted)
            if (current) {
                Spacer(Modifier.height(4.dp))
                OmakeyButton(action, onAction, kind = ButtonKind.Primary, height = 44.dp)
            }
        }
    }
}
