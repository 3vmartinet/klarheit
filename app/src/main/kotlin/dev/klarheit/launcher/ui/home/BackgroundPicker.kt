package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.model.HomeBackground

/** Picker label and accessibility description (contract E6). */
fun HomeBackground.label(): String = when (this) {
    HomeBackground.BLACK -> "Black"
    HomeBackground.IOS6 -> "iOS 6"
    HomeBackground.IOS4 -> "iOS 4"
}

/**
 * Contract E3/E4/E6: three portrait thumbnails; tapping one applies and
 * persists it immediately and the sheet stays open to compare. Back or a
 * swipe down closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundPicker(
    current: HomeBackground,
    onChoose: (HomeBackground) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("background_picker"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Background", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HomeBackground.entries.forEach { option ->
                    val selected = option == current
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onChoose(option) }
                            .semantics {
                                contentDescription = "${option.label()} background"
                                role = Role.RadioButton
                                this.selected = selected
                            }
                            .testTag("background_${option.name}")
                            .padding(4.dp),
                    ) {
                        Box(
                            Modifier
                                .width(72.dp)
                                .height(128.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = RoundedCornerShape(10.dp),
                                ),
                        ) {
                            BackgroundThumbnail(option, Modifier.size(72.dp, 128.dp))
                        }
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
