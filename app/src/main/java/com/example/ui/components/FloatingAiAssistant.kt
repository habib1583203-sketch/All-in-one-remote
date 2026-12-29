package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.AiOverlayMode
import com.example.ui.theme.BrightGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.SoftGoldInk
import com.example.ui.theme.isDarkLuxury
import kotlin.math.roundToInt

/**
 * Window-level draggable floating "AI" button & compact chat sheet.
 * Preserves zero SYSTEM_ALERT_WINDOW permission and displays strictly "AI".
 */
@Composable
fun FloatingAiAssistantOverlay(
    mode: AiOverlayMode,
    savedXFraction: Float,
    savedYFraction: Float,
    bottomInsetPaddingDp: Int = 84,
    onPositionChanged: (xFraction: Float, yFraction: Float) -> Unit,
    onOpenCompact: () -> Unit,
    onClose: () -> Unit,
    compactChatContent: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val buttonSizeDp = 56.dp
    val edgeMarginDp = 14.dp
    val isDark = MaterialTheme.isDarkLuxury

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        val buttonSizePx = with(density) { buttonSizeDp.toPx() }
        val edgeMarginPx = with(density) { edgeMarginDp.toPx() }
        val topMinPx = with(density) { 58.dp.toPx() }
        val bottomMaxPx = (constraints.maxHeight - buttonSizePx - with(density) { bottomInsetPaddingDp.dp.toPx() })
            .coerceAtLeast(topMinPx)
        val leftMinPx = edgeMarginPx
        val rightMaxPx = (constraints.maxWidth - buttonSizePx - edgeMarginPx).coerceAtLeast(leftMinPx)

        val initialOffset = remember(constraints.maxWidth, constraints.maxHeight, savedXFraction, savedYFraction) {
            val x = leftMinPx + savedXFraction.coerceIn(0f, 1f) * (rightMaxPx - leftMinPx)
            val y = topMinPx + savedYFraction.coerceIn(0f, 1f) * (bottomMaxPx - topMinPx)
            Offset(x.coerceIn(leftMinPx, rightMaxPx), y.coerceIn(topMinPx, bottomMaxPx))
        }

        var isDragging by remember { mutableStateOf(false) }
        var targetOffset by remember { mutableStateOf(initialOffset) }

        LaunchedEffect(constraints.maxWidth, constraints.maxHeight, savedXFraction, savedYFraction) {
            if (!isDragging) {
                targetOffset = initialOffset
            }
        }

        val animatedOffset by animateOffsetAsState(
            targetValue = targetOffset,
            animationSpec = if (isDragging) {
                spring(stiffness = Spring.StiffnessHigh)
            } else {
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "floating_ai_pos"
        )

        AnimatedVisibility(
            visible = mode == AiOverlayMode.COLLAPSED,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f)
        ) {
            val goldGradient = if (isDark) {
                Brush.linearGradient(listOf(ChampagneGold, BrightGold))
            } else {
                Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, ChampagneGold))
            }
            Surface(
                onClick = onOpenCompact,
                shape = CircleShape,
                border = BorderStroke(1.5.dp, BrightGold.copy(alpha = 0.7f)),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            animatedOffset.x.roundToInt(),
                            animatedOffset.y.roundToInt()
                        )
                    }
                    .size(buttonSizeDp)
                    .shadow(elevation = 12.dp, shape = CircleShape)
                    .pointerInput(leftMinPx, rightMaxPx, topMinPx, bottomMaxPx) {
                        detectDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = {
                                isDragging = false
                                val midX = (leftMinPx + rightMaxPx) / 2f
                                val snappedX = if (targetOffset.x < midX) leftMinPx else rightMaxPx
                                val clampedY = targetOffset.y.coerceIn(topMinPx, bottomMaxPx)
                                targetOffset = Offset(snappedX, clampedY)
                                val xFrac = if (rightMaxPx > leftMinPx) {
                                    ((snappedX - leftMinPx) / (rightMaxPx - leftMinPx)).coerceIn(0f, 1f)
                                } else 1f
                                val yFrac = if (bottomMaxPx > topMinPx) {
                                    ((clampedY - topMinPx) / (bottomMaxPx - topMinPx)).coerceIn(0f, 1f)
                                } else 0.8f
                                onPositionChanged(xFrac, yFrac)
                            },
                            onDragCancel = { isDragging = false },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                targetOffset = Offset(
                                    x = (targetOffset.x + dragAmount.x).coerceIn(leftMinPx, rightMaxPx),
                                    y = (targetOffset.y + dragAmount.y).coerceIn(topMinPx, bottomMaxPx)
                                )
                            }
                        )
                    }
                    .semantics { contentDescription = "Open AI Assistant" }
                    .testTag("floating_ai_button")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(goldGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AI",
                        color = SoftGoldInk,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = mode == AiOverlayMode.COMPACT,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f)
        ) {
            BackHandler(onBack = onClose)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    tonalElevation = 8.dp,
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 36.dp, bottom = (bottomInsetPaddingDp - 12).coerceAtLeast(4).dp)
                        .widthIn(max = 560.dp)
                        .heightIn(min = 320.dp)
                        .testTag("floating_ai_compact_sheet")
                ) {
                    compactChatContent()
                }
            }
        }
    }
}
