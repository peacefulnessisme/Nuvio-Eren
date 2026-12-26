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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Shared frosted / liquid glass styling matching the app's reference screenshots. */
internal object MangaGlass {
    val SurfaceDark = Color(0xFF0A0A0D)
    val GlassFill = Color(0xB8141418)
    val GlassFillStrong = Color(0xD4101014)
    val GlassFillSubtle = Color(0x661C1C22)

    val GlassBorderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.18f),
        ),
    )

    val GlassBorderStrongBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.10f),
            Color.White.copy(alpha = 0.24f),
        ),
    )
}

internal fun Modifier.frostedGlass(
    shape: Shape,
    fill: Color = MangaGlass.GlassFill,
    strongBorder: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(fill, shape)
    .border(
        width = 1.dp,
        brush = if (strongBorder) MangaGlass.GlassBorderStrongBrush else MangaGlass.GlassBorderBrush,
        shape = shape,
    )

/** Circular frosted-glass icon button (Back, Settings, Previous, Next, Refresh, Search, etc.). */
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
    Box(
        modifier = modifier
            .size(size)
            .frostedGlass(shape = CircleShape, fill = bg, strongBorder = active || enabled)
            .clickable(enabled = enabled, onClick = onClick),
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
) = FrostedCircleButton(
    icon = Icons.AutoMirrored.Rounded.ArrowBack,
    contentDescription = "Back",
    onClick = onClick,
    modifier = modifier,
    size = size,
)

/** Translucent pill chip; pure white with black text when selected. */
@Composable
internal fun FrostedFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .frostedGlass(
                shape = shape,
                fill = if (selected) Color.White else MangaGlass.GlassFill,
                strongBorder = selected,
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

/** Atmospheric full-screen blurred artwork background matching Details & Sources screenshots. */
@Composable
internal fun AmbientBackdrop(
    imageUrl: String?,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 36.dp,
    topAlpha: Float = 0.55f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(MangaGlass.SurfaceDark)) {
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
                        Color(0xCC0D0D11),
                        Color(0xF008080A),
                    ),
                ),
            ),
        )
        content()
    }
}

/** Simple frosted card container matching the rounded glass tiles in screenshots. */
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
