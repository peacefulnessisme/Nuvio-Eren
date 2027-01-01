package com.nuvio.app.features.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.glass.LocalLiquidGlassBackdrop
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.glass.nuvioBackdropSource
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop

/** Shared liquid glass styling wired into the app's real [ambientLiquidGlass] system. */
internal object MangaGlass {
    val SurfaceDark = Color(0xFF0A0A0D)
    val GlassFill = Color(0x52121216)
    val GlassFillStrong = Color(0x78101014)
    val GlassFillSubtle = Color(0x381C1C22)
    val GlassRim = Color.White.copy(alpha = 0.22f)
    val GlassRimStrong = Color.White.copy(alpha = 0.34f)

    val GlassBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.26f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.18f),
        ),
    )

    val GlassBorderStrongBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.40f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.24f),
        ),
    )
}

/**
 * Applies the app's real liquid glass surface (backdrop blur, vibrancy, lens refraction,
 * edge highlight) when a [LocalLiquidGlassBackdrop] is present, with a graceful frosted
 * fallback on older devices or surfaces without a live backdrop.
 */
internal fun Modifier.frostedGlass(
    shape: Shape,
    fill: Color = MangaGlass.GlassFill,
    strongBorder: Boolean = false,
    blurRadius: Dp = 18.dp,
): Modifier = composed {
    val tint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    clip(shape)
        .ambientLiquidGlass(
            shape = shape,
            tint = tint,
            fallback = tint,
            blurRadius = blurRadius,
            withVibrancy = true,
            withHighlight = false,
            withShadow = false,
        )
        .border(
            width = 1.dp,
            color = Color.White.copy(alpha = 0.1f),
            shape = shape,
        )
}

/**
 * The exact glass surface of the chapter list cards: Kyant backdrop with vibrancy, edge highlight
 * and lens refraction over the live backdrop, 18.dp blur, surfaceVariant tint at 45%, plus the
 * hairline white rim. Reused by the reader controls so they read as the same glass.
 */
internal fun Modifier.chapterGlass(
    shape: Shape,
    rim: Boolean = true,
): Modifier = composed {
    val tint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    clip(shape)
        .ambientLiquidGlass(
            shape = shape,
            tint = tint,
            fallback = tint,
            blurRadius = 18.dp,
        )
        .let { surface ->
            if (rim) {
                surface.border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.1f),
                    shape = shape,
                )
            } else {
                surface
            }
        }
}

/**
 * Captures [background] into a [com.nuvio.app.core.ui.glass.NuvioBackdrop] and exposes it to
 * [overlay] via [LocalLiquidGlassBackdrop] so all floating glass controls refract live content.
 */
@Composable
internal fun MangaGlassBackdropContainer(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val backdrop = rememberNuvioBackdrop()
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nuvioBackdropSource(backdrop),
            content = background,
        )
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop) {
            overlay()
        }
    }
}

/** Circular liquid-glass icon button (Back, Settings, Previous, Next, Refresh, Search, etc.). */
@Composable
internal fun FrostedCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val bg = when {
        active -> Color.White
        enabled -> MangaGlass.GlassFill
        else -> MangaGlass.GlassFillSubtle
    }
    val tint = when {
        active -> Color.Black
        enabled -> Color.White
        else -> Color.White.copy(alpha = 0.34f)
    }
    val base = modifier.size(size)
    Box(
        modifier = if (active) {
            base
                .clip(CircleShape)
                .background(bg, CircleShape)
                .border(1.dp, MangaGlass.GlassBorderStrongBrush, CircleShape)
                .clickable(enabled = enabled, onClick = onClick)
        } else {
            base
                .chapterGlass(CircleShape)
                .clickable(enabled = enabled, onClick = onClick)
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun FrostedBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    com.nuvio.app.core.ui.NuvioBackButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = Color.White,
        buttonSize = size,
        iconSize = 24.dp,
        contentDescription = "Back",
        hiddenUnderNativeNavigation = false,
    )
}

/** Translucent liquid-glass pill chip; pure white with black text when selected. */
@Composable
internal fun FrostedFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val base = modifier
    Box(
        modifier = (
            if (selected) {
                base.clip(shape)
                    .background(Color.White, shape)
                    .border(1.dp, MangaGlass.GlassBorderStrongBrush, shape)
            } else {
                base.frostedGlass(shape = shape, fill = MangaGlass.GlassFill, strongBorder = false, blurRadius = 10.dp)
            }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.90f),
            maxLines = 1,
        )
    }
}

/** Atmospheric full-screen blurred artwork background wired into live [LocalLiquidGlassBackdrop]. */
@Composable
internal fun AmbientBackdrop(
    imageUrl: String?,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 36.dp,
    topAlpha: Float = 0.55f,
    content: @Composable BoxScope.() -> Unit,
) {
    MangaGlassBackdropContainer(
        modifier = modifier.background(MangaGlass.SurfaceDark),
        background = {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().blur(blurRadius),
                    contentScale = ContentScale.Crop,
                    alpha = 0.55f,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 1f - topAlpha),
                            Color(0xC20D0D11),
                            Color(0xE808080A),
                        ),
                    ),
                ),
            )
        },
        overlay = content,
    )
}

/** Simple liquid-glass card container matching the app's rounded glass tiles. */
@Composable
internal fun FrostedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    fill: Color = MangaGlass.GlassFill,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .frostedGlass(shape = shape, fill = fill),
        content = content,
    )
}

@Composable
internal fun FrostedSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        trailing?.invoke()
    }
}

