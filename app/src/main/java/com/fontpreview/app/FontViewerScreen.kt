package com.fontpreview.app

import android.Manifest
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private enum class ViewMode { LIST, GRID }
private enum class Panel { NONE, TEXT, COLORS, AUTO, OPTIONS }
private enum class ColorTarget { TEXT, BACKGROUND, OUTLINE }

private fun f1(v: Float): String = "%.1f".format(v)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FontViewerScreen(
    savedFolderPath: String?,
    onFolderSaved: (String) -> Unit,
    savedFavorites: Set<String>,
    onFavoritesSaved: (Set<String>) -> Unit,
    darkMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit,
    includeSubfolders: Boolean,
    onIncludeSubfoldersChanged: (Boolean) -> Unit,
    resumeTick: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---------- Permiso de almacenamiento ----------
    var hasAccess by remember { mutableStateOf(hasStorageAccess(context)) }
    LaunchedEffect(resumeTick) { hasAccess = hasStorageAccess(context) }
    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasAccess = granted }

    // ---------- Estado general ----------
    var folderPath by remember { mutableStateOf(savedFolderPath) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var showMovePicker by remember { mutableStateOf(false) }
    var fonts by remember { mutableStateOf(listOf<FontEntry>()) }
    var reloadTick by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedFont by remember { mutableStateOf<FontEntry?>(null) }
    var previewTypeface by remember { mutableStateOf<Typeface?>(null) }
    var favorites by remember { mutableStateOf(savedFavorites) }
    var showOnlyFavorites by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(ViewMode.LIST) }
    var openPanel by remember { mutableStateOf(Panel.NONE) }
    var selectedPaths by remember { mutableStateOf(setOf<String>()) }
    var scrollTick by remember { mutableStateOf(0) }

    // ---------- Estilo del texto de prueba ----------
    var previewText by rememberSaveable {
        mutableStateOf("El veloz murciélago hindú comía feliz cardillo y kiwi. 0123456789")
    }
    var fontSize by rememberSaveable { mutableStateOf(28f) }
    var letterSpacing by rememberSaveable { mutableStateOf(0f) }
    var wordSpacing by rememberSaveable { mutableStateOf(0f) }
    var lineSpacing by rememberSaveable { mutableStateOf(1.2f) }
    var textColorArgb by rememberSaveable { mutableStateOf(0) }
    var bgColorArgb by rememberSaveable { mutableStateOf(0) }
    var outlineColorArgb by rememberSaveable { mutableStateOf(0) }
    var outlineWidth by rememberSaveable { mutableStateOf(2f) }
    var colorTarget by remember { mutableStateOf(ColorTarget.TEXT) }

    // ---------- Reproducción automática ----------
    var isPlaying by remember { mutableStateOf(false) }
    var playDown by rememberSaveable { mutableStateOf(true) }
    var playSpeed by rememberSaveable { mutableStateOf(1f) } // fuentes por segundo
    val intervalMs = (1000f / playSpeed).toLong()

    val typefaceCache = remember { mutableStateMapOf<String, Typeface?>() }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val selectionMode = selectedPaths.isNotEmpty()

    // ---------- Listas derivadas ----------
    val displayedFonts = remember(fonts, favorites, showOnlyFavorites) {
        if (showOnlyFavorites) fonts.filter { favorites.contains(it.path) } else fonts
    }

    // Agrupadas por familia (Regular/Bold/Italic juntas bajo el mismo nombre base)
    val groupedFamilies = remember(displayedFonts) {
        displayedFonts
            .map { font -> font to parseFontName(font.name) }
            .groupBy { it.second.family }
            .toSortedMap(compareBy<String> { it.lowercase() })
            .map { (family, list) ->
                family to list
                    .sortedBy { it.second.variant }
                    .map { it.first to it.second.variant }
            }
    }

    // Posición de cada fuente dentro de la lista/cuadrícula (1 encabezado por familia + sus variantes)
    val indexByPath = remember(groupedFamilies) {
        val map = HashMap<String, Int>()
        var idx = 0
        for ((_, entries) in groupedFamilies) {
            idx++ // encabezado de la familia
            for ((font, _) in entries) {
                map[font.path] = idx
                idx++
            }
        }
        map
    }

    // ---------- Acciones ----------
    fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            } catch (e: Exception) {
                try {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    Toast.makeText(
                        context,
                        "Abre Ajustes > Apps > Font Viewer > Permisos y activa el acceso a todos los archivos.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } else {
            legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun toggleFavorite(font: FontEntry) {
        val newFavorites = if (favorites.contains(font.path)) favorites - font.path else favorites + font.path
        favorites = newFavorites
        onFavoritesSaved(newFavorites)
    }

    fun selectByOffset(offset: Int) {
        if (displayedFonts.isEmpty()) return
        val size = displayedFonts.size
        val currentIndex = displayedFonts.indexOf(selectedFont)
        val nextIndex = if (currentIndex == -1) {
            if (offset >= 0) 0 else size - 1
        } else {
            ((currentIndex + offset) % size + size) % size
        }
        selectedFont = displayedFonts[nextIndex]
        scrollTick++
    }

    fun togglePath(path: String) {
        selectedPaths = if (selectedPaths.contains(path)) selectedPaths - path else selectedPaths + path
    }

    fun toggleFamily(entries: List<Pair<FontEntry, String>>) {
        val paths = entries.map { it.first.path }
        selectedPaths = if (selectedPaths.containsAll(paths)) {
            selectedPaths - paths.toSet()
        } else {
            selectedPaths + paths
        }
    }

    fun selectFamily(entries: List<Pair<FontEntry, String>>) {
        selectedPaths = selectedPaths + entries.map { it.first.path }
    }

    fun performMove(dest: File) {
        val toMove = selectedPaths.toList()
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { moveFonts(toMove, dest) }
            if (outcome.moved.isNotEmpty()) {
                val newFavs = favorites.map { outcome.moved[it] ?: it }.toSet()
                favorites = newFavs
                onFavoritesSaved(newFavs)
                selectedFont = selectedFont?.let { sf ->
                    outcome.moved[sf.path]?.let { FontEntry(it) } ?: sf
                }
                reloadTick++
            }
            selectedPaths = emptySet()

            val destName = if (dest.absolutePath == storageRoot().absolutePath) {
                "Almacenamiento interno"
            } else {
                dest.name
            }
            val lines = mutableListOf<String>()
            val movedCount = outcome.moved.size
            if (movedCount > 0) {
                lines.add(
                    "Se ${if (movedCount == 1) "movió 1 tipografía" else "movieron $movedCount tipografías"} a «$destName»."
                )
            }
            if (outcome.alreadyThere > 0) {
                lines.add("${outcome.alreadyThere} ya estaban en esa carpeta.")
            }
            if (outcome.nameConflicts > 0) {
                lines.add("${outcome.nameConflicts} no se movieron porque ya existe un archivo con el mismo nombre.")
            }
            if (outcome.failed > 0) {
                lines.add("${outcome.failed} no se pudieron mover.")
            }
            if (lines.isEmpty()) lines.add("No se movió ninguna tipografía.")
            Toast.makeText(context, lines.joinToString("\n"), Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Efectos ----------

    // Escanea la carpeta elegida
    LaunchedEffect(folderPath, includeSubfolders, reloadTick, hasAccess) {
        val path = folderPath
        if (path == null || !hasAccess) {
            fonts = emptyList()
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        val result = withContext(Dispatchers.IO) {
            runCatching { scanFonts(File(path), includeSubfolders) }
        }
        fonts = result.getOrElse {
            errorMsg = "No se pudo leer la carpeta: ${it.message}"
            emptyList()
        }
        loading = false
    }

    // Si la fuente seleccionada ya no está en la lista (por ejemplo, se movió fuera), se limpia
    LaunchedEffect(fonts) {
        val current = selectedFont
        if (current != null && fonts.none { it == current }) {
            selectedFont = null
            previewTypeface = null
        }
        selectedPaths = selectedPaths.filter { p -> fonts.any { it.path == p } }.toSet()
    }

    // Carga la tipografía de la vista previa (mantiene la anterior hasta que la nueva esté lista)
    LaunchedEffect(selectedFont) {
        val font = selectedFont
        if (font == null) {
            previewTypeface = null
        } else {
            ensureTypeface(typefaceCache, font.path)
            previewTypeface = typefaceCache[font.path]
        }
    }

    // Reproducción automática en bucle
    LaunchedEffect(isPlaying, playDown, playSpeed, displayedFonts) {
        if (!isPlaying) return@LaunchedEffect
        if (selectedFont == null) selectByOffset(if (playDown) 1 else -1)
        while (isActive) {
            delay(intervalMs)
            selectByOffset(if (playDown) 1 else -1)
        }
    }

    // La lista (o cuadrícula) acompaña a la fuente seleccionada con las flechas o la reproducción
    LaunchedEffect(scrollTick, viewMode) {
        val font = selectedFont ?: return@LaunchedEffect
        val idx = indexByPath[font.path] ?: return@LaunchedEffect
        val fast = isPlaying && intervalMs < 700
        if (viewMode == ViewMode.LIST) {
            val info = listState.layoutInfo
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            val itemSize = info.visibleItemsInfo.firstOrNull { it.index == idx }?.size
                ?: info.visibleItemsInfo.map { it.size }.maxOrNull()
                ?: 0
            val offset = -((viewport - itemSize) / 2)
            if (fast) listState.scrollToItem(idx, offset) else listState.animateScrollToItem(idx, offset)
        } else {
            val info = gridState.layoutInfo
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            val itemSize = info.visibleItemsInfo.firstOrNull { it.index == idx }?.size?.height
                ?: info.visibleItemsInfo.map { it.size.height }.maxOrNull()
                ?: 0
            val offset = -((viewport - itemSize) / 2)
            if (fast) gridState.scrollToItem(idx, offset) else gridState.animateScrollToItem(idx, offset)
        }
    }

    BackHandler(enabled = selectionMode) { selectedPaths = emptySet() }

    // ---------- Interfaz ----------
    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = {
                        val n = selectedPaths.size
                        Text(if (n == 1) "1 seleccionada" else "$n seleccionadas")
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedPaths = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancelar selección")
                        }
                    },
                    actions = {
                        TextButton(onClick = {
                            selectedPaths = displayedFonts.map { it.path }.toSet()
                        }) { Text("Todas") }
                        TextButton(onClick = { showMovePicker = true }) { Text("Mover") }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("Tipografías") },
                    actions = {
                        TextButton(
                            onClick = { showFolderPicker = true },
                            enabled = hasAccess
                        ) {
                            Text(if (folderPath == null) "Elegir carpeta" else "Cambiar carpeta")
                        }
                    }
                )
            }
        }
    ) { padding ->
        if (!hasAccess) {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .padding(24.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Para ver y mover tus tipografías, la app necesita acceso a los archivos del almacenamiento. Se concede una sola vez.",
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { requestStorageAccess() }) { Text("Conceder acceso") }
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .padding(horizontal = 12.dp)
                    .fillMaxSize()
            ) {
                OutlinedTextField(
                    value = previewText,
                    onValueChange = { previewText = it },
                    label = { Text("Texto de prueba") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                errorMsg?.let {
                    Text(it, color = Color.Red)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // ----- Vista previa -----
                selectedFont?.let { font ->
                    val isFavorite = favorites.contains(font.path)
                    val position = displayedFonts.indexOf(font)
                    val previewFamily = remember(previewTypeface) {
                        previewTypeface?.let { FontFamily(it) } ?: FontFamily.Default
                    }
                    val extraSpaces = wordSpacing.roundToInt()
                    val shownText = remember(previewText, extraSpaces) {
                        if (extraSpaces > 0) previewText.replace(" ", " ".repeat(extraSpaces + 1)) else previewText
                    }
                    val bgColor = if (bgColorArgb == 0) Color.Transparent else Color(bgColorArgb)
                    val effectiveTextColor = when {
                        textColorArgb != 0 -> Color(textColorArgb)
                        bgColorArgb != 0 -> if (Color(bgColorArgb).luminance() > 0.5f) Color.Black else Color.White
                        else -> Color.Unspecified
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = if (position >= 0) {
                                    "${font.name}  ·  ${position + 1}/${displayedFonts.size}"
                                } else {
                                    font.name
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { isPlaying = !isPlaying }) {
                                    Text(if (isPlaying) "Pausar" else "Reproducir")
                                }
                                Spacer(modifier = Modifier.weight(1f))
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bgColor)
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp)
                            ) {
                                StyledPreviewText(
                                    text = shownText,
                                    fontFamily = previewFamily,
                                    fontSizeSp = fontSize,
                                    letterSpacingSp = letterSpacing,
                                    lineHeightFactor = lineSpacing,
                                    textColor = effectiveTextColor,
                                    outlineColor = if (outlineColorArgb == 0) null else Color(outlineColorArgb),
                                    outlineWidthDp = outlineWidth
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // ----- Pestañas de ajustes -----
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    PanelChip("Texto", openPanel == Panel.TEXT) {
                        openPanel = if (openPanel == Panel.TEXT) Panel.NONE else Panel.TEXT
                    }
                    PanelChip("Colores", openPanel == Panel.COLORS) {
                        openPanel = if (openPanel == Panel.COLORS) Panel.NONE else Panel.COLORS
                    }
                    PanelChip(if (isPlaying) "Auto ▶" else "Auto", openPanel == Panel.AUTO) {
                        openPanel = if (openPanel == Panel.AUTO) Panel.NONE else Panel.AUTO
                    }
                    PanelChip("Opciones", openPanel == Panel.OPTIONS) {
                        openPanel = if (openPanel == Panel.OPTIONS) Panel.NONE else Panel.OPTIONS
                    }
                }

                if (openPanel != Panel.NONE) {
                    Surface(
                        tonalElevation = 2.dp,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 230.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            when (openPanel) {
                                Panel.TEXT -> {
                                    LabeledSlider("Tamaño", "${fontSize.roundToInt()} sp", fontSize, 10f..120f) {
                                        fontSize = it
                                    }
                                    LabeledSlider("Letras", f1(letterSpacing), letterSpacing, -3f..30f) {
                                        letterSpacing = it
                                    }
                                    LabeledSlider(
                                        "Palabras",
                                        "+${wordSpacing.roundToInt()}",
                                        wordSpacing,
                                        0f..12f,
                                        steps = 11
                                    ) { wordSpacing = it }
                                    LabeledSlider("Interlineado", f1(lineSpacing) + "×", lineSpacing, 0.6f..3f) {
                                        lineSpacing = it
                                    }
                                    TextButton(onClick = {
                                        fontSize = 28f
                                        letterSpacing = 0f
                                        wordSpacing = 0f
                                        lineSpacing = 1.2f
                                    }) { Text("Restablecer texto") }
                                }

                                Panel.COLORS -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChipSimple("Texto", colorTarget == ColorTarget.TEXT) {
                                            colorTarget = ColorTarget.TEXT
                                        }
                                        FilterChipSimple("Fondo", colorTarget == ColorTarget.BACKGROUND) {
                                            colorTarget = ColorTarget.BACKGROUND
                                        }
                                        FilterChipSimple("Contorno", colorTarget == ColorTarget.OUTLINE) {
                                            colorTarget = ColorTarget.OUTLINE
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))

                                    val currentArgb = when (colorTarget) {
                                        ColorTarget.TEXT -> textColorArgb
                                        ColorTarget.BACKGROUND -> bgColorArgb
                                        ColorTarget.OUTLINE -> outlineColorArgb
                                    }
                                    val applyColor: (Int) -> Unit = { argb ->
                                        when (colorTarget) {
                                            ColorTarget.TEXT -> textColorArgb = argb
                                            ColorTarget.BACKGROUND -> bgColorArgb = argb
                                            ColorTarget.OUTLINE -> outlineColorArgb = argb
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        ColorSwatch(
                                            color = null,
                                            label = if (colorTarget == ColorTarget.TEXT) "Auto" else "Sin",
                                            selected = currentArgb == 0,
                                            onClick = { applyColor(0) }
                                        )
                                        COLOR_PALETTE.forEach { c ->
                                            ColorSwatch(
                                                color = c,
                                                label = "",
                                                selected = currentArgb == c.toArgb(),
                                                onClick = { applyColor(c.toArgb()) }
                                            )
                                        }
                                    }

                                    var hexText by remember(colorTarget, currentArgb) {
                                        mutableStateOf(
                                            if (currentArgb == 0) "" else String.format("#%06X", currentArgb and 0xFFFFFF)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = hexText,
                                        onValueChange = { v ->
                                            hexText = v
                                            if (v.length == 7 && v.startsWith("#")) {
                                                try {
                                                    applyColor(android.graphics.Color.parseColor(v))
                                                } catch (e: IllegalArgumentException) {
                                                    // Código HEX no válido: se ignora
                                                }
                                            }
                                        },
                                        label = { Text("Color HEX (#RRGGBB)") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                    )

                                    if (colorTarget == ColorTarget.OUTLINE && outlineColorArgb != 0) {
                                        LabeledSlider("Grosor", "${outlineWidth.roundToInt()} dp", outlineWidth, 1f..8f) {
                                            outlineWidth = it
                                        }
                                    }

                                    TextButton(onClick = {
                                        textColorArgb = 0
                                        bgColorArgb = 0
                                        outlineColorArgb = 0
                                    }) { Text("Restablecer colores") }
                                }

                                Panel.AUTO -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Button(onClick = { isPlaying = !isPlaying }) {
                                            Text(if (isPlaying) "Pausar" else "Reproducir")
                                        }
                                        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                                        Text(
                                            "En bucle: al llegar al final vuelve al inicio.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChipSimple("↓ Hacia abajo", playDown) { playDown = true }
                                        FilterChipSimple("↑ Hacia arriba", !playDown) { playDown = false }
                                    }
                                    LabeledSlider("Velocidad", f1(playSpeed) + "/s", playSpeed, 0.2f..4f) {
                                        playSpeed = it
                                    }
                                }

                                Panel.OPTIONS -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChipSimple("Lista", viewMode == ViewMode.LIST) {
                                            viewMode = ViewMode.LIST
                                        }
                                        FilterChipSimple("Cuadrícula", viewMode == ViewMode.GRID) {
                                            viewMode = ViewMode.GRID
                                        }
                                    }
                                    SwitchRow("Solo favoritas", showOnlyFavorites) { showOnlyFavorites = it }
                                    SwitchRow("Incluir subcarpetas", includeSubfolders, onIncludeSubfoldersChanged)
                                    SwitchRow("Modo oscuro", darkMode, onDarkModeChanged)
                                    Text(
                                        "Consejo: mantén presionada una tipografía para seleccionarla y moverla. " +
                                            "Si mantienes presionado el nombre de una familia, se seleccionan todas sus variantes.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Panel.NONE -> {}
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // ----- Estado vacío / cargando -----
                if (loading) {
                    Text("Cargando fuentes...")
                } else if (folderPath == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Elige la carpeta donde están tus tipografías.", textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { showFolderPicker = true }) { Text("Elegir carpeta") }
                    }
                } else if (displayedFonts.isEmpty()) {
                    Text(
                        if (showOnlyFavorites) {
                            "Todavía no marcaste ninguna fuente como favorita."
                        } else {
                            "No se encontraron archivos .ttf u .otf en esta carpeta."
                        }
                    )
                }

                // ----- Lista o cuadrícula -----
                if (viewMode == ViewMode.LIST) {
                    LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                        groupedFamilies.forEach { (family, entries) ->
                            item {
                                FamilyHeader(
                                    family = family,
                                    count = entries.size,
                                    allSelected = selectedPaths.containsAll(entries.map { it.first.path }),
                                    onClick = { if (selectionMode) toggleFamily(entries) },
                                    onLongClick = { selectFamily(entries) }
                                )
                            }
                            items(entries) { (font, variant) ->
                                val isFavorite = favorites.contains(font.path)
                                val isChecked = selectedPaths.contains(font.path)
                                val isCurrent = selectedFont == font
                                val rowColor = when {
                                    isChecked -> MaterialTheme.colorScheme.secondaryContainer
                                    isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                    else -> Color.Transparent
                                }
                                ListItem(
                                    headlineContent = { Text(variant) },
                                    supportingContent = {
                                        Text(font.name, style = MaterialTheme.typography.bodySmall)
                                    },
                                    leadingContent = if (selectionMode) {
                                        { Checkbox(checked = isChecked, onCheckedChange = null) }
                                    } else {
                                        null
                                    },
                                    trailingContent = {
                                        IconButton(onClick = { toggleFavorite(font) }) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                contentDescription = "Marcar como favorita",
                                                tint = if (isFavorite) Color(0xFFE53935) else Color.Gray
                                            )
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = rowColor),
                                    modifier = Modifier.combinedClickable(
                                        onClick = {
                                            if (selectionMode) togglePath(font.path) else selectedFont = font
                                        },
                                        onLongClick = { togglePath(font.path) }
                                    )
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        groupedFamilies.forEach { (family, entries) ->
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                FamilyHeader(
                                    family = family,
                                    count = entries.size,
                                    allSelected = selectedPaths.containsAll(entries.map { it.first.path }),
                                    onClick = { if (selectionMode) toggleFamily(entries) },
                                    onLongClick = { selectFamily(entries) }
                                )
                            }
                            gridItems(entries) { (font, variant) ->
                                FontGridTile(
                                    font = font,
                                    variantLabel = variant,
                                    isCurrent = selectedFont == font,
                                    isChecked = selectedPaths.contains(font.path),
                                    selectionMode = selectionMode,
                                    isFavorite = favorites.contains(font.path),
                                    typefaceCache = typefaceCache,
                                    onClick = {
                                        if (selectionMode) togglePath(font.path) else selectedFont = font
                                    },
                                    onLongClick = { togglePath(font.path) },
                                    onToggleFavorite = { toggleFavorite(font) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- Ventanas flotantes ----------
    if (showFolderPicker) {
        FolderPickerDialog(
            title = "Elegir carpeta de tipografías",
            initialFolder = folderPath?.let { File(it) },
            confirmLabel = "Usar esta carpeta",
            onDismiss = { showFolderPicker = false },
            onConfirm = { dir ->
                showFolderPicker = false
                selectedFont = null
                previewTypeface = null
                selectedPaths = emptySet()
                folderPath = dir.absolutePath
                onFolderSaved(dir.absolutePath)
            }
        )
    }

    if (showMovePicker) {
        val n = selectedPaths.size
        FolderPickerDialog(
            title = if (n == 1) "Mover 1 tipografía a…" else "Mover $n tipografías a…",
            initialFolder = folderPath?.let { File(it) },
            confirmLabel = "Mover aquí",
            onDismiss = { showMovePicker = false },
            onConfirm = { dir ->
                showMovePicker = false
                performMove(dir)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PanelChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterChipSimple(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FamilyHeader(
    family: String,
    count: Int,
    allSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Divider()
        Text(
            text = (if (allSelected) "✓ " else "") + family + "  ($count)",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FontGridTile(
    font: FontEntry,
    variantLabel: String,
    isCurrent: Boolean,
    isChecked: Boolean,
    selectionMode: Boolean,
    isFavorite: Boolean,
    typefaceCache: SnapshotStateMap<String, Typeface?>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val typeface = typefaceCache[font.path]
    val family = remember(typeface) { typeface?.let { FontFamily(it) } ?: FontFamily.Default }

    // Carga perezosa: solo se pide el typeface cuando el cuadro aparece en pantalla
    LaunchedEffect(font.path) { ensureTypeface(typefaceCache, font.path) }

    val container = when {
        isChecked -> MaterialTheme.colorScheme.secondaryContainer
        isCurrent -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier
            .padding(4.dp)
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Aa", fontSize = 26.sp, fontFamily = family)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    variantLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selectionMode) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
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
