package com.example.hearts.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.game.MAX_PLAYERS
import com.example.hearts.game.MIN_PLAYERS
import com.example.hearts.online.LobbySeat
import com.example.hearts.online.OnlineUiState
import com.example.hearts.online.RoomCodes
import com.example.hearts.ui.components.FeltGreen
import com.example.hearts.ui.components.feltBackground
import com.example.hearts.ui.components.ReceivedGold
import kotlinx.coroutines.launch

private val whiteFieldColors
    @Composable get() = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = Color.White,
        unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
        focusedLabelColor = Color.White,
        unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
        cursorColor = Color.White,
    )

@Composable
private fun OnlineFrame(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .feltBackground()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.padding(top = 4.dp)) {
            Text("‹ Back", color = Color.White, fontSize = 16.sp)
        }
        content()
    }
}

@Composable
private fun ErrorText(error: String?, onDismiss: () -> Unit) {
    if (error == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFB71C1C))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(error, color = Color.White, modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("OK", color = Color.White) }
    }
}

/** Pick a name, then create a room or join one with a code. */
@Composable
fun OnlineMenuScreen(
    ui: OnlineUiState,
    onNameChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onShowFullMenu: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
) {
    // Opened from an invite link: just join. Creating a room is one tap away.
    if (ui.configured && ui.fromInvite && ui.codeInput.length == RoomCodes.LENGTH) {
        InviteJoinScreen(ui, onNameChange, onJoin, onShowFullMenu, onDismissError, onBack)
        return
    }
    OnlineFrame(onBack) {
        Text("Play with friends", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        if (!ui.configured) {
            Text(
                "Online play isn't set up in this build yet.\n\n" +
                    "Add your Firebase project's google-services.json to the app folder and rebuild " +
                    "(see ONLINE_SETUP.md). Offline play works meanwhile.",
                color = Color.White,
                fontSize = 16.sp,
            )
            return@OnlineFrame
        }

        Text(
            "Create a room and share the code, or join a friend's room. Empty seats are played by bots.",
            color = Color.White.copy(alpha = 0.85f),
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = ui.name,
            onValueChange = onNameChange,
            label = { Text("Your name") },
            singleLine = true,
            colors = whiteFieldColors,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(ui.error, onDismissError)

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onCreate,
            enabled = !ui.working,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FeltGreen),
        ) { Text("Create a room", fontSize = 17.sp, fontWeight = FontWeight.Bold) }

        Spacer(Modifier.height(28.dp))
        Text("Have a code?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = ui.codeInput,
            onValueChange = onCodeChange,
            label = { Text("Room code") },
            placeholder = { Text("e.g. K7QM2X") },
            singleLine = true,
            colors = whiteFieldColors,
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Monospace, fontSize = 22.sp, letterSpacing = 4.sp,
            ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Go),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onJoin,
            enabled = !ui.working && ui.codeInput.length == RoomCodes.LENGTH,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Join room", fontSize = 17.sp, color = Color.White) }

        if (ui.working) {
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** Shown after tapping an invite link: the code is already filled in, so only Join is offered. */
@Composable
private fun InviteJoinScreen(
    ui: OnlineUiState,
    onNameChange: (String) -> Unit,
    onJoin: () -> Unit,
    onShowFullMenu: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
) {
    // Clear invite mode on system Back just as the on-screen Back button does.
    BackHandler(onBack = onBack)
    OnlineFrame(onBack) {
        Text("You're invited!", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Join your friend's Hearts game.", color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(24.dp))
        Text("Room code", color = Color.White.copy(alpha = 0.8f))
        Text(
            ui.codeInput,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 6.sp,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = ui.name,
            onValueChange = onNameChange,
            label = { Text("Your name") },
            singleLine = true,
            colors = whiteFieldColors,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(ui.error, onDismissError)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onJoin,
            enabled = !ui.working,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FeltGreen),
        ) { Text("Join room", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        if (ui.working) {
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onShowFullMenu, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Create my own room instead", color = Color.White.copy(alpha = 0.85f))
        }
    }
}

/** Waiting room: shows the code, an invite button and who has joined. */
@Composable
fun LobbyScreen(
    ui: OnlineUiState,
    onStart: () -> Unit,
    onPassingChange: (Boolean) -> Unit,
    onFillBotsChange: (Boolean) -> Unit,
    onHeartsBreakChange: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onLeave: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val code = ui.roomCode.orEmpty()
    val invite = buildString {
        append("Join my Hearts game! Room code: $code")
        ui.inviteLink?.let { append("\n$it") }
    }

    OnlineFrame(onLeave) {
        Text("Room code", color = Color.White.copy(alpha = 0.8f), modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(
            code,
            color = Color.White,
            fontSize = 48.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 6.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, invite)
                    }
                    context.startActivity(Intent.createChooser(send, "Invite friends"))
                },
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = FeltGreen),
            ) { Text("Share invite", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Room code", code))) }
                },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Text("Copy code", color = Color.White) }
        }
        ErrorText(ui.error, onDismissError)

        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Players", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("${ui.humanCount} of $MAX_PLAYERS", color = Color.White.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(8.dp))
        for (seat in ui.seats) SeatRow(seat)
        if (ui.humanCount < MAX_PLAYERS) {
            Text(
                "Waiting for friends… $MIN_PLAYERS to $MAX_PLAYERS players can play.",
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Table rules", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        SettingRow(
            title = "Pass 3 cards each hand",
            subtitle = if (ui.passingEnabled) "Left, right${if (ui.tableSize == 4) ", across" else ""}, then keep"
            else "Off: every hand is played as dealt",
            checked = ui.passingEnabled,
            enabled = ui.isHost,
            onChange = onPassingChange,
        )
        SettingRow(
            title = "Fill with bots",
            subtitle = if (ui.fillWithBots) "Bots join to make 4 players" else "Off: only people in the room play",
            checked = ui.fillWithBots,
            enabled = ui.isHost,
            onChange = onFillBotsChange,
        )
        SettingRow(
            title = "Hearts must be broken",
            subtitle = if (ui.heartsMustBreak) "No leading hearts until one is played" else "Off: hearts can be led any time",
            checked = ui.heartsMustBreak,
            enabled = ui.isHost,
            onChange = onHeartsBreakChange,
        )
        if (!ui.isHost) {
            Text("Only the host can change these.", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }

        Spacer(Modifier.height(20.dp))
        if (ui.isHost) {
            val bots = ui.tableSize - ui.humanCount
            val label = when {
                ui.canStart && bots > 0 -> "Start ${ui.tableSize}-player game (+$bots bot${if (bots == 1) "" else "s"})"
                ui.canStart -> "Start ${ui.tableSize}-player game"
                else -> "Need ${MIN_PLAYERS - ui.humanCount} more player${if (MIN_PLAYERS - ui.humanCount == 1) "" else "s"}"
            }
            Button(
                onClick = onStart,
                enabled = ui.canStart,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ReceivedGold,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.Black.copy(alpha = 0.25f),
                    disabledContentColor = Color.White.copy(alpha = 0.75f),
                ),
            ) { Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            if (!ui.canStart) {
                Text(
                    "Share the code with friends, or switch on \"Fill with bots\".",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Waiting for the host to start…", color = Color.White)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.2f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = ReceivedGold,
                checkedThumbColor = Color.White,
                disabledCheckedTrackColor = ReceivedGold.copy(alpha = 0.5f),
            ),
        )
    }
}

@Composable
private fun SeatRow(seat: LobbySeat) {
    val label = if (seat.isYou) "${seat.name} (you)" else seat.name.orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (seat.name != null) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.1f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (seat.seat == 0) "Host" else "Player",
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.width(72.dp),
        )
        Text(
            label,
            color = if (seat.name != null) Color.White else Color.White.copy(alpha = 0.6f),
            fontWeight = if (seat.isYou) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Start,
        )
    }
}
