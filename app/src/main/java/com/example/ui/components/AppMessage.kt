package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class MessageType {
    TOGGLE,
    INFO,
    ERROR,
    ACTION
}

data class AppMessageEntry(
    val id: Long,
    val type: MessageType,
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

open class AppMessageController(
    private var scope: CoroutineScope
) {
    companion object {
        const val INFO_VISIBLE_DURATION_MS = 300L
        const val INFO_FADE_OUT_DURATION_MS = 100L
        const val ERROR_DURATION_MS = 4000L
        const val ACTION_DURATION_MS = 4500L
    }

    private val _current = MutableStateFlow<AppMessageEntry?>(null)
    val current: StateFlow<AppMessageEntry?> = _current.asStateFlow()

    private var nextId = 1L
    private var dismissJob: Job? = null

    fun show(
        type: MessageType,
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        if (type == MessageType.TOGGLE) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        dismissJob?.cancel()
        val entryId = nextId++
        _current.value = AppMessageEntry(
            id = entryId,
            type = type,
            text = trimmed,
            actionLabel = actionLabel,
            onAction = onAction
        )

        val timeoutMs = when (type) {
            MessageType.TOGGLE -> return
            MessageType.INFO -> INFO_VISIBLE_DURATION_MS
            MessageType.ERROR -> ERROR_DURATION_MS
            MessageType.ACTION -> ACTION_DURATION_MS
        }

        dismissJob = scope.launch {
            delay(timeoutMs)
            if (_current.value?.id == entryId) {
                _current.value = null
            }
        }
    }

    fun dismiss() {
        dismissJob?.cancel()
        dismissJob = null
        _current.value = null
    }

    fun triggerAction() {
        val entry = _current.value ?: return
        val callback = entry.onAction
        dismiss()
        callback?.invoke()
    }
}

object AppMessage : AppMessageController(
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
)

@Composable
fun AppMessageHost(
    bottomClearance: Dp,
    controller: AppMessageController = AppMessage,
    modifier: Modifier = Modifier
) {
    val entry by controller.current.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottomClearance),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = entry != null,
            enter = fadeIn(animationSpec = tween(durationMillis = 120)),
            exit = fadeOut(
                animationSpec = tween(
                    durationMillis = AppMessageController.INFO_FADE_OUT_DURATION_MS.toInt()
                )
            )
        ) {
            val item = entry ?: return@AnimatedVisibility
            val isError = item.type == MessageType.ERROR
            val containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.inverseSurface
            }
            val contentColor = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.inverseOnSurface
            }
            val actionColor = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.inversePrimary
            }

            Surface(
                color = containerColor,
                contentColor = contentColor,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp,
                border = if (isError) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                } else {
                    null
                },
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .testTag("app_message_banner")
            ) {
                Row(
                    modifier = Modifier.padding(
                        start = 14.dp,
                        end = if (item.actionLabel != null) 6.dp else 14.dp,
                        top = 10.dp,
                        bottom = 10.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isError) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    } else if (item.type == MessageType.INFO) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!item.actionLabel.isNullOrBlank()) {
                        TextButton(
                            onClick = { controller.triggerAction() },
                            modifier = Modifier.testTag("app_message_action_button")
                        ) {
                            Text(
                                text = item.actionLabel,
                                color = actionColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
