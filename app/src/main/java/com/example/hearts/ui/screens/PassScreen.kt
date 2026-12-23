package com.example.hearts.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.game.Card
import com.example.hearts.game.PassDirection
import com.example.hearts.game.Rules
import com.example.hearts.ui.components.CARD_ASPECT
import com.example.hearts.ui.components.HandRow
import com.example.hearts.ui.components.PlayingCard
import com.example.hearts.ui.components.ReceivedGold
import com.example.hearts.ui.components.feltBackground
import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.HUMAN_SEAT
import com.example.hearts.ui.game.TableSetup

@Composable
fun PassScreen(
    ui: GameUiState,
    onToggleCard: (Card) -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    onNewGame: ((TableSetup) -> Unit)?,
    canChangePlayers: Boolean,
    onMoon: (String) -> Unit,
) {
    val game = ui.game
    val (direction, arrow) = when (game.passDirection) {
        PassDirection.LEFT -> "left" to "←"
        PassDirection.RIGHT -> "right" to "→"
        PassDirection.ACROSS -> "across" to "↑"
        PassDirection.HOLD -> "" to ""
    }
    val selected = ui.selectedForPass
    Scaffold(
        topBar = {
            HeartsTopBar(
                "Round ${game.handNumber + 1}", onBack, onNewGame,
                TableSetup(game.playerCount, game.passingEnabled, game.heartsMustBreak), canChangePlayers,
                game.dealId, onMoon,
            )
        },
        containerColor = Color(0xFF0E3B20),
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).feltBackground().padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))
            Text(
                "Pass 3 cards $direction",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (game.passDirection != PassDirection.RIGHT) BobbingArrow(arrow, game.passDirection)
                Text(
                    " to ${ui.passTargetName} ",
                    color = ReceivedGold,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (game.passDirection == PassDirection.RIGHT) BobbingArrow(arrow, game.passDirection)
            }
            Text(
                "Tip: get rid of the Q♠︎, high spades and high hearts.",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                "Scores: " + (0 until game.playerCount).joinToString("  ·  ") { "${ui.playerNames[it]} ${game.scores[it]}" },
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // Three slots that fill as you pick cards; tap a card here to put it back.
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val picked = selected.sorted()
                    for (i in 0 until Rules.PASS_COUNT) {
                        val card = picked.getOrNull(i)
                        if (card != null) {
                            key(card) { PoppingCard(card) { onToggleCard(card) } }
                        } else {
                            EmptySlot()
                        }
                    }
                }
            }

            Button(
                onClick = onConfirm,
                enabled = selected.size == Rules.PASS_COUNT && !ui.awaitingHost,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ReceivedGold,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.Black.copy(alpha = 0.25f),
                    disabledContentColor = Color.White.copy(alpha = 0.75f),
                ),
            ) {
                Text(
                    if (ui.awaitingHost) "Passing…"
                    else if (selected.size == Rules.PASS_COUNT) "Pass cards $arrow"
                    else "Select ${Rules.PASS_COUNT - selected.size} more",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            HandRow(
                cards = game.hands[HUMAN_SEAT],
                modifier = Modifier.padding(bottom = 10.dp),
                isEnabled = { it in selected || selected.size < Rules.PASS_COUNT },
                isSelected = { it in selected },
                dealKey = game.handNumber,
                onCardClick = onToggleCard,
            )
        }
    }
}

/** An arrow that nudges towards the player you're passing to. */
@Composable
private fun BobbingArrow(arrow: String, direction: PassDirection) {
    val bob = rememberInfiniteTransition(label = "arrow")
    val shift by bob.animateFloat(0f, 1f, infiniteRepeatable(tween(550), RepeatMode.Reverse), label = "shift")
    Text(
        arrow,
        color = ReceivedGold,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.graphicsLayer {
            val d = shift * 8.dp.toPx()
            when (direction) {
                PassDirection.LEFT -> translationX = -d
                PassDirection.RIGHT -> translationX = d
                else -> translationY = -d
            }
        },
    )
}

/** A picked card springs into its slot. */
@Composable
private fun PoppingCard(card: Card, onClick: () -> Unit) {
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
    PlayingCard(
        card,
        width = 74.dp,
        highlighted = true,
        onClick = onClick,
        modifier = Modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
            rotationZ = (1f - pop.value) * 25f
        },
    )
}

@Composable
private fun EmptySlot() {
    Box(
        Modifier
            .size(74.dp, 74.dp * CARD_ASPECT)
            .border(2.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("?", color = Color.White.copy(alpha = 0.35f), fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}
