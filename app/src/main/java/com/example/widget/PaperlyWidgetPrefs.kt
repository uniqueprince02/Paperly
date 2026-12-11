package com.example.widget

import android.content.Context

object PaperlyWidgetPrefs {

    private const val PREFS_NAME = "paperly_widget_configs"
    private const val KEY_SHORTCUTS_PREFIX = "shortcuts_"
    private const val KEY_HEADER_PREFIX = "header_"
    private const val KEY_RECENTS_PREFIX = "recents_"
    private const val KEY_STYLE_PREFIX = "style_"

    fun loadConfig(context: Context, appWidgetId: Int): WidgetCustomConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawShortcuts = prefs.getString("$KEY_SHORTCUTS_PREFIX$appWidgetId", null)
        val parsedShortcuts = if (rawShortcuts.isNullOrBlank()) {
            WidgetCustomConfig.DEFAULT_SHORTCUTS
        } else {
            rawShortcuts.split(",")
                .mapNotNull { PaperlyWidgetActionType.fromWireValue(it) }
                .ifEmpty { WidgetCustomConfig.DEFAULT_SHORTCUTS }
        }
        val showHeader = prefs.getBoolean("$KEY_HEADER_PREFIX$appWidgetId", true)
        val showRecents = prefs.getBoolean("$KEY_RECENTS_PREFIX$appWidgetId", true)
        val style = WidgetLayoutStyle.fromWireValue(
            prefs.getString("$KEY_STYLE_PREFIX$appWidgetId", null)
        )
        return WidgetCustomConfig(
            shortcuts = parsedShortcuts,
            showHeader = showHeader,
            showRecents = showRecents,
            layoutStyle = style
        ).sanitized()
    }

    fun saveConfig(context: Context, appWidgetId: Int, config: WidgetCustomConfig) {
        val clean = config.sanitized()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(
                "$KEY_SHORTCUTS_PREFIX$appWidgetId",
                clean.shortcuts.joinToString(",") { it.wireValue }
            )
            .putBoolean("$KEY_HEADER_PREFIX$appWidgetId", clean.showHeader)
            .putBoolean("$KEY_RECENTS_PREFIX$appWidgetId", clean.showRecents)
            .putString("$KEY_STYLE_PREFIX$appWidgetId", clean.layoutStyle.wireValue)
            .apply()
    }

    fun deleteConfig(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (id in appWidgetIds) {
            editor.remove("$KEY_SHORTCUTS_PREFIX$id")
            editor.remove("$KEY_HEADER_PREFIX$id")
            editor.remove("$KEY_RECENTS_PREFIX$id")
            editor.remove("$KEY_STYLE_PREFIX$id")
        }
        editor.apply()
    }
}
