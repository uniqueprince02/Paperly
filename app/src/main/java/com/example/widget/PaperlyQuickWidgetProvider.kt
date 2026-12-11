package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.PreferencesRepository
import com.example.model.AppSettings
import com.example.model.DocType
import com.example.service.DocumentPageCountService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PaperlyQuickWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        scope.launch {
            try {
                val snapshot = loadSnapshot(context.applicationContext)
                for (widgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    val views = buildRemoteViews(context, widgetId, options, snapshot)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                val snapshot = loadSnapshot(context.applicationContext)
                val views = buildRemoteViews(context, appWidgetId, newOptions, snapshot)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        PaperlyWidgetPrefs.deleteConfig(context, appWidgetIds)
    }

    private data class WidgetSnapshot(
        val recents: List<WidgetRecentDisplayItem>
    )

    private data class SlotViewIds(
        val containerId: Int,
        val iconId: Int,
        val labelId: Int
    )

    private suspend fun loadSnapshot(appContext: Context): WidgetSnapshot {
        val prefsRepo = PreferencesRepository(appContext)
        val settings = runCatching { prefsRepo.settingsFlow.first() }.getOrDefault(AppSettings())
        val rawRecents = runCatching { prefsRepo.recentFilesFlow.first() }.getOrDefault(emptyList())
        val lockedUris = mutableSetOf<String>()
        if (settings.hideProtectedPdfsInRecentsAndScreenshots) {
            for (item in rawRecents.take(6)) {
                if (item.docType != DocType.PDF || item.uriString.isBlank()) continue
                val parsedUri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                val filePath = if (parsedUri?.scheme == "file") parsedUri.path else null
                val state = runCatching {
                    DocumentPageCountService.resolvePageCount(
                        context = appContext,
                        docType = DocType.PDF,
                        filePath = filePath,
                        uriString = item.uriString
                    )
                }.getOrNull()
                if (state != null && (state.isLocked || state.isEncrypted)) {
                    lockedUris.add(item.uriString)
                }
            }
        }
        val projected = PaperlyWidgetActions.projectRecentItems(
            items = rawRecents,
            hideProtectedPdfs = settings.hideProtectedPdfsInRecentsAndScreenshots,
            lockedUriSet = lockedUris,
            maxItems = 2
        )
        return WidgetSnapshot(recents = projected)
    }

    private fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        options: Bundle,
        snapshot: WidgetSnapshot
    ): RemoteViews {
        val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        val config = PaperlyWidgetPrefs.loadConfig(context, appWidgetId)
        val plan = PaperlyWidgetActions.computeLayoutPlan(minWidthDp, minHeightDp, config)

        val views = RemoteViews(context.packageName, R.layout.widget_paperly_quick)

        val homePendingIntent = PaperlyWidgetActions.createPendingIntent(
            context = context,
            actionType = PaperlyWidgetActionType.OPEN_HOME
        )
        val openFilePendingIntent = PaperlyWidgetActions.createPendingIntent(
            context = context,
            actionType = PaperlyWidgetActionType.OPEN_FILE
        )
        val customizePendingIntent = createConfigurePendingIntent(context, appWidgetId)

        if (plan.showHeader) {
            views.setViewVisibility(R.id.widget_header_container, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.widget_header_home, homePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_btn_customize, customizePendingIntent)
            views.setOnClickPendingIntent(R.id.widget_btn_open_header, openFilePendingIntent)
            views.setViewVisibility(
                R.id.widget_btn_open_header,
                if (minWidthDp >= 210) View.VISIBLE else View.GONE
            )
        } else {
            views.setViewVisibility(R.id.widget_header_container, View.GONE)
        }

        val row1Slots = listOf(
            SlotViewIds(R.id.widget_slot_0, R.id.widget_slot_icon_0, R.id.widget_slot_label_0),
            SlotViewIds(R.id.widget_slot_1, R.id.widget_slot_icon_1, R.id.widget_slot_label_1),
            SlotViewIds(R.id.widget_slot_2, R.id.widget_slot_icon_2, R.id.widget_slot_label_2),
            SlotViewIds(R.id.widget_slot_3, R.id.widget_slot_icon_3, R.id.widget_slot_label_3)
        )
        val row2Slots = listOf(
            SlotViewIds(R.id.widget_slot_4, R.id.widget_slot_icon_4, R.id.widget_slot_label_4),
            SlotViewIds(R.id.widget_slot_5, R.id.widget_slot_icon_5, R.id.widget_slot_label_5),
            SlotViewIds(R.id.widget_slot_6, R.id.widget_slot_icon_6, R.id.widget_slot_label_6),
            SlotViewIds(R.id.widget_slot_7, R.id.widget_slot_icon_7, R.id.widget_slot_label_7)
        )

        val row1Actions = plan.effectiveShortcuts.take(plan.row1Count)
        val row2Actions = if (plan.row2Count > 0) {
            plan.effectiveShortcuts.drop(plan.row1Count).take(plan.row2Count)
        } else {
            emptyList()
        }

        bindSlotRow(
            context = context,
            views = views,
            slotIds = row1Slots,
            actions = row1Actions,
            accentFirstSlot = true,
            compactHeight = minHeightDp < 78
        )

        if (row2Actions.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_actions_row2, View.VISIBLE)
            bindSlotRow(
                context = context,
                views = views,
                slotIds = row2Slots,
                actions = row2Actions,
                accentFirstSlot = false,
                compactHeight = minHeightDp < 120
            )
        } else {
            views.setViewVisibility(R.id.widget_actions_row2, View.GONE)
        }

        if (plan.showRecents) {
            views.setViewVisibility(R.id.widget_recents_container, View.VISIBLE)
            val first = snapshot.recents.getOrNull(0)
            val second = snapshot.recents.getOrNull(1)

            if (first != null) {
                views.setViewVisibility(R.id.widget_recent_row_1, View.VISIBLE)
                views.setTextViewText(R.id.widget_recent_title_1, first.displayName)
                views.setTextViewText(R.id.widget_recent_badge_1, first.typeBadge)
                views.setOnClickPendingIntent(
                    R.id.widget_recent_row_1,
                    PaperlyWidgetActions.createPendingIntent(
                        context = context,
                        actionType = PaperlyWidgetActionType.OPEN_RECENT,
                        recentUri = first.uriString,
                        recentName = first.displayName,
                        slotIndex = 0
                    )
                )
            } else {
                views.setViewVisibility(R.id.widget_recent_row_1, View.GONE)
            }

            if (second != null) {
                views.setViewVisibility(R.id.widget_recent_row_2, View.VISIBLE)
                views.setTextViewText(R.id.widget_recent_title_2, second.displayName)
                views.setTextViewText(R.id.widget_recent_badge_2, second.typeBadge)
                views.setOnClickPendingIntent(
                    R.id.widget_recent_row_2,
                    PaperlyWidgetActions.createPendingIntent(
                        context = context,
                        actionType = PaperlyWidgetActionType.OPEN_RECENT,
                        recentUri = second.uriString,
                        recentName = second.displayName,
                        slotIndex = 1
                    )
                )
            } else {
                views.setViewVisibility(R.id.widget_recent_row_2, View.GONE)
            }

            if (first == null && second == null) {
                views.setViewVisibility(R.id.widget_recent_empty, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.widget_recent_empty, openFilePendingIntent)
            } else {
                views.setViewVisibility(R.id.widget_recent_empty, View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.widget_recents_container, View.GONE)
        }

        return views
    }

    private fun bindSlotRow(
        context: Context,
        views: RemoteViews,
        slotIds: List<SlotViewIds>,
        actions: List<PaperlyWidgetActionType>,
        accentFirstSlot: Boolean,
        compactHeight: Boolean
    ) {
        val accentTextColor = ContextCompat.getColor(context, R.color.paperly_widget_on_accent_container)
        val normalTextColor = ContextCompat.getColor(context, R.color.paperly_widget_text_primary)
        val accentIconColor = ContextCompat.getColor(context, R.color.paperly_widget_accent)

        slotIds.forEachIndexed { index, ids ->
            val action = actions.getOrNull(index)
            if (action == null) {
                views.setViewVisibility(ids.containerId, View.GONE)
            } else {
                views.setViewVisibility(ids.containerId, View.VISIBLE)
                val isAccent = accentFirstSlot && index == 0
                views.setInt(
                    ids.containerId,
                    "setBackgroundResource",
                    if (isAccent) R.drawable.bg_widget_tile_accent else R.drawable.bg_widget_tile
                )
                views.setImageViewResource(ids.iconId, iconForAction(action))
                views.setInt(
                    ids.iconId,
                    "setColorFilter",
                    if (isAccent) accentTextColor else accentIconColor
                )
                views.setTextViewText(ids.labelId, action.shortLabel)
                views.setTextColor(ids.labelId, if (isAccent) accentTextColor else normalTextColor)
                views.setViewVisibility(ids.labelId, if (compactHeight) View.GONE else View.VISIBLE)
                views.setContentDescription(ids.containerId, action.fullTitle)
                views.setOnClickPendingIntent(
                    ids.containerId,
                    PaperlyWidgetActions.createPendingIntent(
                        context = context,
                        actionType = action
                    )
                )
            }
        }
    }

    private fun createConfigurePendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, PaperlyWidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            data = Uri.parse("paperly://widget/config/$appWidgetId")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            4900 + (appWidgetId % 500),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @DrawableRes
        fun iconForAction(action: PaperlyWidgetActionType): Int = when (action) {
            PaperlyWidgetActionType.OPEN_FILE,
            PaperlyWidgetActionType.OPEN_HOME -> R.drawable.ic_widget_open
            PaperlyWidgetActionType.SCAN -> R.drawable.ic_widget_scan
            PaperlyWidgetActionType.PAGE_COMPOSER -> R.drawable.ic_widget_composer
            PaperlyWidgetActionType.NEW_SLIDES -> R.drawable.ic_widget_slides
            PaperlyWidgetActionType.NEW_DOC -> R.drawable.ic_widget_doc
            PaperlyWidgetActionType.MERGE -> R.drawable.ic_widget_merge
            PaperlyWidgetActionType.IMAGES_TO_PDF -> R.drawable.ic_widget_images_pdf
            PaperlyWidgetActionType.UNLOCK_PDF -> R.drawable.ic_widget_unlock
            PaperlyWidgetActionType.TOOLS,
            PaperlyWidgetActionType.OPEN_RECENT -> R.drawable.ic_widget_tools
        }

        fun requestWidgetUpdate(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext) ?: return
                val component = ComponentName(appContext, PaperlyQuickWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val updateIntent = Intent(appContext, PaperlyQuickWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(updateIntent)
            }
        }
    }
}
