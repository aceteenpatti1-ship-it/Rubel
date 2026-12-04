package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.PinnedLink

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinnedLinkSheet(
    editingLink: PinnedLink?,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, isDefaultOpen: Boolean) -> Unit,
    onDelete: ((PinnedLink) -> Unit)? = null
) {
    var title by remember(editingLink) { mutableStateOf(editingLink?.title.orEmpty()) }
    var url by remember(editingLink) { mutableStateOf(editingLink?.url.orEmpty()) }
    var isDefaultOpen by remember(editingLink) { mutableStateOf(editingLink?.isDefaultOpen ?: false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingLink == null) "Add pinned link" else "Edit pinned link",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pinned_link_title_input")
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Link") },
                placeholder = { Text("Enter a full domain, for example example.com") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pinned_link_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Open at startup",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Loads this link as soon as the app opens",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isDefaultOpen,
                    onCheckedChange = { isDefaultOpen = it },
                    modifier = Modifier.testTag("pinned_link_startup_switch")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editingLink != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(editingLink) },
                        modifier = Modifier.testTag("delete_pinned_link_button")
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_pinned_link_button")
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (url.isNotBlank()) {
                            onSave(title, url, isDefaultOpen)
                        }
                    },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.testTag("save_pinned_link_button")
                ) {
                    Text("Save")
                }
            }
        }
    }
}
