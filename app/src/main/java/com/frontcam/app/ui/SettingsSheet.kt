package com.frontcam.app.ui

import android.util.Range
import android.util.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frontcam.app.camera.CameraCapabilitiesProvider
import com.frontcam.app.camera.FrontCameraCapabilities
import com.frontcam.app.ui.theme.AccentYellow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    capabilities: FrontCameraCapabilities?,
    currentResolution: Size?,
    currentFps: Range<Int>?,
    currentAwb: Int?,
    manualIsoEnabled: Boolean,
    isoValue: Float,
    onResolutionSelected: (Size?) -> Unit,
    onFpsSelected: (Range<Int>?) -> Unit,
    onAwbSelected: (Int?) -> Unit,
    onManualIsoToggled: (Boolean) -> Unit,
    onIsoChanged: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Câmera frontal — todas as capacidades", style = MaterialTheme.typography.titleMedium)
            Text(
                "Aplicado somente à câmera frontal deste aparelho",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )

            if (capabilities == null) {
                Text("Não foi possível ler as capacidades da câmera frontal.")
                return@Column
            }

            Spacer(4.dp)
            SectionTitle("Resolução da foto")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ChoiceChip("Auto", currentResolution == null) { onResolutionSelected(null) } }
                items(capabilities.supportedPhotoSizes.take(12)) { size ->
                    ChoiceChip(
                        "${size.width}x${size.height}",
                        currentResolution == size
                    ) { onResolutionSelected(size) }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            SectionTitle("Taxa de quadros (FPS)")
            val fpsOptions = remember30_60_max(capabilities.supportedFpsRanges)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ChoiceChip("Auto", currentFps == null) { onFpsSelected(null) } }
                items(fpsOptions) { range ->
                    ChoiceChip("${range.upper} fps", currentFps == range) { onFpsSelected(range) }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            SectionTitle("Balanço de branco")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ChoiceChip("Auto", currentAwb == null) { onAwbSelected(null) } }
                items(capabilities.supportedAwbModes) { mode ->
                    ChoiceChip(
                        CameraCapabilitiesProvider.awbModeName(mode),
                        currentAwb == mode
                    ) { onAwbSelected(mode) }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            SectionTitle("ISO manual")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Ativar controle manual de ISO", modifier = Modifier.padding(end = 12.dp))
                Switch(checked = manualIsoEnabled, onCheckedChange = onManualIsoToggled)
            }
            val isoRange = capabilities.isoRange
            if (manualIsoEnabled && isoRange != null) {
                Text("ISO: ${isoValue.toInt()}")
                Slider(
                    value = isoValue,
                    onValueChange = onIsoChanged,
                    valueRange = isoRange.lower.toFloat()..isoRange.upper.toFloat()
                )
            } else if (isoRange == null) {
                Text(
                    "Este sensor não expõe controle manual de ISO via Camera2.",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Spacer(16.dp)
        }
    }
}

/** Reduz a lista de faixas de FPS suportadas para as opções úteis: 30, 60 e o máximo do sensor. */
private fun remember30_60_max(all: List<Range<Int>>): List<Range<Int>> {
    if (all.isEmpty()) return emptyList()
    val fixed = all.filter { it.lower == it.upper }
    val thirty = fixed.firstOrNull { it.upper == 30 }
    val sixty = fixed.firstOrNull { it.upper == 60 }
    val max = fixed.maxByOrNull { it.upper }
    return listOfNotNull(thirty, sixty, max).distinct()
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AccentYellow else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(50),
        onClick = onClick
    ) {
        Text(
            label,
            color = if (selected) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun Spacer(height: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(height))
}
