package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.layout.COLUMNS
import dev.klarheit.launcher.layout.ROWS

/**
 * Non-gesture alternative to drag: pick a page and a grid position from an
 * accessible list (contracts/home-ui-contract.md §4).
 */
@Composable
fun MoveIconDialog(
    appLabel: String,
    pageCount: Int,
    initialPage: Int,
    onDismiss: () -> Unit,
    onMove: (page: Int, cell: Int) -> Unit,
) {
    var page by remember { mutableIntStateOf(initialPage.coerceIn(0, pageCount - 1)) }
    val pages = (0 until pageCount.coerceAtLeast(1)).toList()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("move_dialog"),
        title = { Text("Move $appLabel") },
        text = {
            Column {
                if (pages.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                    ) {
                        pages.forEach { candidate ->
                            TextButton(
                                onClick = { page = candidate },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("move_page_$candidate"),
                            ) {
                                Text(
                                    text = "Page ${candidate + 1}",
                                    fontWeight = if (candidate == page) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                )
                            }
                        }
                    }
                }
                for (row in 0 until ROWS) {
                    Row(Modifier.fillMaxWidth()) {
                        for (column in 0 until COLUMNS) {
                            val cell = row * COLUMNS + column
                            val description =
                                "Page ${page + 1}, row ${row + 1}, column ${column + 1}"
                            TextButton(
                                onClick = { onMove(page, cell) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = description }
                                    .testTag("move_to_${page}_$cell"),
                            ) {
                                Text("${row + 1}·${column + 1}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
