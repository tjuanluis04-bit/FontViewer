package com.fontpreview.app

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences

    // Se incrementa cada vez que la app vuelve al frente (por ejemplo, tras conceder el permiso en Ajustes)
    private val resumeTick = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("font_viewer_prefs", Context.MODE_PRIVATE)
        migrateLegacyPrefs()

        // Valor inicial del modo oscuro: si el usuario ya lo eligió antes, se respeta;
        // si es la primera vez, se toma del sistema como punto de partida.
        val nightFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val systemIsDark = nightFlags == Configuration.UI_MODE_NIGHT_YES
        val initialDarkMode = prefs.getBoolean("dark_mode", systemIsDark)

        setContent {
            var darkMode by remember { mutableStateOf(initialDarkMode) }
            var includeSubfolders by remember {
                mutableStateOf(prefs.getBoolean("include_subfolders", false))
            }
            val colorScheme = if (darkMode) darkColorScheme() else lightColorScheme()

            MaterialTheme(colorScheme = colorScheme) {
                FontViewerScreen(
                    savedFolderPath = prefs.getString("folder_path", null),
                    onFolderSaved = { path ->
                        prefs.edit().putString("folder_path", path).apply()
                    },
                    savedFavorites = prefs.getStringSet("favorites_paths", emptySet()) ?: emptySet(),
                    onFavoritesSaved = { favs ->
                        prefs.edit().putStringSet("favorites_paths", favs).apply()
                    },
                    darkMode = darkMode,
                    onDarkModeChanged = { value ->
                        darkMode = value
                        prefs.edit().putBoolean("dark_mode", value).apply()
                    },
                    includeSubfolders = includeSubfolders,
                    onIncludeSubfoldersChanged = { value ->
                        includeSubfolders = value
                        prefs.edit().putBoolean("include_subfolders", value).apply()
                    },
                    resumeTick = resumeTick.value
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = resumeTick.value + 1
    }

    /** Convierte la carpeta y los favoritos guardados por versiones anteriores (URI) a rutas de archivo. */
    private fun migrateLegacyPrefs() {
        if (!prefs.contains("folder_path")) {
            val oldFolder = prefs.getString("folder_uri", null)
            val newFolder = oldFolder?.let { legacyUriToPath(it) }
            if (newFolder != null) {
                prefs.edit().putString("folder_path", newFolder).apply()
            }
        }
        if (!prefs.contains("favorites_paths")) {
            val oldFavs = prefs.getStringSet("favorites", emptySet()) ?: emptySet()
            val newFavs = oldFavs.mapNotNull { legacyUriToPath(it) }.toSet()
            if (newFavs.isNotEmpty()) {
                prefs.edit().putStringSet("favorites_paths", newFavs).apply()
            }
        }
    }
}
