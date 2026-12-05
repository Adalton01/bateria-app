package br.com.adalton.aviso.bateria

import android.content.Context
import android.os.Build
import android.view.View
import android.view.Window
import androidx.core.content.ContextCompat

enum class AppPalette(
    val key: String,
    val titleResource: Int,
    val themeResource: Int,
    private val previewColorResources: IntArray
) {
    GRAPHITE_BLUE(
        "graphite_blue",
        R.string.palette_graphite_blue,
        R.style.Theme_AvisoDeBateria_GraphiteBlue,
        intArrayOf(
            R.color.palette_graphite_background,
            R.color.palette_graphite_surface,
            R.color.palette_graphite_primary,
            R.color.palette_graphite_text
        )
    ),
    FOREST(
        "forest",
        R.string.palette_forest,
        R.style.Theme_AvisoDeBateria_Forest,
        intArrayOf(
            R.color.palette_forest_background,
            R.color.palette_forest_surface,
            R.color.palette_forest_primary,
            R.color.palette_forest_text
        )
    ),
    OCEAN(
        "ocean",
        R.string.palette_ocean,
        R.style.Theme_AvisoDeBateria_Ocean,
        intArrayOf(
            R.color.palette_ocean_background,
            R.color.palette_ocean_surface,
            R.color.palette_ocean_primary,
            R.color.palette_ocean_text
        )
    ),
    PURPLE(
        "purple",
        R.string.palette_purple,
        R.style.Theme_AvisoDeBateria_Purple,
        intArrayOf(
            R.color.palette_purple_background,
            R.color.palette_purple_surface,
            R.color.palette_purple_primary,
            R.color.palette_purple_text
        )
    ),
    AMBER(
        "amber",
        R.string.palette_amber,
        R.style.Theme_AvisoDeBateria_Amber,
        intArrayOf(
            R.color.palette_amber_background,
            R.color.palette_amber_surface,
            R.color.palette_amber_primary,
            R.color.palette_amber_text
        )
    ),
    LIGHT(
        "light",
        R.string.palette_light,
        R.style.Theme_AvisoDeBateria_Light,
        intArrayOf(
            R.color.palette_light_background,
            R.color.palette_light_surface,
            R.color.palette_light_primary,
            R.color.palette_light_text
        )
    );

    fun previewColors(context: Context): IntArray =
        previewColorResources.map { ContextCompat.getColor(context, it) }.toIntArray()

    fun primaryColor(context: Context): Int =
        ContextCompat.getColor(context, previewColorResources[2])

    companion object {
        fun fromKey(key: String?): AppPalette =
            entries.firstOrNull { it.key == key } ?: GRAPHITE_BLUE
    }
}

class ThemePreferences(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun selectedPalette(): AppPalette =
        AppPalette.fromKey(preferences.getString(KEY_SELECTED_PALETTE, null))

    fun savePalette(palette: AppPalette) {
        check(preferences.edit().putString(KEY_SELECTED_PALETTE, palette.key).commit()) {
            "Não foi possível salvar a paleta selecionada."
        }
    }

    companion object {
        private const val PREFERENCES_NAME = "visual_preferences"
        private const val KEY_SELECTED_PALETTE = "selected_palette"
    }
}

internal fun applyPaletteSystemBars(window: Window, palette: AppPalette) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val decorView = window.decorView
    val lightNavigationBarFlag = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    val currentFlags = decorView.systemUiVisibility
    decorView.systemUiVisibility = if (palette == AppPalette.LIGHT) {
        currentFlags or lightNavigationBarFlag
    } else {
        currentFlags and lightNavigationBarFlag.inv()
    }
}
