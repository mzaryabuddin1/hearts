package com.example.hearts.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.hearts.R
import com.example.hearts.ui.components.FeltGreen
import com.example.hearts.ui.components.ReceivedGold

/** First screen after the splash: choose offline (vs bots) or online (with friends). */
@Composable
fun HomeScreen(
    splashFinished: Boolean,
    onPlayOffline: () -> Unit,
    onPlayOnline: () -> Unit,
    heartsMustBreak: Boolean,
    onHeartsRuleChange: (Boolean) -> Unit,
) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = bars?.isAppearanceLightStatusBars ?: false
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = wasLight }
    }
    val opening = animateFloatAsState(
        targetValue = if (splashFinished) 1150f else 0f,
        animationSpec = tween(1150, easing = LinearEasing),
        label = "Home opening",
    )
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            painter = painterResource(R.drawable.home_felt),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().graphicsLayer {
                alpha = 0.28f + 0.48f * (opening.value / 800f).coerceAtMost(1f)
            },
        )
        Column(
            Modifier.fillMaxSize().safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PosterLogo { opening.value }
            Spacer(Modifier.height(16.dp))
            Text("Avoid the hearts. Dodge the queen.", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onPlayOnline,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FeltGreen),
            ) { Text("Play with friends", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onPlayOffline, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Play offline vs bots", fontSize = 18.sp, color = Color.White)
            }
            Spacer(Modifier.height(24.dp))
            // House rule: applies to offline games and to rooms you create.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.2f))
                    .toggleable(value = heartsMustBreak, role = Role.Switch, onValueChange = onHeartsRuleChange)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Hearts must be broken", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (heartsMustBreak) "No leading ♥︎ until one has been played" else "Off: hearts can be led any time",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                    )
                }
                Switch(
                    checked = heartsMustBreak,
                    onCheckedChange = null, // the whole row toggles
                    colors = SwitchDefaults.colors(checkedTrackColor = ReceivedGold, checkedThumbColor = Color.White),
                )
            }
        }
    }
}

@Composable
private fun PosterLogo(opening: () -> Float) {
    val logo = ImageBitmap.imageResource(R.drawable.hearts_logo)
    Canvas(
        modifier = Modifier.widthIn(max = 288.dp).fillMaxWidth().aspectRatio(1f)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        contentDescription = "Hearts",
    ) {
        // Feather the square edges, preserving the crown tip inside the top fade.
        drawRect(Brush.horizontalGradient(
            0f to Color.Transparent, 0.15f to Color.Black,
            0.85f to Color.Black, 1f to Color.Transparent,
        ))
        drawRect(Brush.verticalGradient(
            0f to Color.Transparent, 0.12f to Color.Black,
            0.93f to Color.Black, 1f to Color.Transparent,
        ), blendMode = BlendMode.DstIn)
        val tip = Offset(size.width * 0.612f, size.height * 0.065f)
        drawRect(Brush.radialGradient(
            0.62f to Color.Black, 1f to Color.Transparent, center = tip, radius = size.width * 0.065f,
        ))
        drawImage(logo, dstSize = IntSize(size.width.toInt(), size.height.toInt()), blendMode = BlendMode.SrcIn)

        // Pulse the highlights already painted on the gold rim.
        val time = opening()
        fun glint(x: Float, y: Float, start: Float) {
            val elapsed = time - start
            if (elapsed <= 0f || elapsed >= 520f) return
            val strength = minOf(elapsed / 160f, (520f - elapsed) / 360f)
            val radius = size.width * 0.08f * strength
            val center = Offset(size.width * x, size.height * y)
            val glow = Brush.radialGradient(listOf(Color.White, Color(0x8CFFD47D), Color.Transparent), center, radius)
            drawCircle(glow, radius, center, alpha = strength, blendMode = BlendMode.Screen)
        }
        glint(0.274f, 0.233f, 250f)
        glint(0.637f, 0.613f, 620f)
    }
}
