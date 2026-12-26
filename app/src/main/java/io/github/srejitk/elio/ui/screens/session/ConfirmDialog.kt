package io.github.srejitk.elio.ui.screens.session

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

/** Two-button confirm for actions that start, discard or delete a session. [destructive] colours the confirm label as an error. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    destructive: Boolean = false,
) {
    val c = ElioTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, style = EbType.caption.copy(fontWeight = FontWeight.Bold), color = if (destructive) MaterialTheme.colorScheme.error else c.text1)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel, style = EbType.caption, color = c.text2)
            }
        },
        title = { Text(title, style = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = c.text1) },
        text = { Text(text, style = EbType.body, color = c.text2) },
        shape = RoundedCornerShape(28.dp),
        containerColor = c.card,
    )
}
