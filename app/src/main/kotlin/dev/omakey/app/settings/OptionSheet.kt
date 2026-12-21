package dev.omakey.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.Radius
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.icons.OmakeyIcons

/**
 * A setting with more choices than fit as tiles or chips on its page (developer's request,
 * 2026-12-21: "so crowded"): a drawer from the bottom with [title], an optional [hint], and the
 * choices as rows ([OptionRow]). Styled like the App rules drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptionSheet(
    title: String,
    hint: String?,
    onDismiss: () -> Unit,
    options: @Composable ColumnScope.() -> Unit,
) {
    val c = Omakey.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.ground,
        contentColor = c.ink,
        shape = RoundedCornerShape(topStart = Radius.card, topEnd = Radius.card),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).background(c.hairline, CircleShape)) },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(title, style = Omakey.type.title, color = c.ink, modifier = Modifier.semantics { heading() })
                if (hint != null) Text(hint, style = Omakey.type.caption, color = c.subtle)
            }
            SettingsCard { options() }
        }
    }
}

/**
 * One choice in an [OptionSheet]. [multi]: one of several that can each be on (a checkbox);
 * otherwise one of a set where picking it replaces the others (a check on the picked one).
 */
@Composable
internal fun OptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    description: String? = null,
    multi: Boolean = false,
) {
    val c = Omakey.colors
    val trailing = when {
        multi -> RowTrailing.Custom {
            Box(
                Modifier.size(22.dp)
                    .background(if (selected) c.accent else c.ground, RoundedCornerShape(6.dp))
                    .border(1.5.dp, if (selected) c.accent else c.hairline, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(OmakeyIcons.Check, null, tint = c.ground, modifier = Modifier.size(16.dp))
            }
        }
        selected -> RowTrailing.Custom { Icon(OmakeyIcons.Check, null, tint = c.accent, modifier = Modifier.size(20.dp)) }
        else -> RowTrailing.None
    }
    val select = if (multi) {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    }
    SettingsRowLayout(title = title, description = description, trailing = trailing, modifier = select)
}
