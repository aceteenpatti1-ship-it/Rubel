package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ColumnType
import com.example.data.model.SaveColumnConfig
import com.example.data.model.defaultSaveColumns

@Composable
fun SaveSettingsDialog(
    currentFileUri: String,
    currentFormat: String,
    currentSeparator: String,
    currentColumns: List<SaveColumnConfig>,
    currentRemoveDuplicates: Boolean,
    pendingPickedUri: String?,
    onSelectExistingFile: () -> Unit,
    onCreateNewFile: (fileName: String, format: String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        fileUri: String,
        format: String,
        separator: String,
        columns: List<SaveColumnConfig>,
        removeDuplicates: Boolean
    ) -> Unit
) {
    val activeUri = pendingPickedUri ?: currentFileUri
    var format by remember(currentFormat) { mutableStateOf(currentFormat.ifBlank { "txt" }) }
    var separator by remember(currentSeparator) { mutableStateOf(currentSeparator.ifBlank { "|" }) }
    var columns by remember(currentColumns) {
        mutableStateOf(currentColumns.ifEmpty { defaultSaveColumns() })
    }
    var removeDuplicates by remember(currentRemoveDuplicates) { mutableStateOf(currentRemoveDuplicates) }
    var newFileName by remember { mutableStateOf("blast_export") }
    var showAddCustomCol by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Output File", style = MaterialTheme.typography.titleSmall)

                if (activeUri.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x26718AA7),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Selected: $activeUri",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSelectExistingFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_existing_file_button")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Select Existing File")
                }

                Text("Or create new", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = {
                            newFileName = it.replace(Regex("[^a-zA-Z0-9._\\-\\s]"), "")
                        },
                        label = { Text("file name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_export_filename_input")
                    )
                    Button(
                        onClick = {
                            val clean = newFileName.trim().ifBlank { "blast_export" }
                            onCreateNewFile(clean, format)
                        },
                        modifier = Modifier.testTag("create_new_export_file_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Create")
                    }
                }

                // Format chips (.txt / .xlsx)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = format == "txt",
                        onClick = { format = "txt" },
                        label = { Text(".txt") },
                        modifier = Modifier.testTag("format_txt_chip")
                    )
                    FilterChip(
                        selected = format == "xlsx",
                        onClick = { format = "xlsx" },
                        label = { Text(".xlsx") },
                        modifier = Modifier.testTag("format_xlsx_chip")
                    )
                }

                if (format == "txt") {
                    Text("Separator", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("|" to "Pipe |", "," to "Comma", "\t" to "Tab").forEach { (sepVal, label) ->
                            FilterChip(
                                selected = separator == sepVal,
                                onClick = { separator = sepVal },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Column {
                    Text("Columns", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Tap arrows to reorder",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                columns.forEachIndexed { index, col ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x26714466),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = col.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                if (col.type == ColumnType.CUSTOM && col.value.isNotBlank()) {
                                    Text(
                                        text = col.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val mutable = columns.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        columns = mutable
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (index < columns.lastIndex) {
                                        val mutable = columns.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        columns = mutable
                                    }
                                },
                                enabled = index < columns.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                            }
                            if (columns.size > 1) {
                                IconButton(
                                    onClick = {
                                        columns = columns.filterIndexed { i, _ -> i != index }
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (columns.none { it.type == ColumnType.COOKIE_KEY_VALUE }) {
                        OutlinedButton(onClick = {
                            columns = columns + SaveColumnConfig(ColumnType.COOKIE_KEY_VALUE, "Cookie Key Value")
                        }) {
                            Text("+ Key")
                        }
                    }
                    if (columns.none { it.type == ColumnType.ALL_COOKIES }) {
                        OutlinedButton(onClick = {
                            columns = columns + SaveColumnConfig(ColumnType.ALL_COOKIES, "All Cookies")
                        }) {
                            Text("+ All Cookies")
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddCustomCol = true },
                        modifier = Modifier.testTag("add_custom_column_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Custom Column")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Remove Duplicates", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Replace existing record if matching cookie key is found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = removeDuplicates,
                        onCheckedChange = { removeDuplicates = it },
                        modifier = Modifier.testTag("remove_duplicates_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(activeUri, format, separator, columns, removeDuplicates)
                },
                enabled = activeUri.isNotBlank() && columns.isNotEmpty(),
                modifier = Modifier.testTag("save_settings_confirm_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("reset_save_settings_button")
            ) {
                Text("Reset", color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showAddCustomCol) {
        var colLabel by remember { mutableStateOf("Note") }
        var colValue by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomCol = false },
            title = { Text("Add Custom Column") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = colLabel,
                        onValueChange = { colLabel = it },
                        label = { Text("Column label") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = colValue,
                        onValueChange = { colValue = it },
                        label = { Text("Fixed text value") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val label = colLabel.trim().ifBlank { "Custom text" }
                    columns = columns + SaveColumnConfig(ColumnType.CUSTOM, label, colValue)
                    showAddCustomCol = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomCol = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
