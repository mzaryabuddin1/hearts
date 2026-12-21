package com.example.hearts.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.ui.components.ReceivedGold
import com.example.hearts.ui.components.feltBackground
import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.HUMAN_SEAT
import com.example.hearts.ui.game.TableSetup
import kotlin.random.Random

@Composable
fun ResultScreen(ui: GameUiState, onNewGame: ((TableSetup) -> Unit)?, onBack: () -> Unit) {
    val game = ui.game
    val winners = game.winners
    val youWon = HUMAN_SEAT in winners
    val headline = when {
        winners == listOf(HUMAN_SEAT) -> "You win!"
        youWon -> "You tied for the win!"
        winners.size == 1 -> "${ui.playerNames[winners.single()]} wins"
        else -> winners.joinToString(" & ") { ui.playerNames[it] } + " tie"
    }
    val ranking = (0 until game.playerCount).sortedBy { game.scores[it] }

    var confirmNew by remember { mutableStateOf(false) }
    val trophy = remember { Animatable(0f) }
    LaunchedEffect(Unit) { trophy.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 140f)) }

    Box(Modifier.fillMaxSize().feltBackground()) {
        if (youWon) Confetti()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                if (youWon) "🏆" else "🃏",
                fontSize = 72.sp,
                modifier = Modifier.graphicsLayer {
                    scaleX = trophy.value
                    scaleY = trophy.value
                    rotationZ = (1f - trophy.value) * -30f
                },
            )
            Text("Game over", color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp)
            Text(headline, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                "after ${game.handNumber + 1} hands · lowest score wins",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(24.dp))
            ranking.forEachIndexed { place, seat ->
                // Rows slide up one after another.
                val enter = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(300L + place * 120L)
                    enter.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 220f))
                }
                val isWinner = seat in winners
                Row(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = enter.value
                            translationY = (1f - enter.value) * 60.dp.toPx()
                        }
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isWinner) ReceivedGold.copy(alpha = 0.4f) else Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        listOf("🥇", "🥈", "🥉").getOrElse(place) { "${place + 1}." },
                        fontSize = 20.sp,
                        color = Color.White,
                        modifier = Modifier.width(40.dp),
                    )
                    Text(ui.playerNames[seat], color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text("${game.scores[seat]}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(28.dp))
            if (onNewGame != null) {
                if (confirmNew) {
                    AlertDialog(
                        onDismissRequest = { confirmNew = false },
                        title = { Text("Start a new game?") },
                        text = { Text("Everyone's scores will be reset. Same players and rules as this game.") },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmNew = false
                                // Keep the rules this game was played with.
                                onNewGame(TableSetup(game.playerCount, game.passingEnabled, game.heartsMustBreak))
                            }) { Text("Yes, start") }
                        },
                        dismissButton = { TextButton(onClick = { confirmNew = false }) { Text("Cancel") } },
                    )
                }
                Button(
                    onClick = { confirmNew = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ReceivedGold, contentColor = Color.Black),
                ) { Text("New game", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            } else {
                Text("Waiting for the host to start a new game…", color = Color.White, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back to menu", color = Color.White) }
        }
    }
}

private data class Piece(val x: Float, val speed: Float, val phase: Float, val spin: Float, val color: Color, val size: Float)

/** Confetti in card colours, falling forever behind the results. */
@Composable
private fun Confetti() {
    val pieces = remember {
        val colors = listOf(Color(0xFFE53935), Color.White, ReceivedGold, Color(0xFF212121), Color(0xFF42A5F5))
        val r = Random(7)
        List(70) { Piece(r.nextFloat(), 0.5f + r.nextFloat(), r.nextFloat(), r.nextFloat() * 720f - 360f, colors[it % colors.size], 6f + r.nextFloat() * 8f) }
    }
    val time by rememberInfiniteTransition(label = "confetti").animateFloat(
        0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(Modifier.fillMaxSize()) {
        for (p in pieces) {
            val progress = (time * p.speed + p.phase) % 1f
            val y = progress * (size.height + 40f) - 20f
            val x = p.x * size.width + kotlin.math.sin((progress * 6.28f * 2) + p.phase * 6.28f) * 24f
            rotate(p.spin * progress, Offset(x, y)) {
                drawRect(p.color, Offset(x - p.size / 2, y - p.size / 4), Size(p.size, p.size / 2))
            }
        }
    }
}
