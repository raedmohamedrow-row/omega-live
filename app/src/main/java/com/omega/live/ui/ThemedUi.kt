package com.omega.live.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omega.live.theme.ThemeConfig

val LocalTheme = staticCompositionLocalOf<ThemeConfig> { error("no theme") }

/** Maps a [ThemeConfig] onto Material, so standard controls pick up its colors too. */
@Composable
fun OmegaTheme(theme: ThemeConfig, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = theme.palette(dark)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = Color(p.primary), onPrimary = Color(p.onPrimary),
        secondary = Color(p.accent), background = Color(p.background), onBackground = Color(p.onSurface),
        surface = Color(p.surface), onSurface = Color(p.onSurface),
        surfaceVariant = Color(p.background), onSurfaceVariant = Color(p.onSurfaceMuted),
        surfaceContainerHighest = Color(p.background), surfaceContainerHigh = Color(p.surface),
        secondaryContainer = Color(p.primary), onSecondaryContainer = Color(p.onPrimary),
        outline = Color(p.outline), outlineVariant = Color(p.outline),
    )
    MaterialTheme(colorScheme = colors) {
        // Text without a color of its own would be black, also on a dark background.
        CompositionLocalProvider(LocalTheme provides theme, LocalContentColor provides colors.onBackground, content = content)
    }
}

@Composable
fun textStyle(style: ThemeConfig.TextStyle) = TextStyle(
    fontSize = style.size.sp,
    fontWeight = FontWeight(style.weight),
    fontFamily = when (LocalTheme.current.typography.family) {
        ThemeConfig.FontFamily.SANS -> FontFamily.SansSerif
        ThemeConfig.FontFamily.SERIF -> FontFamily.Serif
        ThemeConfig.FontFamily.MONO -> FontFamily.Monospace
    },
)

/** A titled group of controls on one card, styled by the theme's card and shape settings. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalTheme.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(theme.shape.large.dp)
    val alpha = theme.card.alpha * if (theme.card.style == ThemeConfig.CardStyle.GLASS) 0.7f else 1f
    Column {
        Text(
            title, style = textStyle(theme.typography.title), color = colors.onBackground,
            modifier = Modifier.padding(start = theme.spacing.xs.dp, bottom = theme.spacing.sm.dp),
        )
        Column(
            Modifier.fillMaxWidth()
                .then(if (theme.card.elevation > 0f) Modifier.shadow(theme.card.elevation.dp, shape) else Modifier)
                .clip(shape)
                .background(colors.surface.copy(alpha = alpha))
                .then(
                    if (theme.card.style == ThemeConfig.CardStyle.OUTLINED && theme.card.borderWidth > 0f)
                        Modifier.border(theme.card.borderWidth.dp, colors.outline, shape) else Modifier,
                )
                .padding(theme.spacing.md.dp),
            verticalArrangement = Arrangement.spacedBy(theme.spacing.md.dp),
            content = content,
        )
    }
}
