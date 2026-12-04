package dev.omakey.app.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.design.ChoiceTile
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.SectionLabel
import dev.omakey.app.keyboard.ui.FontCatalog
import dev.omakey.app.keyboard.ui.craftedBackdrop
import dev.omakey.app.keyboard.ui.craftedKeyShape
import dev.omakey.core.theme.OmakeyTheme
import dev.omakey.core.theme.ThemeRepository
import dev.omakey.core.theme.crafted.CraftedTheme
import dev.omakey.core.theme.crafted.CraftedThemes
import dev.omakey.core.theme.crafted.KeyLook
import dev.omakey.core.theme.crafted.ThemeGroup
import dev.omakey.core.theme.crafted.storedFallback
import dev.omakey.core.theme.crafted.toOmakeyTheme
import dev.omakey.core.theme.toComposeColor

private val GROUP_TITLES = mapOf(
    ThemeGroup.OMANOTE to "omanote themes",
    ThemeGroup.GRADIENTS to "Gradients",
    ThemeGroup.FUN to "Fun",
)

/**
 * The crafted themes, grouped like the sound shelf: tap one and the keyboard takes it. Each tile is
 * the theme in miniature — its painting (a pre-cut thumbnail) or gradient, with four keys in its
 * own colours and look — for the phone's light or dark, as the keyboard will show it. Nothing here
 * decodes a full painting or works out a colour: both were done when the theme was built.
 */
@Composable
internal fun CraftedThemeShelf(themeRepository: ThemeRepository) {
    val current by themeRepository.currentTheme.collectAsState()
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (group in ThemeGroup.entries) {
            val themes = CraftedThemes.all.filter { it.group == group }
            SectionLabel(GROUP_TITLES.getValue(group), Modifier.padding(top = 12.dp))
            if (group == ThemeGroup.OMANOTE) {
                Text(
                    text = "Paintings from omanote · omanote.com",
                    style = Omakey.type.caption,
                    color = Omakey.colors.muted,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .semantics { role = Role.Button }
                        .clickable(onClickLabel = "Open omanote.com") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://omanote.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                )
            }
            themes.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { theme ->
                        CraftedThemeTile(
                            theme = theme,
                            dark = dark,
                            selected = current.id == theme.id,
                            onClick = { themeRepository.setTheme(theme.storedFallback()) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CraftedThemeTile(theme: CraftedTheme, dark: Boolean, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val look = remember(theme, dark) { theme.toOmakeyTheme(dark) }
    ChoiceTile(selected = selected, onClick = onClick, modifier = modifier, label = theme.name) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .craftedBackdrop(look, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp), thumbnail = true)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                MiniKeys(look)
            }
            Text(
                text = theme.name,
                style = Omakey.type.row.copy(fontSize = 14.sp),
                color = Omakey.colors.ink,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

/** Four keys drawn the way this theme draws them. */
@Composable
private fun MiniKeys(theme: OmakeyTheme) {
    val crafted = theme.crafted ?: return
    val shape = if (craftedKeyShape(theme) == null || theme.keyShape == dev.omakey.core.theme.KeyShape.ROUNDED) RoundedCornerShape(7.dp) else craftedKeyShape(theme)!!
    val font = remember(crafted.fontId) { crafted.fontId?.let(FontCatalog::forTheme) ?: dev.omakey.app.design.Figtree }
    val fill = theme.keyBackground.toComposeColor()
    val label = theme.labelOn(theme.keyBackground).toComposeColor()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        "abcd".forEach { c ->
            Box(
                Modifier
                    .weight(1f)
                    .height(28.dp)
                    .let { m ->
                        when (crafted.keyLook) {
                            KeyLook.OUTLINE -> m.border(1.dp, theme.gridBorderColor.toComposeColor(), shape)
                            KeyLook.FROSTED -> m.background(fill, shape).border(
                                0.75.dp,
                                Brush.verticalGradient(listOf(label.copy(alpha = 0.20f), label.copy(alpha = 0.06f))),
                                shape,
                            )
                            else -> m.background(fill, shape)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(c.toString(), color = label, fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}
