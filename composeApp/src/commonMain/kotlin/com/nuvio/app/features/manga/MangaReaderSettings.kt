package com.nuvio.app.features.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogOption
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.NuvioScreen
import com.nuvio.app.core.ui.NuvioScreenHeader
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.features.settings.SettingsSwitchRow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MangaReaderSettings(
    val mode: Int = 0, // 0 = RTL, 1 = LTR, 2 = Vertical
    val scale: Int = 0, // 0 = Fit screen, 1 = Fit width, 2 = Crop, 3 = Stretch
    val zoom: Int = 100,
    val background: Int = 0, // 0 = Black, 1 = Gray, 2 = White
    val showInfo: Boolean = true,
    val sharpen: Boolean = false,
    val strength: Int = 2, // 1 = Low, 2 = Medium, 3 = High
    // Extended playback & reading experience options (all safe defaults for backwards compatibility)
    val doubleTapZoom: Int = 200, // 150, 200, 250, 300 (%)
    val tapZones: Boolean = true,
    val pageGap: Boolean = true,
    val preloadPages: Int = 2, // 0, 2, 4
    val brightnessDim: Int = 0, // 0, 20, 40, 60 (%)
    val colorFilter: Int = 0, // 0 = Normal, 1 = Grayscale, 2 = Sepia
)

object MangaReaderPreferences {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private var state by mutableStateOf<MangaReaderSettings?>(null)

    var settings: MangaReaderSettings
        get() = state ?: MangaExtensionsStorage.loadReader()
            ?.let { runCatching { json.decodeFromString<MangaReaderSettings>(it) }.getOrNull() }
            ?: MangaReaderSettings()
        set(value) {
            state = value
            runCatching { MangaExtensionsStorage.saveReader(json.encodeToString(value)) }
        }
}

private val ReadingModeLabels = listOf("Right to left", "Left to right", "Vertical")
private val PageScaleLabels = listOf("Fit screen", "Fit width", "Crop (fill)", "Stretch")
private val ZoomValues = listOf(100, 125, 150, 200)
private val DoubleTapValues = listOf(150, 200, 250, 300)
private val BackgroundLabels = listOf("Black", "Gray", "White")
private val SharpenLabels = listOf("Low", "Medium", "High")
private val PreloadValues = listOf(0, 2, 4)
private val DimValues = listOf(0, 20, 40, 60)
private val ColorFilterLabels = listOf("Normal", "Grayscale", "Warm sepia")

/**
 * Standalone full-screen Manga Reader settings page matching Nuvio's native Playback/Video
 * settings design (dark background, large title header, rounded groups, Back navigation).
 */
