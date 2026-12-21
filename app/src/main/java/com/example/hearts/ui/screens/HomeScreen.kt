package com.example.hearts.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.R
import com.example.hearts.ui.components.FeltGreen
import com.example.hearts.ui.components.ReceivedGold
import com.example.hearts.ui.components.feltBackground

/** First screen after the splash: choose offline (vs bots) or online (with friends). */
@Composable
fun HomeScreen(
    onPlayOffline: () -> Unit,
    onPlayOnline: () -> Unit,
    heartsMustBreak: Boolean,
    onHeartsRuleChange: (Boolean) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().feltBackground().safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.hearts_logo),
            contentDescription = "Hearts",
            modifier = Modifier
                .size(288.dp)
                .clip(RoundedCornerShape(24.dp)),
        )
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
