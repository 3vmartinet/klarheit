package dev.klarheit.launcher.ui.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.icons.WhiteBackgroundEditor
import dev.klarheit.launcher.model.IconBackground
import dev.klarheit.launcher.ui.components.IosSquircle
import dev.klarheit.launcher.ui.components.systemDarkColor

/** Picker label (contract IB3). */
fun IconBackground.label(): String = when (this) {
    IconBackground.ORIGINAL -> "Original"
    IconBackground.TRANSPARENT -> "Transparent"
    IconBackground.DARK -> "Dark"
}

/**
 * 011 contract IB2–IB4, research R7: three choices, each a sample white icon rendered through the
 * same editor the home screen uses. Tapping one applies and persists it at once; the sheet stays open
 * to compare. Back or a swipe down closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconBackgroundPicker(
    current: IconBackground,
    onChoose: (IconBackground) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val darkArgb = remember(context) { systemDarkColor(context) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("icon_background_picker"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Icon Backgrounds", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                IconBackground.entries.forEach { option ->
                    val selected = option == current
                    val sample = remember(option, darkArgb) { sampleTile(option, darkArgb) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onChoose(option) }
                            .semantics {
                                contentDescription = "${option.label()} icon backgrounds"
                                role = Role.RadioButton
                                this.selected = selected
                            }
                            .testTag("icon_background_${option.name}")
                            .padding(6.dp),
                    ) {
                        Image(
                            bitmap = sample,
                            contentDescription = null,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(IosSquircle)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = IosSquircle,
                                ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (selected) "✓ ${option.label()}" else option.label(),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val SAMPLE_PX = 128

/** A white tile with a blue glyph, edited exactly as a home icon would be for [option]. */
internal fun sampleTile(option: IconBackground, darkArgb: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(SAMPLE_PX, SAMPLE_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(10, 132, 255) }
    canvas.drawCircle(SAMPLE_PX / 2f, SAMPLE_PX / 2f, SAMPLE_PX * 0.26f, paint)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(SAMPLE_PX / 2f, SAMPLE_PX / 2f, SAMPLE_PX * 0.12f, paint)
    val mode = when (option) {
        IconBackground.ORIGINAL -> null
        IconBackground.TRANSPARENT -> WhiteBackgroundEditor.Mode.TRANSPARENT
        IconBackground.DARK -> WhiteBackgroundEditor.Mode.DARK
    }
    if (mode != null) {
        val pixels = IntArray(SAMPLE_PX * SAMPLE_PX)
        bitmap.getPixels(pixels, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX)
        if (WhiteBackgroundEditor.edit(pixels, SAMPLE_PX, SAMPLE_PX, mode, darkArgb)) {
            bitmap.setPixels(pixels, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX)
        }
    }
    return bitmap.asImageBitmap()
}