@Composable
fun MangaReaderSettingsScreen(
    onBack: () -> Unit,
    isTablet: Boolean = false,
) {
    PlatformBackHandler(enabled = true, onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.nuvio.colors.background),
    ) {
        NuvioScreen {
            stickyHeader {
                NuvioScreenHeader(
                    title = "Manga",
                    onBack = onBack,
                )
            }
            item {
                MangaReaderSettingsControls(isTablet = isTablet)
            }
            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

private enum class MangaPickerDialog {
    ReadingMode,
    PageScale,
    Background,
    ColorFilter,
    DefaultZoom,
    DoubleTapZoom,
    NightDimming,
    PreloadPages,
    SharpenStrength,
}

@Composable
fun MangaReaderSettingsControls(isTablet: Boolean) {
    val settings = MangaReaderPreferences.settings
    var activeDialog by remember { mutableStateOf<MangaPickerDialog?>(null) }

    fun save(value: MangaReaderSettings) {
        MangaReaderPreferences.settings = value
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 12.dp)) {
        SettingsSection(
            title = "Layout & display",
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = "Reading mode",
                    description = ReadingModeLabels.getOrElse(settings.mode) { ReadingModeLabels.first() },
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.ReadingMode },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Page scale",
                    description = PageScaleLabels.getOrElse(settings.scale) { PageScaleLabels.first() },
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.PageScale },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Background",
                    description = BackgroundLabels.getOrElse(settings.background) { BackgroundLabels.first() },
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.Background },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Color filters",
                    description = ColorFilterLabels.getOrElse(settings.colorFilter) { ColorFilterLabels.first() },
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.ColorFilter },
                )
            }
        }

        SettingsSection(
            title = "Reading experience",
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = "Default zoom",
                    description = "${settings.zoom}%",
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.DefaultZoom },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Double-tap zoom",
                    description = "${settings.doubleTapZoom / 100f}x",
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.DoubleTapZoom },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Night dimming",
                    description = if (settings.brightnessDim == 0) "Off" else "${settings.brightnessDim}% darker",
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.NightDimming },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Preload next pages",
                    description = if (settings.preloadPages == 0) "Off" else "${settings.preloadPages} pages ahead",
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.PreloadPages },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = "Tap zones navigation",
                    description = "Tap left/right edges to turn pages, center for menu",
                    checked = settings.tapZones,
                    isTablet = isTablet,
                    onCheckedChange = { save(settings.copy(tapZones = it)) },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = "Page gap (vertical mode)",
                    description = "Adds breathing space between stacked webtoon pages",
                    checked = settings.pageGap,
                    isTablet = isTablet,
                    onCheckedChange = { save(settings.copy(pageGap = it)) },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = "Show chapter and page number",
                    description = "Compact progress pill while reading",
                    checked = settings.showInfo,
                    isTablet = isTablet,
                    onCheckedChange = { save(settings.copy(showInfo = it)) },
                )
            }
        }

        SettingsSection(
            title = "Image enhancement",
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = "Manga line sharpen",
                    description = "Sharper ink edges and cleaner bubbles",
                    checked = settings.sharpen,
                    isTablet = isTablet,
                    onCheckedChange = { enabled ->
                        save(settings.copy(sharpen = enabled))
                    },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Sharpen strength",
                    description = if (settings.sharpen) {
                        SharpenLabels.getOrElse(settings.strength - 1) { "Medium" }
                    } else {
                        "Tap to compare Before / After"
                    },
                    isTablet = isTablet,
                    onClick = { activeDialog = MangaPickerDialog.SharpenStrength },
                )
            }
        }
    }

    when (activeDialog) {
        MangaPickerDialog.ReadingMode -> {
            MangaOptionPickerDialog(
                title = "Reading mode",
                options = ReadingModeLabels,
                selectedIndex = settings.mode.coerceIn(0, ReadingModeLabels.lastIndex),
                onSelect = {
                    save(settings.copy(mode = it))
                },
                onDismiss = { activeDialog = null },
                preview = { ReadingModePreview(selectedMode = settings.mode) },
            )
        }
        MangaPickerDialog.PageScale -> {
            MangaOptionPickerDialog(
                title = "Page scale",
                options = PageScaleLabels,
                selectedIndex = settings.scale.coerceIn(0, PageScaleLabels.lastIndex),
                onSelect = {
                    save(settings.copy(scale = it))
                },
                onDismiss = { activeDialog = null },
                preview = { PageScalePreview(selectedScale = settings.scale) },
            )
        }
        MangaPickerDialog.Background -> {
            MangaBackgroundPickerDialog(
                selectedIndex = settings.background.coerceIn(0, BackgroundLabels.lastIndex),
                onSelect = {
                    save(settings.copy(background = it))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.ColorFilter -> {
            MangaOptionPickerDialog(
                title = "Color filters",
                options = ColorFilterLabels,
                selectedIndex = settings.colorFilter.coerceIn(0, ColorFilterLabels.lastIndex),
                onSelect = {
                    save(settings.copy(colorFilter = it))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.DefaultZoom -> {
            MangaOptionPickerDialog(
                title = "Default zoom",
                options = ZoomValues.map { "$it%" },
                selectedIndex = ZoomValues.indexOf(settings.zoom).coerceAtLeast(0),
                onSelect = {
                    save(settings.copy(zoom = ZoomValues[it]))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.DoubleTapZoom -> {
            MangaOptionPickerDialog(
                title = "Double-tap zoom",
                options = DoubleTapValues.map { "${it / 100f}x" },
                selectedIndex = DoubleTapValues.indexOf(settings.doubleTapZoom).coerceAtLeast(1),
                onSelect = {
                    save(settings.copy(doubleTapZoom = DoubleTapValues[it]))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.NightDimming -> {
            MangaOptionPickerDialog(
                title = "Night dimming",
                options = DimValues.map { if (it == 0) "Off" else "-$it%" },
                selectedIndex = DimValues.indexOf(settings.brightnessDim).coerceAtLeast(0),
                onSelect = {
                    save(settings.copy(brightnessDim = DimValues[it]))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.PreloadPages -> {
            MangaOptionPickerDialog(
                title = "Preload next pages",
                options = PreloadValues.map { if (it == 0) "Off" else "$it pages ahead" },
                selectedIndex = PreloadValues.indexOf(settings.preloadPages).coerceAtLeast(1),
                onSelect = {
                    save(settings.copy(preloadPages = PreloadValues[it]))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        MangaPickerDialog.SharpenStrength -> {
            MangaOptionPickerDialog(
                title = "Sharpen strength",
                options = SharpenLabels,
                selectedIndex = (settings.strength - 1).coerceIn(0, 2),
                onSelect = {
                    save(settings.copy(strength = it + 1))
                },
                onDismiss = { activeDialog = null },
                preview = {
                    LineSharpenBeforeAfterPreview(
                        strength = settings.strength.coerceIn(1, 3),
                        enabled = settings.sharpen,
                    )
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun MangaOptionPickerDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    preview: (@Composable () -> Unit)? = null,
) {
    DialogSurface(
        onDismissRequest = onDismiss,
        title = title,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, label ->
                DialogOption(
                    text = label,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                )
            }
            if (preview != null) {
                Spacer(Modifier.height(6.dp))
                preview()
            }
        }
        DialogButtons {
            DialogButton(text = "Done", onClick = onDismiss)
        }
    }
}

@Composable
private fun MangaBackgroundPickerDialog(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val swatchColors = listOf(Color(0xFF000000), Color(0xFF3A3A3C), Color(0xFFF5F5F7))
    DialogSurface(
        onDismissRequest = onDismiss,
        title = "Background",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BackgroundLabels.forEachIndexed { idx, label ->
                val selected = selectedIndex == idx
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.nuvio.colors.accent else MaterialTheme.nuvio.colors.borderDefault,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelect(idx) }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(swatchColors[idx]),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.nuvio.colors.textPrimary,
                    )
                }
            }
        }
        DialogButtons {
            DialogButton(text = "Done", onClick = onDismiss)
        }
    }
}

/** Visual phone-frame example illustrating Fit screen, Fit width, Crop (fill), and Stretch distortion. */
@Composable
private fun PageScalePreview(selectedScale: Int) {
    val caption = when (selectedScale) {
        0 -> "Entire page stays visible with proportional margins"
        1 -> "Fills screen width edge-to-edge; scroll vertically"
        2 -> "Fills the whole screen; edges may be cropped"
        else -> "Stretched to fill frame (aspect ratio distorted)"
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF14161B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Mini live phone screen mockup
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        when (selectedScale) {
                            0 -> {
                                // Fit screen: centered portrait manga page with side bars
                                val pw = w * 0.56f
                                val ph = h * 0.90f
                                drawSampleMangaPage(
                                    topLeft = Offset((w - pw) / 2f, (h - ph) / 2f),
                                    pageSize = Size(pw, ph),
                                    stretchX = false,
                                )
                            }
                            1 -> {
                                // Fit width: full width, taller than frame (shows scrollable overflow hint)
                                val pw = w * 0.96f
                                val ph = h * 1.18f
                                drawSampleMangaPage(
                                    topLeft = Offset((w - pw) / 2f, -h * 0.08f),
                                    pageSize = Size(pw, ph),
                                    stretchX = false,
                                )
                            }
                            2 -> {
                                // Crop (fill): zoomed in so content fills frame and edges crop
                                val pw = w * 1.24f
                                val ph = h * 1.24f
                                drawSampleMangaPage(
                                    topLeft = Offset((w - pw) / 2f, (h - ph) / 2f),
                                    pageSize = Size(pw, ph),
                                    stretchX = false,
                                )
                            }
                            else -> {
                                // Stretch: clearly wide & squashed horizontally to demonstrate stretch!
                                val pw = w * 0.98f
                                val ph = h * 0.96f
                                drawSampleMangaPage(
                                    topLeft = Offset((w - pw) / 2f, (h - ph) / 2f),
                                    pageSize = Size(pw, ph),
                                    stretchX = true,
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = PageScaleLabels.getOrElse(selectedScale) { "Fit screen" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSampleMangaPage(topLeft: Offset, pageSize: Size, stretchX: Boolean) {
    val x = topLeft.x
    val y = topLeft.y
    val w = pageSize.width
    val h = pageSize.height

    // Paper background
    drawRect(color = Color(0xFFF3F3F5), topLeft = topLeft, size = pageSize)

    // Panel grid simulating a real manga page
    val pad = 4f
    val topPanelH = h * 0.42f
    drawRect(
        color = Color(0xFF1E222A),
        topLeft = Offset(x + pad, y + pad),
        size = Size(w - pad * 2, topPanelH),
        style = Stroke(width = 2f),
    )
    // Circle character head (turns into a wide oval when Stretched!)
    val cx = x + w * 0.5f
    val cy = y + pad + topPanelH * 0.52f
    if (stretchX) {
        withTransform({
            scale(scaleX = 1.65f, scaleY = 0.72f, pivot = Offset(cx, cy))
        }) {
            drawCircle(color = Color(0xFF2B2F38), radius = topPanelH * 0.30f, center = Offset(cx, cy))
        }
    } else {
        drawCircle(color = Color(0xFF2B2F38), radius = minOf(w, topPanelH) * 0.30f, center = Offset(cx, cy))
    }

    // Bottom two panels
    val botY = y + pad * 2 + topPanelH
    val botH = (h - topPanelH - pad * 3).coerceAtLeast(8f)
    val leftW = (w - pad * 3) * 0.48f
    drawRect(
        color = Color(0xFF3A4150),
        topLeft = Offset(x + pad, botY),
        size = Size(leftW, botH),
    )
    drawRect(
        color = Color(0xFFD6D8DE),
        topLeft = Offset(x + pad * 2 + leftW, botY),
        size = Size(w - leftW - pad * 3, botH),
    )
    // Speech bubble lines inside right panel
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(x + pad * 2 + leftW + 4f, botY + 5f),
        size = Size((w - leftW - pad * 3 - 8f).coerceAtLeast(6f), (botH * 0.55f).coerceAtLeast(6f)),
        cornerRadius = CornerRadius(6f, 6f),
    )
}

@Composable
private fun ReadingModePreview(selectedMode: Int) {
    val label = when (selectedMode) {
        0 -> "Swipe right → left (classic manga)"
        1 -> "Swipe left → right (western comic)"
        else -> "Scroll top ↓ bottom (webtoon)"
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF14161B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val arrow = when (selectedMode) {
                    0 -> "3 ← 2 ← 1"
                    1 -> "1 → 2 → 3"
                    else -> "1 ↓ 2"
                }
                Text(arrow, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

/** Side-by-side Before / After ink-line sharpness comparison. */
@Composable
private fun LineSharpenBeforeAfterPreview(strength: Int, enabled: Boolean) {
    val afterStroke = when (strength) {
        1 -> 2.4f
        2 -> 2.0f
        else -> 1.6f
    }
    val afterAlpha = when (strength) {
        1 -> 0.88f
        2 -> 0.95f
        else -> 1.0f
    }
    val effectiveAlpha = if (enabled) afterAlpha else 0.55f

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SharpenTile(
            label = "BEFORE",
            subtitle = "Soft scan",
            lineColor = Color(0xFF555966),
            paperColor = Color(0xFFE7E8EC),
            strokeWidth = 3.2f,
            alpha = 0.55f,
            modifier = Modifier.weight(1f),
        )
        SharpenTile(
            label = "AFTER",
            subtitle = if (enabled) "${SharpenLabels.getOrElse(strength - 1) { "Medium" }} sharpen" else "Off (same)",
            lineColor = if (enabled) Color(0xFF0B0C10) else Color(0xFF555966),
            paperColor = if (enabled) Color(0xFFFAFAFC) else Color(0xFFE7E8EC),
            strokeWidth = if (enabled) afterStroke else 3.2f,
            alpha = effectiveAlpha,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SharpenTile(
    label: String,
    subtitle: String,
    lineColor: Color,
    paperColor: Color,
    strokeWidth: Float,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF14161B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(paperColor),
            ) {
                val c = lineColor.copy(alpha = alpha)
                // Soft blurred halo behind lines for "BEFORE"
                if (alpha < 0.7f) {
                    drawLine(
                        color = lineColor.copy(alpha = 0.22f),
                        start = Offset(10f, size.height * 0.25f),
                        end = Offset(size.width - 10f, size.height * 0.25f),
                        strokeWidth = strokeWidth * 2.2f,
                    )
                    drawCircle(
                        color = lineColor.copy(alpha = 0.20f),
                        radius = size.height * 0.26f,
                        center = Offset(size.width * 0.34f, size.height * 0.56f),
                        style = Stroke(width = strokeWidth * 2.2f),
                    )
                }
                // Manga speed lines
                for (i in 0..3) {
                    val y = size.height * (0.20f + i * 0.18f)
                    drawLine(
                        color = c,
                        start = Offset(size.width * 0.56f, y),
                        end = Offset(size.width - 10f, y - 5f),
                        strokeWidth = strokeWidth,
                    )
                }
                // Character outline circle + eye strokes
                val cx = size.width * 0.34f
                val cy = size.height * 0.56f
                drawCircle(
                    color = c,
                    radius = size.height * 0.26f,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeWidth),
                )
                drawLine(c, Offset(cx - 8f, cy - 3f), Offset(cx - 2f, cy - 3f), strokeWidth = strokeWidth)
                drawLine(c, Offset(cx + 2f, cy - 3f), Offset(cx + 8f, cy - 3f), strokeWidth = strokeWidth)
                // Panel border
                drawRect(
                    color = c,
                    topLeft = Offset(3f, 3f),
                    size = Size(size.width - 6f, size.height - 6f),
                    style = Stroke(width = strokeWidth),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
