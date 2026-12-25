package com.nuvio.app.features.manga

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.settings.SettingsSwitchRow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MangaReaderSettings(
    val mode: Int = 0,
    val scale: Int = 0,
    val zoom: Int = 100,
    val background: Int = 0,
    val showInfo: Boolean = true,
    val sharpen: Boolean = false,
    val strength: Int = 2,
)

object MangaReaderPreferences {
    private val json = Json { ignoreUnknownKeys = true }
    private var state by mutableStateOf<MangaReaderSettings?>(null)

    var settings: MangaReaderSettings
        get() = state ?: MangaExtensionsStorage.loadReader()
            ?.let { runCatching { json.decodeFromString<MangaReaderSettings>(it) }.getOrNull() }
            ?: MangaReaderSettings()
        set(value) {
            state = value
            MangaExtensionsStorage.saveReader(json.encodeToString(value))
        }
}

@Composable
fun MangaReaderSettingsControls(isTablet: Boolean) {
    val settings = MangaReaderPreferences.settings
    fun save(value: MangaReaderSettings) {
        MangaReaderPreferences.settings = value
    }
    Column {
        Choice("Reading mode", listOf("Right to left", "Left to right", "Vertical"), settings.mode) {
            save(settings.copy(mode = it))
        }
        Choice("Page scale", listOf("Fit screen", "Fit width", "Crop (fill)", "Stretch"), settings.scale) {
            save(settings.copy(scale = it))
        }
        val zooms = listOf(100, 125, 150, 200)
        Choice("Zoom", zooms.map { "$it%" }, zooms.indexOf(settings.zoom)) { save(settings.copy(zoom = zooms[it])) }
        Choice("Background", listOf("Black", "Gray", "White"), settings.background) {
            save(settings.copy(background = it))
        }
        SettingsSwitchRow(
            title = "Show chapter and page number",
            checked = settings.showInfo,
            isTablet = isTablet,
            onCheckedChange = { save(settings.copy(showInfo = it)) },
        )
        SettingsSwitchRow(
            title = "Manga line sharpen",
            description = "Sharper line art in the reader",
            checked = settings.sharpen,
            isTablet = isTablet,
            onCheckedChange = { save(settings.copy(sharpen = it)) },
        )
        if (settings.sharpen) {
            Choice("Sharpen strength", listOf("Low", "Medium", "High"), settings.strength - 1) {
                save(settings.copy(strength = it + 1))
            }
        }
    }
}

@Composable
private fun Choice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, label ->
                FilterChip(selected = index == selected, onClick = { onSelect(index) }, label = { Text(label) })
            }
        }
    }
}
