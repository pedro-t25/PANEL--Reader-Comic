package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.VinetaTheme
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun FirstFolderHintOverlay(
    visible: Boolean,
    targetBoundsInRoot: Rect?,
    onShown: () -> Unit,
    onDismiss: () -> Unit,
    onTargetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canDisplay = visible && targetBoundsInRoot != null && !targetBoundsInRoot.isEmpty

    AnimatedVisibility(
        visible = canDisplay,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        val boundsInRoot = targetBoundsInRoot ?: return@AnimatedVisibility

        LaunchedEffect(Unit) {
            onShown()
        }

        BackHandler(enabled = true) {
            onDismiss()
        }

        val density = LocalDensity.current
        var rootOrigin by remember { mutableStateOf(Offset.Zero) }
        val accentColor = VinetaTheme.extendedColors.coverOverlayAccent
        val dismissInteraction = remember { MutableInteractionSource() }
        val targetInteraction = remember { MutableInteractionSource() }

        val pulseTransition = rememberInfiniteTransition(label = "first_folder_hint_pulse")
        val pulseProgress by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "first_folder_hint_pulse_progress"
        )

        val localCenter = boundsInRoot.center - rootOrigin
        val ringPaddingPx = with(density) { 6.dp.toPx() }
        val pulseExtraPx = with(density) { 16.dp.toPx() }
        val ringStrokePx = with(density) { 3.dp.toPx() }
        val pulseStrokePx = with(density) { 2.5.dp.toPx() }
        val spotlightRadius = (max(boundsInRoot.width, boundsInRoot.height) / 2f) + ringPaddingPx
        val spotlightDiameterDp = with(density) { (spotlightRadius * 2f).toDp() }
        val targetCd = stringResource(R.string.choose_folder)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootOrigin = coords.positionInRoot()
                }
                .clickable(
                    interactionSource = dismissInteraction,
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("first_folder_hint_overlay")
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val sideMarginPx = with(density) { 16.dp.toPx() }
            val calloutTopPx = localCenter.y + spotlightRadius + with(density) { 12.dp.toPx() }
            val arrowHeightDp = 9.dp
            val arrowWidthDp = 18.dp
            val arrowHalfPx = with(density) { (arrowWidthDp / 2f).toPx() }
            var calloutWidthPx by remember { mutableStateOf(0) }

            // Dimmed overlay with transparent circular cutout + glowing orange ring and soft pulse
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.66f))

                // Clear a crisp circle so the real top-bar folder button shines through unchanged
                drawCircle(
                    color = Color.Transparent,
                    radius = spotlightRadius,
                    center = localCenter,
                    blendMode = BlendMode.Clear
                )

                // Soft repeating pulse ring growing and fading gently
                drawCircle(
                    color = accentColor.copy(alpha = (1f - pulseProgress) * 0.8f),
                    radius = spotlightRadius + (pulseExtraPx * pulseProgress),
                    center = localCenter,
                    style = Stroke(width = pulseStrokePx)
                )

                // Crisp bright orange ring around the button
                drawCircle(
                    color = accentColor,
                    radius = spotlightRadius,
                    center = localCenter,
                    style = Stroke(width = ringStrokePx)
                )
            }

            // Accessible tap target placed directly over the spotlighted button
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (localCenter.x - spotlightRadius).roundToInt(),
                            y = (localCenter.y - spotlightRadius).roundToInt()
                        )
                    }
                    .size(spotlightDiameterDp)
                    .semantics {
                        contentDescription = targetCd
                        role = Role.Button
                    }
                    .clickable(
                        interactionSource = targetInteraction,
                        indication = null,
                        onClick = onTargetClick
                    )
                    .testTag("first_folder_hint_target")
            )

            // Spanish callout bubble with small upward arrow aligned safely within the screen
            val effectiveCalloutW = if (calloutWidthPx > 0) {
                calloutWidthPx.toFloat()
            } else {
                with(density) { 248.dp.toPx() }.coerceAtMost((containerWidthPx - sideMarginPx * 2f).coerceAtLeast(1f))
            }
            val desiredLeft = (localCenter.x - effectiveCalloutW + with(density) { 26.dp.toPx() })
                .coerceIn(
                    sideMarginPx,
                    (containerWidthPx - effectiveCalloutW - sideMarginPx).coerceAtLeast(sideMarginPx)
                )
            val bubbleSurfaceColor = Color(0xFF1A1D26).copy(alpha = 0.94f)
            val arrowLocalX = (localCenter.x - desiredLeft)
                .coerceIn(
                    arrowHalfPx + with(density) { 14.dp.toPx() },
                    (effectiveCalloutW - arrowHalfPx - with(density) { 14.dp.toPx() })
                        .coerceAtLeast(arrowHalfPx + with(density) { 14.dp.toPx() })
                )

            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = desiredLeft.roundToInt(),
                            y = calloutTopPx.roundToInt()
                        )
                    }
                    .onGloballyPositioned { coords ->
                        calloutWidthPx = coords.size.width
                    }
                    .widthIn(max = 264.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Canvas(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (arrowLocalX - arrowHalfPx).roundToInt(),
                                y = 0
                            )
                        }
                        .size(width = arrowWidthDp, height = arrowHeightDp)
                ) {
                    val path = Path().apply {
                        moveTo(size.width / 2f, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(path = path, color = bubbleSurfaceColor)
                }

                Surface(
                    color = bubbleSurfaceColor,
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = stringResource(R.string.first_folder_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("first_folder_hint_text")
                    )
                }
            }
        }
    }
}
