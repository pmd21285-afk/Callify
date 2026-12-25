package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared fluid spring curves that give Callify controls a soft, water-like bounce.
 */
object CallifySprings {
    val waterFloat = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 320f
    )

    val waterPress = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 420f
    )

    val waterSize = spring<IntSize>(
        dampingRatio = 0.72f,
        stiffness = 280f
    )

    val waterSlide = spring<IntOffset>(
        dampingRatio = 0.78f,
        stiffness = 290f
    )

    val waterColor = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 340f
    )
}

/**
 * Gently compresses and springs back when the supplied [interactionSource] is pressed.
 * Safe for LazyColumn rows, chips, FABs, and grid tiles because it delegates gesture
 * cancellation to Compose's clickable / combinedClickable indication pipeline.
 */
fun Modifier.waterPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f
): Modifier = composed {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isPressed by interactionSource.collectIsPressedAsState()
    androidx.compose.runtime.LaunchedEffect(isPressed) {
        if (isPressed) {
            com.example.util.CallifySoundEffects.playClick(context)
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = CallifySprings.waterPress,
        label = "water_press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Convenient helper to trigger the global Callify touch sound effect from any onClick handler.
 */
fun playTouchSound(context: android.content.Context) {
    com.example.util.CallifySoundEffects.playClick(context)
}

/**
 * Emerald circular/pill unread count badge with a spring pop-in animation.
 */
@Composable
fun AnimatedUnreadBadge(
    count: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    borderColor: Color? = null,
    compact: Boolean = false
) {
    AnimatedVisibility(
        visible = count > 0,
        enter = scaleIn(
            initialScale = 0.45f,
            animationSpec = CallifySprings.waterFloat
        ) + fadeIn(),
        exit = scaleOut(
            targetScale = 0.45f,
            animationSpec = CallifySprings.waterFloat
        ) + fadeOut(),
        modifier = modifier
    ) {
        val label = if (count > 99) "99+" else count.toString()
        val shape = if (label.length > 1) RoundedCornerShape(12.dp) else CircleShape
        val minSize = if (compact) 18.dp else 22.dp
        val fontSize = if (compact) 10.sp else 11.sp
        val horizontalPad = if (label.length > 1) 5.dp else 0.dp
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = minSize, minHeight = minSize)
                .clip(shape)
                .background(containerColor)
                .then(
                    if (borderColor != null) Modifier.border(1.5.dp, borderColor, shape)
                    else Modifier
                )
                .padding(horizontal = horizontalPad),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = contentColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                lineHeight = fontSize
            )
        }
    }
}

/**
 * Emerald unseen status dot badge for navigation tabs.
 */
@Composable
fun AnimatedDotBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = MaterialTheme.colorScheme.surface
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.3f, animationSpec = CallifySprings.waterFloat) + fadeIn(),
        exit = scaleOut(targetScale = 0.3f, animationSpec = CallifySprings.waterFloat) + fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.5.dp, borderColor, CircleShape)
        )
    }
}
