package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BurntOrange

private data class OnboardingTourStep(
    val stepTitle: String,
    val headline: String,
    val description: String,
    val highlights: List<String>,
    val icon: ImageVector
)

private val TOUR_STEPS = listOf(
    OnboardingTourStep(
        stepTitle = "Step 1 of 4",
        headline = "All Your Documents in One Place",
        description = "Browse, search, and edit PDF, Word (DOCX), Excel (XLSX/CSV), PowerPoint (PPT/PPTX), and Text/Code files stored on your device.",
        highlights = listOf(
            "Switch between List and Grid views on Home",
            "Star favourites & hold any file to share or delete"
        ),
        icon = Icons.Default.FolderOpen
    ),
    OnboardingTourStep(
        stepTitle = "Step 2 of 4",
        headline = "Pro Document Scanner",
        description = "Tap the centered Scan button anytime to digitize receipts, notes, and IDs with automatic edge detection and perspective crop.",
        highlights = listOf(
            "Multi-page scanning with Smart & B&W filters",
            "Live edge detection directly on your device"
        ),
        icon = Icons.Default.DocumentScanner
    ),
    OnboardingTourStep(
        stepTitle = "Step 3 of 4",
        headline = "Page Composer & Pin Quick Tools",
        description = "Design custom A4 collages with drag snapping, rotate, crop, and borders—or hold any tool in Tools to pin it to Home.",
        highlights = listOf(
            "Hold any Quick Tool to pin for 1-tap fast access",
            "Convert PDF ↔ Word / Excel / PPT/PPTX offline"
        ),
        icon = Icons.Default.GridView
    ),
    OnboardingTourStep(
        stepTitle = "Step 4 of 4",
        headline = "100% On-Device Privacy",
        description = "Everything stays on your phone—no cloud uploads, no accounts required, with adaptive Material You & Liquid Glass themes.",
        highlights = listOf(
            "Zero server uploads for any file or scan",
            "Check GitHub Releases directly from Settings"
        ),
        icon = Icons.Outlined.Shield
    )
)

@Composable
fun OnboardingTourDialog(
    isDark: Boolean,
    reduceTransparency: Boolean,
    onSkip: () -> Unit,
    onFinish: () -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = TOUR_STEPS[stepIndex]
    val isLast = stepIndex == TOUR_STEPS.lastIndex

    Dialog(
        onDismissRequest = onSkip,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val cardShape = RoundedCornerShape(28.dp)
        val frostedFill = if (reduceTransparency) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else if (isDark) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        }
        val borderBrush = if (isDark) {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.96f), BurntOrange.copy(alpha = 0.22f))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(frostedFill)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.14f else 0.08f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(1.2.dp, borderBrush, cardShape)
                    .padding(22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header row: Step pill + Skip button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = BurntOrange.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = step.stepTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = BurntOrange,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("onboarding_skip_button")
                        ) {
                            Text(
                                text = "Skip",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Animated step content
                    AnimatedContent(
                        targetState = stepIndex,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tourStepContent"
                    ) { idx ->
                        val active = TOUR_STEPS[idx]
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(BurntOrange.copy(alpha = 0.15f))
                                    .border(1.5.dp, BurntOrange.copy(alpha = 0.45f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = active.icon,
                                    contentDescription = null,
                                    tint = BurntOrange,
                                    modifier = Modifier.size(36.dp)
                                )
                            }

                            Text(
                                text = active.headline,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = active.description,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isDark) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
                                        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                active.highlights.forEach { bullet ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = BurntOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = bullet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Progress indicator pills
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TOUR_STEPS.indices.forEach { i ->
                            val selected = i == stepIndex
                            val dotWidth by animateDpAsState(
                                targetValue = if (selected) 24.dp else 8.dp,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "dotW"
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (selected) BurntOrange else MaterialTheme.colorScheme.outlineVariant,
                                label = "dotColor"
                            )
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(dotWidth)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }

                    // Bottom action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (stepIndex > 0) {
                            OutlinedButton(
                                onClick = { stepIndex -= 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Text("Back")
                            }
                        }
                        Button(
                            onClick = {
                                if (isLast) onFinish() else stepIndex += 1
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurntOrange,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .minimumInteractiveComponentSize()
                                .testTag("onboarding_next_button")
                        ) {
                            Text(if (isLast) "Get Started" else "Next")
                            if (!isLast) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
