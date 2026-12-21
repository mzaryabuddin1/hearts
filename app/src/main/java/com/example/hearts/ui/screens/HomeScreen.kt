package com.example.hearts.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.game.Card
import com.example.hearts.ui.components.FeltGreen
import com.example.hearts.ui.components.feltBackground
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.example.hearts.ui.components.PlayingCard
import com.example.hearts.ui.components.ReceivedGold
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role

/** First screen after the splash: choose offline (vs bots) or online (with friends). */
@Composable
fun HomeScreen(
    onPlayOffline: () -> Unit,
    onPlayOnline: () -> Unit,
    heartsMustBreak: Boolean,
    onHeartsRuleChange: (Boolean) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().feltBackground().safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Three cards that gently float, fanned like a hand.
        val float = rememberInfiniteTransition(label = "float")
        val wave by float.animateFloat(0f, 6.283f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "wave")
        Row(horizontalArrangement = Arrangement.spacedBy((-18).dp)) {
            listOf("AH", "QS", "KH").forEachIndexed { i, code ->
                PlayingCard(
                    Card.of(code),
                    width = 76.dp,
                    highlighted = code == "QS",
                    modifier = Modifier.graphicsLayer {
                        rotationZ = (i - 1) * 12f + kotlin.math.sin(wave + i) * 3f
                        translationY = kotlin.math.sin(wave + i * 1.3f) * 6.dp.toPx() + if (i == 1) -10.dp.toPx() else 0f
                        transformOrigin = TransformOrigin(0.5f, 1.2f)
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Hearts", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text("Avoid the hearts. Dodge the queen.", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
        Spacer(Modifier.height(48.dp))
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
