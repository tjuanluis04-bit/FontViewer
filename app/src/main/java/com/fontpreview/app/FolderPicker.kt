package com.fontpreview.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

private fun displayPath(current: File, root: File): String {
    val rel = current.absolutePath.removePrefix(root.absolutePath).trim('/')
    return if (rel.isEmpty()) {
        "Almacenamiento interno"
    } else {
        "Almacenamiento interno / " + rel.replace("/", " / ")
    }
}

/**
 * Ventana flotante para elegir una carpeta del almacenamiento interno.
 * Permite entrar a subcarpetas, subir de nivel y crear carpetas nuevas sin salir de la pantalla.
 */
@Composable
fun FolderPickerDialog(
    title: String,
    initialFolder: File?,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (File) -> Unit
) {
    val root = remember { storageRoot() }
    var current by remember {
        mutableStateOf(
            initialFolder?.takeIf {
                it.isDirectory && it.absolutePath.startsWith(root.absolutePath)
            } ?: root
        )
    }
    var refreshTick by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val atRoot = current.absolutePath == root.absolutePath

    val subFolders = remember(current, refreshTick) {
        current.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.8f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    displayPath(current, root),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            val parent = current.parentFile
                            current = if (parent != null &&
                                parent.absolutePath.startsWith(root.absolutePath)
                            ) {
                                parent
                            } else {
                                root
                            }
                        },
                        enabled = !atRoot
                    ) { Text("↑ Subir") }
                    TextButton(onClick = {
                        creating = !creating
                        newName = ""
                        errorMsg = null
                    }) { Text("+ Nueva carpeta") }
                }

                if (creating) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            errorMsg = null
                        },
                        label = { Text("Nombre de la carpeta nueva") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    errorMsg?.let {
                        Text(it, color = Color.Red, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = {
                            creating = false
                            newName = ""
                            errorMsg = null
                        }) { Text("Cancelar") }
                        TextButton(onClick = {
                            val clean = newName.trim()
                            if (clean.isEmpty() || clean.contains('/') || clean == "." || clean == "..") {
                                errorMsg = "Nombre no válido"
                            } else {
                                val target = File(current, clean)
                                if (target.isDirectory || target.mkdirs()) {
                                    current = target
                                    creating = false
                                    newName = ""
                                    errorMsg = null
                                    refreshTick++
                                } else {
                                    errorMsg = "No se pudo crear la carpeta"
                                }
                            }
                        }) { Text("Crear y abrir") }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (subFolders.isEmpty()) {
                        Text(
                            "No hay subcarpetas aquí. Puedes usar esta carpeta o crear una nueva.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(subFolders) { folder ->
                                ListItem(
                                    headlineContent = { Text(folder.name) },
                                    leadingContent = { Text("📁") },
                                    modifier = Modifier.clickable { current = folder }
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onConfirm(current) }) { Text(confirmLabel) }
                }
            }
        }
    }
}
