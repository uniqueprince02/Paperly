package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.example.service.AppUpdaterInstaller
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.BurntOrangeLight
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.InkMuted
import com.example.ui.theme.NotoSansKannadaFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.PaperCream
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.WarmMutedInk
import com.example.ui.theme.WarmWhiteInk
import com.example.util.BrandConstants
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class OrbitFileBadgeSpec(
    val label: String,
    val accent: Color,
    val icon: ImageVector,
    val baseAngleDeg: Float,
    val radiusFactor: Float,
    val bobSpeed: Float,
    val delayMs: Int
)

private val ORBIT_BADGES = listOf(
    OrbitFileBadgeSpec("XLS", BrandConstants.BadgeXlsGreen, Icons.Default.TableChart, baseAngleDeg = -142f, radiusFactor = 1.0f, bobSpeed = 1.0f, delayMs = 500),
    OrbitFileBadgeSpec("PDF", BrandConstants.BadgePdfOrange, Icons.Default.PictureAsPdf, baseAngleDeg = -34f, radiusFactor = 1.04f, bobSpeed = 1.25f, delayMs = 600),
    OrbitFileBadgeSpec("PPT", BrandConstants.BadgePptRed, Icons.Default.Slideshow, baseAngleDeg = 32f, radiusFactor = 1.02f, bobSpeed = 0.9f, delayMs = 700),
    OrbitFileBadgeSpec("DOC", BrandConstants.BadgeDocBlue, Icons.Default.Description, baseAngleDeg = 148f, radiusFactor = 0.98f, bobSpeed = 1.15f, delayMs = 800)
)

/**
 * Standalone animated Paperly launch splash screen.
 * Uses GPU-friendly transform & opacity animations (60fps) and Canvas vector shapes.
 * Respects reduceMotion, supports tap-to-skip after 1 second, and caps display at 4 seconds.
 */
