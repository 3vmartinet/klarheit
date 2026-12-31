package dev.klarheit.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.klarheit.launcher.model.InstalledApp

/**
 * iOS-style hold-and-release menu for an app icon (FR-015, T065).
 *
 * 008 contract M1/M2: App info, Remove from Folder (folder apps only), Move icon, Uninstall
 * (only when [InstalledApp.canUninstall]), Put to Safe. Contract S10: for an app in the Safe,
 * only Remove from Safe and Uninstall.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconContextMenu(
    app: InstalledApp,
    onDismiss: () -> Unit,
    onAppInfo: () -> Unit,
    onMove: () -> Unit,
    onUninstall: () -> Unit,
    /** 008 FR-012: hide the app in the Safe. */
    onPutToSafe: () -> Unit = {},
    /** 006 F6: set when the app sits in a folder; shows "Remove from Folder". */
    folderName: String? = null,
    onRemoveFromFolder: () -> Unit = {},
    /** 008 S10: the app sits in the Safe; shows the Safe variant. */
    inSafe: Boolean = false,
    onRemoveFromSafe: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("icon_menu"),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
            if (inSafe) {
                MenuAction("Remove from Safe", onRemoveFromSafe, tag = "menu_remove_from_safe")
                if (app.canUninstall) MenuAction("Uninstall", onUninstall, tag = "menu_uninstall")
            } else {
                MenuAction("App info", onAppInfo, tag = "menu_app_info")
                if (folderName != null) {
                    MenuAction(
                        label = "Remove from Folder",
                        onClick = onRemoveFromFolder,
                        accessibilityLabel = "Remove ${app.label} from folder $folderName",
                        tag = "menu_remove_from_folder",
                    )
                }
                MenuAction("Move icon", onMove, tag = "menu_move")
                if (app.canUninstall) MenuAction("Uninstall", onUninstall, tag = "menu_uninstall")
                MenuAction("Put to Safe", onPutToSafe, tag = "menu_put_to_safe")
            }
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 18.dp),
            )
        }
    }
}

@Composable
private fun MenuAction(
    label: String,
    onClick: () -> Unit,
    accessibilityLabel: String? = null,
    tag: String? = null,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(
                if (accessibilityLabel != null) {
                    Modifier.semantics { contentDescription = accessibilityLabel }
                } else {
                    Modifier
                },
            )
            .padding(vertical = 16.dp),
    )
}
