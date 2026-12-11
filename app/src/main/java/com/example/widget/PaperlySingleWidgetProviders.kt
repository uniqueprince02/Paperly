package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.R

abstract class BaseSinglePaperlyWidgetProvider(
    private val actionType: PaperlyWidgetActionType
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(widgetId)
            appWidgetManager.updateAppWidget(widgetId, buildViews(context, options))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        appWidgetManager.updateAppWidget(appWidgetId, buildViews(context, newOptions))
    }

    private fun buildViews(context: Context, options: Bundle): RemoteViews {
        val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 64)
        val mode = PaperlyWidgetActions.resolveSingleWidgetMode(minWidthDp, minHeightDp)

        val layoutRes = when (mode) {
            SingleWidgetDisplayMode.TILE_1X1 -> R.layout.widget_single_tile
            SingleWidgetDisplayMode.WIDE_PILL -> R.layout.widget_single_pill
            SingleWidgetDisplayMode.HERO_CARD -> R.layout.widget_single_hero
        }

        val views = RemoteViews(context.packageName, layoutRes)
        val iconColor = ContextCompat.getColor(context, R.color.paperly_widget_on_accent_container)
        views.setImageViewResource(
            R.id.widget_single_icon,
            PaperlyQuickWidgetProvider.iconForAction(actionType)
        )
        views.setInt(R.id.widget_single_icon, "setColorFilter", iconColor)

        val title = if (mode == SingleWidgetDisplayMode.TILE_1X1) {
            actionType.shortLabel
        } else {
            actionType.fullTitle
        }
        views.setTextViewText(R.id.widget_single_title, title)
        if (mode != SingleWidgetDisplayMode.TILE_1X1) {
            views.setTextViewText(R.id.widget_single_subtitle, actionType.subtitle)
        }
        views.setContentDescription(R.id.widget_single_root, actionType.fullTitle)
        views.setOnClickPendingIntent(
            R.id.widget_single_root,
            PaperlyWidgetActions.createPendingIntent(
                context = context,
                actionType = actionType
            )
        )
        return views
    }
}

class ScanWidgetProvider : BaseSinglePaperlyWidgetProvider(PaperlyWidgetActionType.SCAN)

class PageComposerWidgetProvider : BaseSinglePaperlyWidgetProvider(PaperlyWidgetActionType.PAGE_COMPOSER)

class SlidesWidgetProvider : BaseSinglePaperlyWidgetProvider(PaperlyWidgetActionType.NEW_SLIDES)

class OpenFileWidgetProvider : BaseSinglePaperlyWidgetProvider(PaperlyWidgetActionType.OPEN_FILE)

class MergePdfWidgetProvider : BaseSinglePaperlyWidgetProvider(PaperlyWidgetActionType.MERGE)