@Composable
fun PaperlySplashScreen(
    isAppReady: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    onStartExit: () -> Unit = {},
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnStartExit by rememberUpdatedState(onStartExit)
    val latestOnFinished by rememberUpdatedState(onFinished)
    val latestIsAppReady by rememberUpdatedState(isAppReady)

    var elapsedMs by remember { mutableLongStateOf(0L) }
    var skipRequested by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }

    // Choreographed animatables (GPU-only properties: scale, alpha, translation)
    // Outer backdrop is always 100% full-screen & opaque on Frame 1 so Home never flashes underneath.
    val revealProgress = remember { Animatable(if (reduceMotion) 1f else 0.55f) }
    val blueprintAlpha = remember { Animatable(if (reduceMotion) 0.7f else 0f) }
    val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.92f) }
    val logoAlpha = remember { Animatable(1f) }
    val glowAlpha = remember { Animatable(if (reduceMotion) 0.55f else 0.25f) }
    val titleAlpha = remember { Animatable(if (reduceMotion) 0f else 0f) }
    val titleOffsetY = remember { Animatable(if (reduceMotion) 0f else 22f) }
    val footerAlpha = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val badgeAlphas = remember { List(ORBIT_BADGES.size) { Animatable(0f) } }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            revealProgress.snapTo(1f)
            blueprintAlpha.snapTo(0.65f)
            logoScale.snapTo(1f)
            logoAlpha.snapTo(1f)
            glowAlpha.snapTo(0.55f)
            titleOffsetY.snapTo(0f)
            launch { titleAlpha.animateTo(1f, tween(240)) }
            launch { footerAlpha.animateTo(1f, tween(240, delayMillis = 60)) }
        } else {
            // a) Subtle rounded reveal layer expanding from center inside the opaque backdrop (~380ms)
            launch {
                revealProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                )
            }
            // b) Blueprint background fade in
            launch {
                delay(120L)
                blueprintAlpha.animateTo(1f, tween(durationMillis = 440, easing = FastOutSlowInEasing))
            }
            // c) Logo settles in from launch card scale with soft bounce + warm radial glow
            launch {
                launch { glowAlpha.animateTo(1f, tween(durationMillis = 480)) }
                logoScale.animateTo(
                    targetValue = 1.06f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
                logoScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            // d) Staggered fade-in for the 4 orbiting file-type badges
            badgeAlphas.forEachIndexed { index, anim ->
                launch {
                    delay((260 + index * 90).toLong())
                    anim.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
                }
            }
            // e) App name & tagline fade + slide up
            launch {
                delay(420L)
                launch { titleAlpha.animateTo(1f, tween(durationMillis = 360)) }
                titleOffsetY.animateTo(0f, tween(durationMillis = 400, easing = FastOutSlowInEasing))
            }
            // f) Footer fade in after logo & title
            launch {
                delay(560L)
                footerAlpha.animateTo(1f, tween(durationMillis = 380))
            }
        }
    }

    // Main timeline controller: 1.8s minimum so animation is appreciated, tap-to-skip after 1s, max cap 4s
    LaunchedEffect(reduceMotion) {
        val minDisplayMs = if (reduceMotion) 1200L else 1850L
        val maxCapMs = 4000L
        val start = System.currentTimeMillis()
        while (true) {
            val now = System.currentTimeMillis()
            elapsedMs = now - start
            val canSkipNow = skipRequested && elapsedMs >= 1000L && latestIsAppReady
            val readyAndShownMin = latestIsAppReady && elapsedMs >= minDisplayMs
            val reachedHardCap = elapsedMs >= maxCapMs

            if (canSkipNow || readyAndShownMin || reachedHardCap) {
                exiting = true
                break
            }
            delay(32L)
        }
    }

    LaunchedEffect(exiting) {
        if (exiting) {
            // Mount Home underneath while splash is still 100% opaque, wait ~3 frames, then cross-fade smoothly
            latestOnStartExit()
            delay(48L)
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            )
            latestOnFinished()
        }
    }

    // Continuous GPU-friendly infinite motion drivers (disabled when reduceMotion = true)
    val infiniteTransition = rememberInfiniteTransition(label = "splashAmbient")
    val orbitAngle by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbitAngle"
        )
    }
    val bobPhase by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bobPhase"
        )
    }
    val pulseFraction by if (reduceMotion) {
        remember { mutableStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ringPulse"
        )
    }
    val progressGlide by if (reduceMotion) {
        remember { mutableStateOf(0.5f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "progressGlide"
        )
    }

    val bgColor = if (isDark) ObsidianBackground else PaperCream
    val onBgColor = if (isDark) WarmWhiteInk else InkCharcoal
    val mutedColor = if (isDark) WarmMutedInk else InkMuted
    val lineTint = if (isDark) Color.White else BurntOrange
    val canTapToSkip = elapsedMs >= 1000L

    val rootExitAlpha = 1f - exitProgress.value
    val contentExitScale = 1f + exitProgress.value * 0.04f

    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = rootExitAlpha }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = canTapToSkip
            ) {
                skipRequested = true
            }
            .semantics { contentDescription = "Paperly loading splash screen" }
            .testTag("splash_screen_container")
    ) {
        // a) Soft inner rounded window reveal expanding cleanly inside the full-screen opaque backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val reveal = revealProgress.value.coerceIn(0.5f, 1f)
                    scaleX = reveal
                    scaleY = reveal
                    alpha = reveal
                }
                .clip(RoundedCornerShape(((1f - revealProgress.value) * 44f).coerceAtLeast(0f).dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            BurntOrange.copy(alpha = if (isDark) 0.08f else 0.045f),
                            Color.Transparent
                        )
                    )
                )
        )

        // b) Faint blueprint-style Canvas decoration (grid + concentric circles + floating dots)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = blueprintAlpha.value }
        ) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.43f
            val gridStep = 36.dp.toPx()

            val gridColor = lineTint.copy(alpha = if (isDark) 0.045f else 0.055f)
            var x = 0f
            while (x <= w) {
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
                x += gridStep
            }
            var y = 0f
            while (y <= h) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
                y += gridStep
            }

            // Concentric technical blueprint circles around center logo
            val ringColor = BurntOrange.copy(alpha = if (isDark) 0.14f else 0.11f)
            listOf(92.dp.toPx(), 138.dp.toPx(), 196.dp.toPx()).forEachIndexed { idx, rad ->
                drawCircle(
                    color = ringColor.copy(alpha = ringColor.alpha * (1f - idx * 0.22f)),
                    radius = rad,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            // Subtle floating ambient dots
            val dotColor = if (isDark) BurntOrangeLight else BurntOrange
            val drift1 = if (reduceMotion) 0f else sin(bobPhase) * 8.dp.toPx()
            val drift2 = if (reduceMotion) 0f else cos(bobPhase * 0.8f) * 10.dp.toPx()
            drawCircle(
                color = dotColor.copy(alpha = 0.18f),
                radius = 4.dp.toPx(),
                center = Offset(cx - 122.dp.toPx(), cy - 92.dp.toPx() + drift1)
            )
            drawCircle(
                color = dotColor.copy(alpha = 0.14f),
                radius = 3.dp.toPx(),
                center = Offset(cx + 128.dp.toPx(), cy - 58.dp.toPx() - drift2)
            )
            drawCircle(
                color = dotColor.copy(alpha = 0.16f),
                radius = 3.5.dp.toPx(),
                center = Offset(cx + 96.dp.toPx(), cy + 122.dp.toPx() + drift1 * 0.7f)
            )
        }

        // Main center hero area (Logo + Glow + Pulsing Ring + Orbiting File Badges + Wordmark)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .graphicsLayer {
                    scaleX = contentExitScale
                    scaleY = contentExitScale
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 86.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BoxWithConstraints(
                    modifier = Modifier.size(260.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val orbitRadiusPx = with(density) { 104.dp.toPx() }

                    // Faint burnt-orange radial glow behind logo
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .graphicsLayer { alpha = glowAlpha.value }
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        BurntOrange.copy(alpha = if (isDark) 0.34f else 0.24f),
                                        BurntOrange.copy(alpha = 0.06f),
                                        Color.Transparent
                                    )
                                ),
                                shape = CircleShape
                            )
                    )

                    // Pulsing radar ring around the logo (GPU scale + alpha)
                    if (!reduceMotion) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .graphicsLayer {
                                    val s = 1f + pulseFraction * 0.78f
                                    scaleX = s
                                    scaleY = s
                                    alpha = (1f - pulseFraction) * 0.35f * logoAlpha.value
                                }
                                .clip(CircleShape)
                                .background(Color.Transparent)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = BurntOrange,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                    }

                    // d) Orbiting file-type badges (XLS, PDF, PPT, DOC)
                    if (!reduceMotion) {
                        ORBIT_BADGES.forEachIndexed { idx, spec ->
                            val angleRad = ((spec.baseAngleDeg + orbitAngle * 0.32f) * PI / 180.0).toFloat()
                            val r = orbitRadiusPx * spec.radiusFactor
                            val tx = cos(angleRad) * r
                            val ty = sin(angleRad) * r + sin(bobPhase * spec.bobSpeed + idx) * with(density) { 4.dp.toPx() }
                            val badgeAlpha = badgeAlphas[idx].value

                            SplashFileBadge(
                                label = spec.label,
                                accent = spec.accent,
                                icon = spec.icon,
                                isDark = isDark,
                                modifier = Modifier.graphicsLayer {
                                    translationX = tx
                                    translationY = ty
                                    alpha = badgeAlpha
                                    scaleX = 0.85f + badgeAlpha * 0.15f
                                    scaleY = 0.85f + badgeAlpha * 0.15f
                                    rotationZ = sin(bobPhase + idx * 1.4f) * 4f
                                }
                            )
                        }
                    }

                    // c) Center Paperly Logo with pop-bounce scale
                    PaperlyLogo(
                        size = 86.dp,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = logoScale.value
                                scaleY = logoScale.value
                                alpha = logoAlpha.value
                            }
                            .shadow(
                                elevation = 18.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = BurntOrange.copy(alpha = 0.35f),
                                spotColor = BurntOrange.copy(alpha = 0.35f)
                            )
                    )
                }

                Spacer(Modifier.height(6.dp))

                // e) App Name & Tagline slide + fade up
                Column(
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha.value
                        translationY = with(density) { titleOffsetY.value.dp.toPx() }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = BrandConstants.APP_NAME,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 34.sp,
                        letterSpacing = (-0.5).sp,
                        color = onBgColor
                    )
                    Text(
                        text = BrandConstants.TAGLINE,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = BurntOrange.copy(alpha = if (isDark) 0.16f else 0.10f),
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.24f))
                    ) {
                        val splashContext = LocalContext.current
                        val installedVer = remember(splashContext) {
                            AppUpdaterInstaller.getInstalledVersion(splashContext).versionName
                                .trim()
                                .removePrefix("v")
                                .removePrefix("V")
                        }
                        Text(
                            text = "v$installedVer",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = if (isDark) BurntOrangeLight else BurntOrange,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Bottom pinned section: "Made in Karnataka" Footer + Loading Bar inside safe area
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Footer: Karnataka Flag + English & Kannada text
                Column(
                    modifier = Modifier.graphicsLayer { alpha = footerAlpha.value },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KarnatakaFlagBadge(
                            reduceMotion = reduceMotion,
                            width = 22.dp
                        )
                        Text(
                            text = BrandConstants.MADE_IN_KARNATAKA,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = onBgColor
                        )
                    }
                    Text(
                        text = BrandConstants.KANNADA_TEXT,
                        fontFamily = NotoSansKannadaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = BurntOrange,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = BrandConstants.BY_KANNADIGA,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                }

                // f) Loading bar with gliding highlight pill (reflects real readiness + continuous glide)
                val trackBg = if (isDark) Color.White.copy(alpha = 0.12f) else BurntOrange.copy(alpha = 0.14f)
                BoxWithConstraints(
                    modifier = Modifier
                        .width(184.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(trackBg)
                        .graphicsLayer { alpha = footerAlpha.value.coerceAtLeast(logoAlpha.value) }
                ) {
                    val trackWidth = maxWidth
                    val pillWidth = if (isAppReady) trackWidth * 0.48f else trackWidth * 0.34f
                    val maxOffsetPx = with(density) { (trackWidth - pillWidth).toPx().coerceAtLeast(0f) }

                    Box(
                        modifier = Modifier
                            .width(pillWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                translationX = progressGlide * maxOffsetPx
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(BurntOrange, BurntOrangeLight)
                                )
                            )
                    )
                }

                // Subtle accessible tap-to-skip cue after 1 second
                Text(
                    text = if (canTapToSkip) "Tap anywhere to continue" else " ",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = mutedColor.copy(alpha = if (canTapToSkip) 0.72f else 0f)
                )
            }
        }
    }
}

@Composable
private fun SplashFileBadge(
    label: String,
    accent: Color,
    icon: ImageVector,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isDark) Color(0xFF231D1A) else Color.White.copy(alpha = 0.95f)
    Surface(
        modifier = modifier.shadow(
            elevation = 8.dp,
            shape = RoundedCornerShape(14.dp),
            ambientColor = accent.copy(alpha = 0.25f),
            spotColor = accent.copy(alpha = 0.25f)
        ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.45f else 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
                color = accent
            )
        }
    }
}
