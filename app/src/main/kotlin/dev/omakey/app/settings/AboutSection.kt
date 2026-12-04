package dev.omakey.app.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.omakey.app.BuildConfig
import dev.omakey.app.design.IconTile
import dev.omakey.app.design.Omakey
import dev.omakey.app.design.Radius
import dev.omakey.app.design.RowTrailing
import dev.omakey.app.design.SettingsCard
import dev.omakey.app.design.SettingsRowLayout
import dev.omakey.core.about.Changelog
import dev.omakey.core.about.Release
import dev.omakey.core.icons.OmakeyIcons

/** The Google Play build: no GitHub, no APK, no outside payment links (Play policy, and AGENTS
 * invariant 10). The GitHub build gets the star, Ko-fi and the update rows. */
private val isPlayBuild: Boolean get() = BuildConfig.FLAVOR == "play"

private const val PLAY_URL = "https://play.google.com/store/apps/details?id=dev.omakey.app"
private const val GITHUB_URL = "https://github.com/thehumanx/omakey"
private const val KOFI_URL = "https://ko-fi.com/thehumanx"
private const val FEEDBACK_EMAIL = "omakey@iambishistha.com"

/** CHANGELOG.md, bundled at build time (copyChangelog in app/build.gradle.kts), as releases —
 * without the GitHub / APK lines in the Play build. Empty if it can't be read. */
@Composable
internal fun rememberReleases(): List<Release> {
    val context = LocalContext.current
    return remember {
        runCatching { context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() } }
            .map { text -> Changelog.parse(text).map { if (isPlayBuild) it.forStore() else it } }
            .getOrDefault(emptyList())
            .filter { it.sections.isNotEmpty() || it.summary != null }
    }
}

/** Settings → About: who omakey is, a way to help it (rate / star / support), what's new, and a
 * way to reach the developer. The version sits on the hero, so it isn't a row of its own. */
@Composable
internal fun AboutSection(releases: List<Release>, onOpenWhatsNew: () -> Unit) {
    val context = LocalContext.current
    val c = Omakey.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero.
        Column(
            Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(Radius.card)).padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                rememberAppIcon(sizeDp = 76),
                contentDescription = null,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)),
            )
            Text("omakey", style = Omakey.type.title.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold), color = c.ink, modifier = Modifier.padding(top = 12.dp))
            Text(
                "The keyboard for people who type like they mean it.",
                style = Omakey.type.caption.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = c.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )
            Text(
                "Version ${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE}",
                style = Omakey.type.caption.copy(fontWeight = FontWeight.Medium),
                color = c.muted,
                modifier = Modifier.background(c.tonal, RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 5.dp),
            )
        }

        // The one ask: rate on Play, or star on GitHub.
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.card))
                .background(c.ink)
                .clickable(role = Role.Button) { if (isPlayBuild) openPlayListing(context) else open(context, GITHUB_URL) }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(42.dp).background(c.onInk.copy(alpha = 0.12f), RoundedCornerShape(Radius.control)), contentAlignment = Alignment.Center) {
                Icon(OmakeyIcons.Star, contentDescription = null, tint = Color(0xFFFFD24A), modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(if (isPlayBuild) "Enjoying omakey? Rate it" else "Star omakey on GitHub", style = Omakey.type.row, color = c.onInk)
                Text(
                    if (isPlayBuild) "A rating on Google Play helps other people find it." else "It's free and open source. A star helps other people find it.",
                    style = Omakey.type.caption.copy(fontSize = 12.5.sp),
                    color = c.onInk.copy(alpha = 0.72f),
                )
            }
        }

        SettingsCard {
            if (!isPlayBuild) {
                SettingsRowLayout(
                    title = "Support the work",
                    description = "Buy me a coffee on Ko-fi",
                    leading = { IconTile(OmakeyIcons.Coffee) },
                    trailing = RowTrailing.Chevron,
                    modifier = Modifier.clickable(role = Role.Button) { open(context, KOFI_URL) },
                )
            }
            SettingsRowLayout(
                title = "What's new",
                description = releases.firstOrNull()?.headline(),
                leading = { IconTile(OmakeyIcons.Sparkle) },
                trailing = RowTrailing.Chevron,
                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenWhatsNew),
            )
            SettingsRowLayout(
                title = "Send feedback",
                description = FEEDBACK_EMAIL,
                leading = { IconTile(OmakeyIcons.Mail) },
                trailing = RowTrailing.Chevron,
                modifier = Modifier.clickable(role = Role.Button) { sendFeedback(context) },
            )
        }
        Text(
            "Your typing never leaves your phone.",
            style = Omakey.type.caption,
            color = c.subtle,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** About → What's new: the changelog, newest release open, older ones a tap away. */
@Composable
internal fun WhatsNewOverlay(releases: List<Release>, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val c = Omakey.colors
    var open by rememberSaveable { mutableStateOf(0) }
    OverlayPage(title = "What's new", onBack = onClose) {
        items(releases.withIndex().toList(), key = { it.index }) { (index, release) ->
            val expanded = index == open
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(c.surface)
                    .clickable(enabled = !expanded) { open = index }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(release.version ?: "Coming next", style = Omakey.type.row.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), color = c.ink, modifier = Modifier.weight(1f))
                    Text(release.date ?: if (release.version == null) "in this build" else "", style = Omakey.type.caption, color = c.subtle)
                }
                if (expanded) {
                    release.summary?.let { Text(it, style = Omakey.type.caption.copy(fontSize = 13.5.sp, lineHeight = 19.sp), color = c.muted, modifier = Modifier.padding(top = 8.dp)) }
                    release.sections.forEach { section ->
                        Text(section.title.uppercase(), style = Omakey.type.label.copy(fontSize = 11.5.sp, letterSpacing = 0.7.sp), color = c.subtle, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                        section.items.forEach { item ->
                            Row(Modifier.padding(bottom = 7.dp)) {
                                Text("•", color = c.muted, modifier = Modifier.padding(end = 8.dp))
                                Text(markdownBold(item), style = Omakey.type.caption.copy(fontSize = 13.5.sp, lineHeight = 19.sp), color = c.ink)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** `**bold**` → bold, `` `code` `` → plain, the rest as written. */
private fun markdownBold(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.replace("`", "").split("**")
    parts.forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part) }
}

private fun open(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The Play Store app's own page for omakey where there is one, else the web listing. */
private fun openPlayListing(context: Context) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=dev.omakey.app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(market)
    } catch (_: ActivityNotFoundException) {
        open(context, PLAY_URL)
    }
}

private fun sendFeedback(context: Context) {
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$FEEDBACK_EMAIL"))
        .putExtra(Intent.EXTRA_SUBJECT, "omakey ${BuildConfig.VERSION_NAME} feedback")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(mail) }
}

/**
 * The launcher icon as a bitmap. It's an adaptive icon (XML layers) on Android 8+, which
 * painterResource can't draw — About crashed on it (2026-12-04) — so it is drawn through Android's
 * own Drawable at the size shown.
 */
@Composable
private fun rememberAppIcon(sizeDp: Int): ImageBitmap {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { (sizeDp * density).toInt() }
    return remember(px) {
        val drawable = context.packageManager.getApplicationIcon(context.applicationInfo)
        val bitmap = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, px, px)
        drawable.draw(android.graphics.Canvas(bitmap))
        bitmap.asImageBitmap()
    }
}
