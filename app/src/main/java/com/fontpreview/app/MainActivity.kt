package com.fontpreview.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FontEntry(val name: String, val uri: Uri)
data class ParsedFontName(val family: String, val variant: String)

private enum class ViewMode { LIST, GRID }

// Palabras de peso/estilo típicas en nombres de archivos de fuentes
private val STYLE_WORDS = listOf(
    "extralight", "ultralight", "semibold", "demibold", "extrabold", "ultrabold",
    "thin", "light", "regular", "normal", "medium", "bold", "black", "heavy",
    "italic", "oblique"
)

// Separa el nombre de archivo en familia + variante (ej: "Archivo-BoldItalic" -> "Archivo" / "Bold Italic")
fun parseFontName(rawName: String): ParsedFontName {
    val nameNoExt = rawName.substringBeforeLast('.', rawName)
    val cleaned = nameNoExt.replace('_', ' ').trim()
    val pattern = Regex("(?i)[- ]?((?:${STYLE_WORDS.joinToString("|")})+)$")
    val match = pattern.find(cleaned)

    return if (match != null && match.range.first > 0) {
        val family = cleaned.substring(0, match.range.first).trim(' ', '-').ifBlank { cleaned }
        var remaining = match.groupValues[1].lowercase()
        val foundWords = mutableListOf<String>()
        while (remaining.isNotEmpty()) {
            val w = STYLE_WORDS.firstOrNull { remaining.startsWith(it) } ?: break
            foundWords.add(w.replaceFirstChar { c -> c.uppercase() })
            remaining = remaining.removePrefix(w)
        }
        val variant = if (foundWords.isEmpty()) "Regular" else foundWords.joinToString(" ")
        ParsedFontName(family, variant)
    } else {
        ParsedFontName(cleaned, "Regular")
    }
}

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("font_viewer_prefs", Context.MODE_PRIVATE)

        // Valor inicial del modo oscuro: si el usuario ya lo eligió antes, se respeta;
        // si es la primera vez, se toma del sistema como punto de partida.
        val nightFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemIsDark = nightFlags == Configuration.UI_MODE_NIGHT_YES
        val initialDarkMode = prefs.getBoolean("dark_mode", systemIsDark)

        setContent {
            var darkMode by remember { mutableStateOf(initialDarkMode) }
            val colorScheme = if (darkMode) darkColorScheme() else lightColorScheme()

            MaterialTheme(colorScheme = colorScheme) {
                FontViewerScreen(
                    savedFolderUri = prefs.getString("folder_uri", null),
                    onFolderSaved = { uri ->
                        prefs.edit().putString("folder_uri", uri.toString()).apply()
                    },
                    savedFavorites = prefs.getStringSet("favorites", emptySet()) ?: emptySet(),
                    onFavoritesSaved = { favs ->
                        prefs.edit().putStringSet("favorites", favs).apply()
                    },
                    darkMode = darkMode,
                    onDarkModeChanged = { value ->
                        darkMode = value
                        prefs.edit().putBoolean("dark_mode", value).apply()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontViewerScreen(
    savedFolderUri: String?,
    onFolderSaved: (Uri) -> Unit,
    savedFavorites: Set<String>,
    onFavoritesSaved: (Set<String>) -> Unit,
    darkMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current

    var folderUri by remember { mutableStateOf(savedFolderUri?.let { Uri.parse(it) }) }
    var fonts by remember { mutableStateOf(listOf<FontEntry>()) }
    var selectedFont by remember { mutableStateOf<FontEntry?>(null) }
    var typeface by remember { mutableStateOf<Typeface?>(null) }
    var previewText by remember {
        mutableStateOf("El veloz murciélago hindú comía feliz cardillo y kiwi. 0123456789")
    }
    var previewFontSize by remember { mutableStateOf(24f) }
    var favorites by remember { mutableStateOf(savedFavorites) }
    var showOnlyFavorites by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(ViewMode.LIST) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Cache de typefaces ya cargados, para no releer archivos al recomponer la grilla
    val typefaceCache = remember { mutableStateMapOf<Uri, Typeface?>() }

    // Lista que efectivamente se muestra y por la que navegan las flechas
    val displayedFonts = remember(fonts, favorites, showOnlyFavorites) {
        if (showOnlyFavorites) fonts.filter { favorites.contains(it.uri.toString()) } else fonts
    }

    // Agrupadas por familia (Regular/Bold/Italic juntas bajo el mismo nombre base)
    val groupedFamilies = remember(displayedFonts) {
        displayedFonts
            .map { font -> font to parseFontName(font.name) }
            .groupBy { it.second.family }
            .toSortedMap(compareBy { it.lowercase() })
            .map { (family, list) ->
                family to list
                    .sortedWith(compareBy { it.second.variant })
                    .map { it.first to it.second.variant }
            }
    }

    fun toggleFavorite(font: FontEntry) {
        val key = font.uri.toString()
        val newFavorites = if (favorites.contains(key)) favorites - key else favorites + key
        favorites = newFavorites
        onFavoritesSaved(newFavorites)
    }

    fun selectByOffset(offset: Int) {
        if (displayedFonts.isEmpty()) return
        val currentIndex = displayedFonts.indexOf(selectedFont)
        val nextIndex = if (currentIndex == -1) {
            0
        } else {
            ((currentIndex + offset) % displayedFonts.size + displayedFonts.size) % displayedFonts.size
        }
        selectedFont = displayedFonts[nextIndex]
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            selectedFont = null
            typeface = null
            folderUri = uri
            onFolderSaved(uri)
        }
    }

    // Escanea la carpeta elegida en busca de archivos .ttf / .otf
    LaunchedEffect(folderUri) {
        val uri = folderUri ?: return@LaunchedEffect
        loading = true
        errorMsg = null
        fonts = withContext(Dispatchers.IO) {
            try {
                val tree = DocumentFile.fromTreeUri(context, uri)
                tree?.listFiles()
                    ?.filter { doc ->
                        doc.isFile && (
                            doc.name?.endsWith(".ttf", ignoreCase = true) == true ||
                                doc.name?.endsWith(".otf", ignoreCase = true) == true
                            )
                    }
                    ?.map { FontEntry(it.name ?: "sin nombre", it.uri) }
                    ?.sortedBy { it.name.lowercase() }
                    ?: emptyList()
            } catch (e: Exception) {
                errorMsg = "No se pudo leer la carpeta: ${e.message}"
                emptyList()
            }
        }
        loading = false
    }

    // Carga el Typeface de la fuente seleccionada (vista previa grande)
    LaunchedEffect(selectedFont) {
        val font = selectedFont ?: return@LaunchedEffect
        typeface = typefaceCache[font.uri] ?: withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openFileDescriptor(font.uri, "r")?.use { pfd ->
                    Typeface.Builder(pfd.fileDescriptor).build()
                }
            } catch (e: Exception) {
                errorMsg = "No se pudo cargar la fuente: ${e.message}"
                null
            }
        }.also { typefaceCache[font.uri] = it }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Visor de Tipografías") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            Button(onClick = { folderPicker.launch(null) }) {
                Text(if (folderUri == null) "Elegir carpeta de fuentes" else "Cambiar carpeta")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = previewText,
                onValueChange = { previewText = it },
                label = { Text("Texto de prueba") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Control de tamaño de letra de la vista previa
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tamaño: ${previewFontSize.toInt()}sp", modifier = Modifier.width(90.dp))
                Slider(
                    value = previewFontSize,
                    onValueChange = { previewFontSize = it },
                    valueRange = 10f..60f,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Filtro de favoritos
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Solo favoritos", modifier = Modifier.weight(1f))
                Switch(checked = showOnlyFavorites, onCheckedChange = { showOnlyFavorites = it })
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Toggle manual de modo oscuro, independiente del sistema
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Modo oscuro", modifier = Modifier.weight(1f))
                Switch(checked = darkMode, onCheckedChange = { onDarkModeChanged(it) })
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Selector de vista: lista o cuadrícula
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = viewMode == ViewMode.LIST,
                    onClick = { viewMode = ViewMode.LIST },
                    label = { Text("Lista") }
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = viewMode == ViewMode.GRID,
                    onClick = { viewMode = ViewMode.GRID },
                    label = { Text("Cuadrícula") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            errorMsg?.let {
                Text(it, color = Color.Red)
                Spacer(modifier = Modifier.height(8.dp))
            }

            selectedFont?.let { font ->
                val isFavorite = favorites.contains(font.uri.toString())
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                font.name,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { toggleFavorite(font) }) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Marcar como favorita",
                                    tint = if (isFavorite) Color(0xFFE53935) else Color.Gray
                                )
                            }
                            IconButton(onClick = { selectByOffset(-1) }) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Fuente anterior")
                            }
                            IconButton(onClick = { selectByOffset(1) }) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Fuente siguiente")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = previewText,
                            fontSize = previewFontSize.sp,
                            fontFamily = typeface?.let { FontFamily(it) } ?: FontFamily.Default
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (loading) {
                Text("Cargando fuentes...")
            }

            if (!loading && folderUri != null && displayedFonts.isEmpty()) {
                Text(
                    if (showOnlyFavorites) "Todavía no marcaste ninguna fuente como favorita."
                    else "No se encontraron archivos .ttf u .otf en esta carpeta."
                )
            }

            if (viewMode == ViewMode.LIST) {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    groupedFamilies.forEach { (family, entries) ->
                        item {
                            Text(
                                family,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(entries) { (font, variant) ->
                            val isFavorite = favorites.contains(font.uri.toString())
                            ListItem(
                                headlineContent = { Text(variant) },
                                supportingContent = { Text(font.name, style = MaterialTheme.typography.bodySmall) },
                                trailingContent = {
                                    IconButton(onClick = { toggleFavorite(font) }) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = "Marcar como favorita",
                                            tint = if (isFavorite) Color(0xFFE53935) else Color.Gray
                                        )
                                    }
                                },
                                modifier = Modifier.clickable { selectedFont = font }
                            )
                        }
                        item { Divider() }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 84.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    groupedFamilies.forEach { (family, entries) ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                family,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        gridItems(entries) { (font, variant) ->
                            FontGridTile(
                                font = font,
                                variantLabel = variant,
                                isSelected = selectedFont == font,
                                isFavorite = favorites.contains(font.uri.toString()),
                                typefaceCache = typefaceCache,
                                onClick = { selectedFont = font },
                                onToggleFavorite = { toggleFavorite(font) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FontGridTile(
    font: FontEntry,
    variantLabel: String,
    isSelected: Boolean,
    isFavorite: Boolean,
    typefaceCache: SnapshotStateMap<Uri, Typeface?>,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val typeface = typefaceCache[font.uri]

    // Carga perezosa: solo se pide el typeface cuando el tile se compone en pantalla
    LaunchedEffect(font.uri) {
        if (!typefaceCache.containsKey(font.uri)) {
            val tf = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openFileDescriptor(font.uri, "r")?.use { pfd ->
                        Typeface.Builder(pfd.fileDescriptor).build()
                    }
                } catch (e: Exception) {
                    null
                }
            }
            typefaceCache[font.uri] = tf
        }
    }

    Card(
        modifier = Modifier
            .padding(4.dp)
            .aspectRatio(1f)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "Aa",
                    fontSize = 26.sp,
                    fontFamily = typeface?.let { FontFamily(it) } ?: FontFamily.Default
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    variantLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(28.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Marcar como favorita",
                    tint = if (isFavorite) Color(0xFFE53935) else Color.Gray,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
