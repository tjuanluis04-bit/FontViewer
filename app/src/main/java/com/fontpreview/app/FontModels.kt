package com.fontpreview.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Una tipografía en el almacenamiento, identificada por su ruta absoluta. */
data class FontEntry(val path: String) {
    val name: String get() = path.substringAfterLast('/')
}

data class ParsedFontName(val family: String, val variant: String)

// Palabras de peso/estilo típicas en nombres de archivos de fuentes
private val STYLE_WORDS = listOf(
    "extralight", "ultralight", "semibold", "demibold", "extrabold", "ultrabold",
    "thin", "light", "regular", "normal", "medium", "bold", "black", "heavy",
    "italic", "oblique"
)

/** Separa el nombre de archivo en familia + variante (ej: "Archivo-BoldItalic" -> "Archivo" / "Bold Italic"). */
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

fun isFontFile(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".ttf") || lower.endsWith(".otf")
}

/** Raíz del almacenamiento interno (normalmente /storage/emulated/0). */
fun storageRoot(): File = Environment.getExternalStorageDirectory()

/** ¿La app puede leer y escribir en el almacenamiento? */
fun hasStorageAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

/** Busca archivos .ttf / .otf en una carpeta (y opcionalmente en sus subcarpetas). */
fun scanFonts(folder: File, recursive: Boolean): List<FontEntry> {
    val result = mutableListOf<FontEntry>()
    fun walk(dir: File) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (child.isDirectory) {
                if (recursive) walk(child)
            } else if (isFontFile(child.name)) {
                result.add(FontEntry(child.absolutePath))
            }
        }
    }
    walk(folder)
    return result.sortedBy { it.name.lowercase() }
}

fun loadTypeface(path: String): Typeface? {
    return try {
        Typeface.createFromFile(path)
    } catch (e: Exception) {
        null
    }
}

/** Carga el typeface en el caché compartido si todavía no está. */
suspend fun ensureTypeface(cache: SnapshotStateMap<String, Typeface?>, path: String) {
    if (cache.containsKey(path)) return
    val tf = withContext(Dispatchers.IO) { loadTypeface(path) }
    cache[path] = tf
}

/** Resultado de mover un grupo de tipografías. */
data class MoveOutcome(
    val moved: Map<String, String>, // ruta anterior -> ruta nueva
    val alreadyThere: Int,
    val nameConflicts: Int,
    val failed: Int
)

/** Mueve las tipografías a la carpeta destino. Debe llamarse fuera del hilo principal. */
fun moveFonts(paths: List<String>, destDir: File): MoveOutcome {
    val moved = LinkedHashMap<String, String>()
    var alreadyThere = 0
    var conflicts = 0
    var failed = 0

    if (!destDir.isDirectory && !destDir.mkdirs()) {
        return MoveOutcome(moved, 0, 0, paths.size)
    }

    for (p in paths) {
        val src = File(p)
        val target = File(destDir, src.name)
        if (!src.exists()) {
            failed++
            continue
        }
        if (src.absolutePath == target.absolutePath) {
            alreadyThere++
            continue
        }
        if (target.exists()) {
            conflicts++
            continue
        }
        val ok = try {
            if (src.renameTo(target)) {
                true
            } else {
                // Respaldo: copiar y luego borrar el original
                src.copyTo(target, overwrite = false)
                if (src.delete()) {
                    true
                } else {
                    target.delete()
                    false
                }
            }
        } catch (e: Exception) {
            target.delete()
            false
        }
        if (ok) moved[p] = target.absolutePath else failed++
    }
    return MoveOutcome(moved, alreadyThere, conflicts, failed)
}

/**
 * Convierte un valor guardado por versiones anteriores (URI de content://) a una ruta de archivo.
 * Si ya es una ruta, la devuelve igual. Devuelve null si no se puede convertir.
 */
fun legacyUriToPath(value: String): String? {
    if (!value.startsWith("content://")) return value
    val segments = Uri.parse(value).pathSegments
    val idx = segments.indexOf("document").takeIf { it >= 0 } ?: segments.indexOf("tree")
    if (idx < 0 || idx + 1 >= segments.size) return null
    val docId = segments[idx + 1]
    val parts = docId.split(":", limit = 2)
    if (parts.size < 2 || parts[0] != "primary") return null
    return File(Environment.getExternalStorageDirectory(), parts[1]).absolutePath
}
