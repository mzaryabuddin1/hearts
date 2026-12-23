package com.example.hearts.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.example.hearts.ui.game.MoonSequence
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import com.example.hearts.ui.game.REACTION_EMOJIS
import com.example.hearts.ui.game.REACTION_SHOW_MS
import kotlin.math.ceil
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hearts.game.Card
import com.example.hearts.game.MAX_PLAYERS
import com.example.hearts.game.MIN_PLAYERS
import com.example.hearts.game.Phase
import com.example.hearts.game.Play
import com.example.hearts.game.Suit
import com.example.hearts.ui.components.CardBack
import com.example.hearts.ui.components.CardWidth
import com.example.hearts.ui.components.HandRow
import com.example.hearts.ui.components.HeartRed
import com.example.hearts.ui.components.PlayingCard
import com.example.hearts.ui.components.ReceivedGold
import com.example.hearts.ui.components.feltBackground
import com.example.hearts.ui.components.glyph
import com.example.hearts.ui.game.seatBadge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.heightIn
import com.example.hearts.ui.game.STICKERS
import com.example.hearts.ui.game.Sticker
import com.example.hearts.ui.game.StickerStyle
import com.example.hearts.ui.game.stickerFor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.hearts.ui.components.AnimatedImage
import com.example.hearts.ui.game.IMAGE_PREFIX
import com.example.hearts.ui.game.IMAGE_SHOW_MS
import com.example.hearts.ui.game.decodeImageReaction
import com.example.hearts.ui.game.imageReactionCode
import com.example.hearts.ui.stickers.StickerStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.hearts.ui.game.GameUiState
import com.example.hearts.ui.game.HUMAN_SEAT
import com.example.hearts.ui.game.TableSetup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * [onNewGame] null hides the New game button (online guests). [canChangePlayers] lets the
 * dialog offer a table size (offline only; online it's whoever is in the room).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeartsTopBar(
    title: String,
    onBack: () -> Unit,
    onNewGame: ((TableSetup) -> Unit)?,
    setup: TableSetup,
    canChangePlayers: Boolean,
    dealId: String?,
    onMoon: (String) -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    TopAppBar(
        title = { RoundTitle(title, dealId, onMoon) },
        navigationIcon = {
            TextButton(onClick = onBack) { Text("‹ Back", color = Color.White, fontSize = 16.sp) }
        },
        actions = {
            if (onNewGame != null) {
                TextButton(onClick = { confirming = true }) { Text("New game", color = Color.White) }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color(0xFF0E3B20),
            titleContentColor = Color.White,
        ),
    )
    if (confirming) {
        var players by remember { mutableIntStateOf(setup.players) }
        var passing by remember { mutableStateOf(setup.passing) }
        var heartsBreak by remember { mutableStateOf(setup.heartsMustBreak) }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("New game") },
            text = {
                Column {
                    Text("The current game and scores will be lost.")
                    if (canChangePlayers) {
                        Spacer(Modifier.height(16.dp))
                        Text("Players (bots fill the other seats)", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            for (n in MIN_PLAYERS..MAX_PLAYERS) {
                                FilterChip(
                                    selected = players == n,
                                    onClick = { players = n },
                                    label = { Text("$n") },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Pass 3 cards each hand", fontWeight = FontWeight.SemiBold)
                            Text(if (passing) "On" else "Off: play every hand as dealt", fontSize = 13.sp)
                        }
                        Switch(checked = passing, onCheckedChange = { passing = it })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Hearts must be broken", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (heartsBreak) "No leading hearts until one is played" else "Off: hearts can be led any time",
                                fontSize = 13.sp,
                            )
                        }
                        Switch(checked = heartsBreak, onCheckedChange = { heartsBreak = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onNewGame?.invoke(TableSetup(players, passing, heartsBreak))
                }) { Text("Deal") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun TableScreen(
    ui: GameUiState,
    onPlayCard: (Card) -> Unit,
    onNextHand: () -> Unit,
    onBack: () -> Unit,
    onNewGame: ((TableSetup) -> Unit)?,
    canChangePlayers: Boolean,
    onReact: (String) -> Unit,
    onClaim: () -> Unit,
    onMoon: (String) -> Unit,
) {
    val game = ui.game
    val shakeX = queenShake(ui)
    Scaffold(
        modifier = Modifier.graphicsLayer {
            translationX = shakeX.value
            rotationZ = shakeX.value / 40f
        },
        topBar = {
            HeartsTopBar(
                "Round ${game.handNumber + 1}", onBack, onNewGame,
                TableSetup(game.playerCount, game.passingEnabled, game.heartsMustBreak), canChangePlayers,
                game.dealId, onMoon,
            )
        },
        containerColor = Color(0xFF0E3B20),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).feltBackground()) {
            TableArea(ui, onReact, onClaim, Modifier.fillMaxWidth().weight(1f))
            StatusRow(ui)
            val received = if (game.isFirstTrick) game.received[HUMAN_SEAT].toSet() else emptySet()
            HandRow(
                cards = ui.shownHand,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                // Once the suit is set, cards you won't be able to play are greyed out.
                isEnabled = ui::isCardEnabled,
                isSelected = { it == ui.queuedCard },
                isHighlighted = { it in received },
                isLifted = { ui.isHumanTurn && it in ui.playableCards },
                dealKey = game.handNumber,
                onCardClick = onPlayCard,
            )
        }
    }

    if (ui.showHandSummary) HandSummaryDialog(ui, onNextHand, onMoon)
}

/**
 * Shakes the whole screen (and buzzes the phone) the moment the Queen of Spades lands on
 * the table. Every player sees the same trick, so every screen shakes. A queen that was
 * already on the table when the screen opened doesn't shake it.
 */
@Composable
private fun queenShake(ui: GameUiState): Animatable<Float, *> {
    val shake = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    val amplitude = with(LocalDensity.current) { 14.dp.toPx() }
    val queenOnTable = ui.shownTrick.plays.any { it.card == Card.QUEEN_OF_SPADES }
    var seenQueen by remember { mutableStateOf(queenOnTable) }
    LaunchedEffect(queenOnTable) {
        val justPlayed = queenOnTable && !seenQueen
        seenQueen = queenOnTable
        if (!justPlayed) return@LaunchedEffect
        delay(280) // let the card fly in and land first
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        for (f in listOf(1f, -0.9f, 0.75f, -0.6f, 0.45f, -0.3f, 0.15f, 0f)) {
            shake.animateTo(f * amplitude, tween(45))
        }
    }
    return shake
}

/** What the pill under the table says, or null to leave it empty (the clocks show whose turn it is). */
private fun statusText(ui: GameUiState): String? {
    val game = ui.game
    val names = ui.playerNames
    val queued = ui.queuedCard
    return when {
        ui.showingFinishedTrick -> {
            val winner = ui.shownTrick.winner()
            val pts = ui.shownTrick.points
            val who = if (winner == HUMAN_SEAT) "You take" else "${names[winner]} takes"
            if (pts > 0) "$who the trick  +$pts" else "$who the trick"
        }
        game.phase == Phase.PASSING -> "Waiting for the others to pass…"
        game.claim != null -> "Next round coming up…"
        game.phase != Phase.PLAYING -> "Round over"
        ui.isHumanTurn && game.isFirstTrick && game.currentTrick.plays.isEmpty() ->
            "Your lead: play the ${game.openingCard.rank.label}${game.openingCard.suit.glyph}"
        ui.isHumanTurn -> "Your turn" + if (game.received[HUMAN_SEAT].isNotEmpty() && game.isFirstTrick) " · teal = received" else ""
        queued != null -> "${queued.rank.label}${queued.suit.glyph} queued · plays on your turn"
        else -> null
    }
}

/**
 * Under the table: your own seat (with its turn clock) and a pill that glows gold while
 * it's your turn. The pill stays empty while others think: their clocks say it all.
 */
@Composable
private fun StatusRow(ui: GameUiState) {
    val yourTurn = ui.isHumanTurn
    val text = statusText(ui)
    Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).zIndex(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.align(Alignment.TopStart).width(92.dp).padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(
                name = ui.playerNames[HUMAN_SEAT],
                size = 32.dp,
                active = ui.turnSeat == HUMAN_SEAT,
                turnKey = ui.turnKey,
                turnSeconds = ui.turnSeconds,
            )
            NamePlate(
                ui.playerNames[HUMAN_SEAT], ui.game.scores[HUMAN_SEAT], ui.game.taken[HUMAN_SEAT],
                ui.turnSeat == HUMAN_SEAT, seatBadge(ui.game.scores, HUMAN_SEAT), Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
        if (text != null) {
            val shape = RoundedCornerShape(50)
            Text(
                text,
                color = if (yourTurn) Color.Black else Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 104.dp, end = 16.dp)
                    .then(if (yourTurn) Modifier.goldPulse(shape) else Modifier.background(Color.Black.copy(alpha = 0.3f), shape))
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * A gold background that breathes. The animated value is only read while drawing, so the
 * pulse redraws one layer instead of recomposing the screen every frame.
 */
@Composable
private fun Modifier.goldPulse(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val pulse = rememberInfiniteTransition(label = "turn")
    val glow = pulse.animateFloat(0.25f, 0.7f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "glow")
    return clip(shape).drawBehind { drawRect(ReceivedGold.copy(alpha = 0.55f + glow.value / 2)) }
}

private val PlateTop = Color(0xFFCFC8EE)
private val PlateBottom = Color(0xFFEEEAF9)
private val PlateInk = Color(0xFF1E1B2E)

/**
 * A seat's name plate: name on the left, running total on the right, and under them the
 * point cards taken this round (Q♠ and/or ♥N). The bottom row is always there so the plate
 * doesn't change height when points arrive.
 */
@Composable
private fun NamePlate(name: String, total: Int, taken: List<Card>, active: Boolean, badge: String?, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(total, tween(900), label = "score")
    val queen = Card.QUEEN_OF_SPADES in taken
    val hearts = taken.count { it.suit == Suit.HEARTS }
    val shape = RoundedCornerShape(5.dp)
    // A big system font would make the plate taller than its seat: cap the scaling here.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = minOf(density.fontScale, 1.1f))) {
        Column(
            modifier
                .shadow(2.dp, shape)
                .clip(shape)
                .background(PlateBottom)
                .then(if (active) Modifier.border(1.5.dp, ReceivedGold, shape) else Modifier),
        ) {
            Row(
                Modifier.fillMaxWidth().background(PlateTop).padding(horizontal = 5.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (badge != null) "$badge $name" else name,
                    color = PlateInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("$shown", color = PlateInk, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
            }
            Row(
                Modifier.fillMaxWidth().height(20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (queen) Text("Q♠\uFE0E", color = PlateInk, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp)
                if (queen && hearts > 0) Spacer(Modifier.width(4.dp))
                if (hearts > 0) Text("♥\uFE0E$hearts", color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp)
            }
        }
    }
}

/**
 * Angles (degrees, 0 = right, 90 = top) for the opponents, in seat order starting on your
 * left. They sit on an arc over the top of the table; you are at 270 (the bottom).
 */
private fun opponentAngles(opponents: Int): List<Float> = when (opponents) {
    1 -> listOf(90f)
    2 -> listOf(150f, 30f)
    else -> List(opponents) { 180f - it * 180f / (opponents - 1) }
}

private fun Float.rad() = Math.toRadians(this.toDouble())

/** Places the content so its centre sits at [point] (relative to the parent's top-left). */
private fun Modifier.centredAt(point: () -> Offset) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) {
        val p = point()
        placeable.place((p.x - placeable.width / 2f).roundToInt(), (p.y - placeable.height / 2f).roundToInt())
    }
}

@Composable
private fun TableArea(ui: GameUiState, onReact: (String) -> Unit, onClaim: () -> Unit, modifier: Modifier) {
    val game = ui.game
    val n = game.playerCount
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val px = { dp: Float -> with(density) { dp.dp.toPx() } }
        val centre = Offset(w / 2, h * 0.55f)
        val angles = remember(n) { opponentAngles(n - 1) }
        val seatRx = w / 2 - px(50f)
        val seatRy = centre.y - px(66f) // room for the avatar above a seat's centre
        val trickR = Offset(px(if (n > 4) 58f else 66f), px(if (n > 4) 56f else 62f))
        val trickCardWidth = if (n > 4) CardWidth * 0.9f else CardWidth

        fun angleOf(seat: Int) = if (seat == HUMAN_SEAT) 270f else angles[seat - 1]
        fun seatPoint(seat: Int): Offset =
            if (seat == HUMAN_SEAT) Offset(centre.x, h + px(90f))
            else Offset(
                centre.x + seatRx * cos(angleOf(seat).rad()).toFloat(),
                centre.y - seatRy * sin(angleOf(seat).rad()).toFloat(),
            )
        fun slot(seat: Int): Offset {
            val a = angleOf(seat).rad()
            return Offset(centre.x + trickR.x * cos(a).toFloat(), centre.y - trickR.y * sin(a).toFloat())
        }

        // The table: a softly lit oval with a gold rim.
        Canvas(Modifier.fillMaxSize()) {
            val tw = w * 0.78f
            val th = (h * 0.62f).coerceAtMost(tw * 0.9f)
            val topLeft = Offset(centre.x - tw / 2, centre.y - th / 2)
            drawOval(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), centre, tw / 1.6f),
                topLeft, Size(tw, th),
            )
            drawOval(ReceivedGold.copy(alpha = 0.18f), topLeft, Size(tw, th), style = Stroke(px(2f)))
        }

        for (seat in 1 until n) {
            OpponentSeat(
                name = ui.playerNames[seat],
                cardCount = game.hands[seat].size,
                score = game.scores[seat],
                taken = game.taken[seat],
                badge = seatBadge(game.scores, seat),
                active = ui.turnSeat == seat,
                turnKey = ui.turnKey,
                turnSeconds = ui.turnSeconds,
                compact = n > 4,
                modifier = Modifier.centredAt { seatPoint(seat) },
            )
        }

        val trick = ui.shownTrick
        val winner = if (ui.showingFinishedTrick) trick.winner() else null
        for (play in trick.plays) {
            key(game.handNumber, play.card) {
                TrickCard(
                    play = play,
                    from = seatPoint(play.player),
                    to = slot(play.player),
                    collectTo = winner?.let { seatPoint(it) },
                    isWinner = play.player == winner,
                    width = trickCardWidth,
                )
            }
        }

        HeartsBrokenBurst(game.heartsBroken, game.handNumber, Modifier.centredAt { centre })
        if (game.heartsBroken) {
            Text(
                "♥︎ broken",
                color = Color(0xFFFF8A80),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
            )
        }

        game.claim?.let { claim ->
            key(game.handNumber) {
                ClaimReveal(
                    claim = claim,
                    names = ui.playerNames.mapIndexed { i, n -> if (i == HUMAN_SEAT) "You" else n },
                    seatPoint = ::seatPoint,
                    centre = centre,
                    modifier = Modifier.centredAt { centre },
                )
            }
        }
        if (ui.canClaim) {
            ClaimButton(ui.game.pointsLeft, onClaim, Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp))
        }

        // Emojis float up from whoever sent them; yours rise from just above your hand.
        for (r in ui.reactions) {
            key(r.id) {
                val sticker = stickerFor(r.emoji)
                val raw = if (r.seat == HUMAN_SEAT) Offset(px(84f), h - px(10f)) else seatPoint(r.seat)
                if (r.emoji.startsWith(IMAGE_PREFIX)) {
                    // Pictures sit in an empty top corner (on the sender's side) so they never cover the cards.
                    val from = Offset(if (raw.x < w / 2f) px(82f) else w - px(82f), px(112f))
                    ImageStickerBubble(r.emoji, Modifier.centredAt { from })
                } else if (sticker != null) {
                    // Big stickers stay fully on screen, whichever seat they come from.
                    val from = Offset(raw.x.coerceIn(px(80f), w - px(80f)), raw.y.coerceIn(px(70f), h - px(70f)))
                    StickerBubble(sticker, Modifier.centredAt { from })
                } else {
                    ReactionBubble(r.emoji, Modifier.centredAt { raw })
                }
            }
        }
        ReactionPicker(onReact, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 4.dp))
    }
}

/** Offered when every remaining trick is certainly yours. It shines to catch the eye. */
@Composable
private fun ClaimButton(points: Int, onClaim: () -> Unit, modifier: Modifier) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    val shape = RoundedCornerShape(50)
    Text(
        if (points > 0) "👑  Claim the rest  ·  +$points" else "👑  Claim the rest",
        color = Color.Black,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        modifier = modifier
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
            }
            .shadow(10.dp, shape, ambientColor = ReceivedGold, spotColor = ReceivedGold)
            .goldPulse(shape)
            .clickable(onClickLabel = "Claim every remaining trick", onClick = onClaim)
            .padding(horizontal = 22.dp, vertical = 10.dp),
    )
}

/**
 * Someone claimed the rest of the round: everyone's remaining cards are turned face up, one
 * row per player (the claimer's first), so the table can check the claim.
 */
@Composable
private fun ClaimReveal(
    claim: com.example.hearts.game.Claim,
    names: List<String>,
    seatPoint: (Int) -> Offset,
    centre: Offset,
    modifier: Modifier,
) {
    val panel = remember { Animatable(0f) }
    LaunchedEffect(Unit) { panel.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    val hands = claim.hands.ifEmpty { List(names.size) { if (it == claim.seat) claim.cards else emptyList() } }
    val order = listOf(claim.seat) + hands.indices.filter { it != claim.seat }
    val cardWidth = if (names.size <= 4) 30.dp else 25.dp
    Column(
        modifier
            .graphicsLayer {
                scaleX = 0.6f + 0.4f * panel.value
                scaleY = 0.6f + 0.4f * panel.value
                alpha = panel.value.coerceIn(0f, 1f)
            }
            .shadow(14.dp, RoundedCornerShape(20.dp))
            .background(Color(0xF00E3B20), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("👑 ${names[claim.seat]} claimed the rest!", color = ReceivedGold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            if (claim.points > 0) "+${claim.points} points" else "No points left",
            color = if (claim.points > 0) Color(0xFFFF8A80) else Color.White.copy(alpha = 0.8f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(6.dp))
        order.forEachIndexed { rowIndex, seat ->
            val cards = hands.getOrElse(seat) { emptyList() }
            val dir = remember(seat, centre) {
                val d = seatPoint(seat) - centre
                val len = d.getDistance().coerceAtLeast(1f)
                Offset(d.x / len, d.y / len)
            }
            val count = cards.size
            val step = if (count > 1) minOf(cardWidth.value * 0.5f, 190f / (count - 1)).dp else 0.dp
            val isClaimer = seat == claim.seat
            Row(
                Modifier
                    .padding(vertical = 2.dp)
                    .then(if (isClaimer) Modifier.background(ReceivedGold.copy(alpha = 0.16f), RoundedCornerShape(10.dp)) else Modifier)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    names[seat],
                    color = if (isClaimer) ReceivedGold else Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(56.dp),
                )
                Box(Modifier.width(cardWidth + step * (maxOf(count, 1) - 1)).height(cardWidth * 1.43f)) {
                    cards.forEachIndexed { i, card ->
                        val fly = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            delay(150L + rowIndex * 160L + i * 45L)
                            fly.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 220f))
                        }
                        PlayingCard(
                            card = card,
                            width = cardWidth,
                            highlighted = card.isPointCard,
                            highlightColor = HeartRed,
                            modifier = Modifier
                                .offset(x = step * i)
                                .graphicsLayer {
                                    val f = fly.value
                                    // Each card flips up out of its owner's direction.
                                    translationX = (1f - f) * dir.x * 120.dp.toPx()
                                    translationY = (1f - f) * dir.y * 120.dp.toPx()
                                    rotationZ = (1f - f) * -100f
                                    rotationY = (1f - f) * 90f
                                    alpha = f.coerceIn(0f, 1f)
                                },
                        )
                    }
                }
            }
        }
    }
}

/** A picture (often a GIF) a player sent from their own collection, shown big with a gold frame. */
@Composable
private fun ImageStickerBubble(code: String, modifier: Modifier) {
    val bytes = remember(code) { decodeImageReaction(code) } ?: return
    val appear = remember { Animatable(0f) }
    val life = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
        life.animateTo(1f, tween((IMAGE_SHOW_MS - 100).toInt(), easing = LinearEasing))
    }
    val frame = RoundedCornerShape(16.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
                alpha = if (life.value < 0.9f) 1f else (1f - life.value) / 0.1f
            }
            .shadow(10.dp, frame)
            .background(Color(0xE60E3B20), frame)
            .border(2.dp, ReceivedGold, frame)
            .padding(6.dp),
    ) {
        // Frame follows the picture's shape: wide GIFs stay wide, tall phone videos get a taller frame.
        val ratio = remember(bytes) {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight else 1.4f
        }
        val boxW = minOf(150f, 200f * ratio).coerceAtLeast(60f)
        val boxH = (boxW / ratio).coerceAtMost(200f)
        AnimatedImage(bytes, Modifier.size(width = boxW.dp, height = boxH.dp).clip(RoundedCornerShape(10.dp)))
    }
}

/**
 * A sticker ("GIF"): a big emoji that keeps moving in its own style, with a caption. It pops
 * in, loops its animation while it is shown and fades out at the end.
 */
@Composable
private fun StickerBubble(sticker: Sticker, modifier: Modifier) {
    val appear = remember { Animatable(0f) }
    val life = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 260f)) }
        life.animateTo(1f, tween(REACTION_SHOW_MS.toInt() - 100, easing = LinearEasing))
    }
    val seconds = REACTION_SHOW_MS / 1000f
    Column(
        modifier
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
                alpha = if (life.value < 0.85f) 1f else (1f - life.value) / 0.15f
            }
            .shadow(10.dp, RoundedCornerShape(20.dp))
            .background(Color(0xE60E3B20), RoundedCornerShape(20.dp))
            .border(2.dp, ReceivedGold, RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            sticker.emoji,
            fontSize = 60.sp,
            modifier = Modifier.graphicsLayer {
                val t = life.value * seconds
                when (sticker.style) {
                    StickerStyle.BOUNCE -> translationY = -abs(sin(t * 6f)) * 26.dp.toPx()
                    StickerStyle.SHAKE -> {
                        translationX = sin(t * 28f) * 9.dp.toPx()
                        rotationZ = sin(t * 28f) * 7f
                    }
                    StickerStyle.DROP -> {
                        translationY = (appear.value - 1f) * 110.dp.toPx()
                        rotationZ = sin(t * 5f) * 8f
                    }
                    StickerStyle.SWAY -> rotationZ = sin(t * 5f) * 18f
                    StickerStyle.SPIN -> rotationY = t * 300f
                    StickerStyle.PULSE -> {
                        val k = 1f + 0.2f * sin(t * 9f)
                        scaleX = k
                        scaleY = k
                    }
                    StickerStyle.WIGGLE -> {
                        translationX = sin(t * 6f) * 16.dp.toPx()
                        rotationZ = cos(t * 6f) * 10f
                    }
                }
            },
        )
        Text(sticker.caption, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

/**
 * The emoji pops in with a big bounce while little copies burst out around it, then it
 * wobbles, drifts upwards and fades away.
 */
@Composable
private fun ReactionBubble(emoji: String, modifier: Modifier) {
    val pop = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 320f)) }
        launch { burst.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) }
        rise.animateTo(1f, tween(REACTION_SHOW_MS.toInt() - 100, easing = LinearEasing))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // The pop: small copies fly outwards and fade.
        repeat(8) { i ->
            Text(
                emoji,
                fontSize = 18.sp,
                modifier = Modifier.graphicsLayer {
                    val b = burst.value
                    val angle = Math.toRadians(i * 45.0 + 22.5)
                    val dist = 62.dp.toPx() * b
                    translationX = (cos(angle) * dist).toFloat()
                    translationY = (sin(angle) * dist).toFloat() - rise.value * 70.dp.toPx()
                    scaleX = 0.4f + b * 0.8f
                    scaleY = 0.4f + b * 0.8f
                    rotationZ = b * (if (i % 2 == 0) 90f else -90f)
                    alpha = (1f - b).coerceIn(0f, 1f)
                },
            )
        }
        Text(
            emoji,
            fontSize = 48.sp,
            modifier = Modifier
                .graphicsLayer {
                    val r = rise.value
                    scaleX = pop.value
                    scaleY = pop.value
                    translationY = -r * 70.dp.toPx()
                    rotationZ = sin(r * 12f) * 8f
                    alpha = if (r < 0.75f) 1f else (1f - r) / 0.25f
                }
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
                .padding(6.dp),
        )
    }
}

/**
 * A smiley button; tap it to open a tray of emojis, built-in stickers and your own saved
 * pictures. Whatever you pick is shown to everyone at the table.
 */
@Composable
private fun ReactionPicker(onReact: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { StickerStore(context) }
    var mine by remember { mutableStateOf(store.list()) }
    var toRemove by remember { mutableStateOf<File?>(null) }
    var open by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var lastSent by remember { mutableStateOf(0L) }
    val send = { code: String ->
        val now = System.currentTimeMillis()
        val gap = if (code.startsWith(IMAGE_PREFIX)) 3000 else 700 // no spamming
        if (now - lastSent > gap) {
            lastSent = now
            onReact(code)
        }
        open = false
    }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
            if (isVideo) Toast.makeText(context, "Turning the video into a GIF…", Toast.LENGTH_SHORT).show()
            val result = withContext(Dispatchers.IO) { store.add(context, uri) }
            when (result) {
                is StickerStore.Added.Saved -> mine = store.list()
                is StickerStore.Added.Rejected -> Toast.makeText(context, result.reason, Toast.LENGTH_LONG).show()
            }
        }
    }
    toRemove?.let { file ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove this sticker?") },
            text = { Text("It will be deleted from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    store.delete(file)
                    mine = store.list()
                    toRemove = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
    Column(modifier, horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(120)) + scaleIn(tween(160), initialScale = 0.6f, transformOrigin = TransformOrigin(1f, 1f)),
            exit = fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.6f, transformOrigin = TransformOrigin(1f, 1f)),
        ) {
            Column(
                Modifier
                    .padding(bottom = 6.dp)
                    .width(268.dp)
                    .shadow(8.dp, RoundedCornerShape(18.dp))
                    .background(Color.White, RoundedCornerShape(18.dp))
                    .padding(6.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((index, label) in listOf("😊 Emoji", "🎞 GIFs", "⭐ Mine").withIndex()) {
                        Text(
                            label,
                            color = if (tab == index) Color.Black else Color(0xFF666666),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (tab == index) ReceivedGold else Color(0xFFEEEEEE))
                                .clickable { tab = index }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
                when (tab) {
                    0 -> for (row in REACTION_EMOJIS.chunked(5)) {
                        Row {
                            for (e in row) {
                                Text(
                                    e,
                                    fontSize = 26.sp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClickLabel = "Send $e") { send(e) }
                                        .padding(6.dp),
                                )
                            }
                        }
                    }
                    1 -> for (row in STICKERS.chunked(3)) {
                        Row {
                            for (st in row) {
                                Column(
                                    Modifier
                                        .width(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClickLabel = "Send ${st.caption}") { send(st.code) }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(st.emoji, fontSize = 30.sp)
                                    Text(st.caption, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    else -> Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                        val tiles: List<File?> = listOf<File?>(null) + mine
                        for (row in tiles.chunked(3)) {
                            Row {
                                for (file in row) {
                                    if (file == null) {
                                        Box(
                                            Modifier
                                                .padding(2.dp)
                                                .size(80.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFEEEEEE))
                                                .clickable(onClickLabel = "Add a sticker from this phone") { chooser.launch(arrayOf("image/gif", "image/png", "image/jpeg", "image/webp", "video/*")) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("＋", fontSize = 28.sp, color = Color(0xFF444444))
                                                Text("Add", fontSize = 11.sp, color = Color(0xFF444444), fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    } else {
                                        StickerThumb(
                                            file,
                                            onSend = { store.read(file)?.let { send(imageReactionCode(it)) } },
                                            onRemove = { toRemove = file },
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            if (mine.isEmpty()) "Add GIFs or pictures from your files (Downloads, Gallery…, videos too), then send them to the table."
                            else "Tap to send · long-press to remove",
                            color = Color(0xFF666666),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .size(42.dp)
                .shadow(6.dp, CircleShape)
                .background(if (open) ReceivedGold else Color.Black.copy(alpha = 0.45f), CircleShape)
                .clickable(onClickLabel = "Emoji reactions") { open = !open },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (open) "✕" else "😊", fontSize = if (open) 18.sp else 22.sp, color = Color.White)
        }
    }
}

/** A saved sticker in the tray (still preview; the table plays it). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerThumb(file: File, onSend: () -> Unit, onRemove: () -> Unit) {
    val bitmap = remember(file) {
        runCatching {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
        }.getOrNull()
    }
    Box(
        Modifier
            .padding(2.dp)
            .size(80.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF4F4F4))
            .combinedClickable(onClick = onSend, onLongClick = onRemove),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, contentDescription = "Saved sticker", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text("🖼", fontSize = 28.sp)
    }
}

/**
 * A card in the middle of the table. It flies in from the seat that played it, settles
 * with a small tilt, and when the trick is won it sweeps off to the winner and vanishes.
 */
@Composable
private fun TrickCard(play: Play, from: Offset, to: Offset, collectTo: Offset?, isWinner: Boolean, width: Dp) {
    val tilt = remember { (abs(play.card.hashCode()) % 17 - 8).toFloat() }
    val position = remember { Animatable(from, Offset.VectorConverter) }
    val rotation = remember { Animatable(tilt - 35f) }
    val scale = remember { Animatable(0.7f) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch { position.animateTo(to, spring(dampingRatio = 0.75f, stiffness = 240f)) }
        launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
        rotation.animateTo(tilt, spring(dampingRatio = 0.55f, stiffness = 180f))
        if (play.card == Card.QUEEN_OF_SPADES) {
            // The queen arrives with a menacing wobble.
            repeat(3) {
                rotation.animateTo(tilt + 9f, tween(70))
                rotation.animateTo(tilt - 9f, tween(70))
            }
            rotation.animateTo(tilt, tween(70))
        }
    }
    LaunchedEffect(collectTo) {
        if (collectTo == null) return@LaunchedEffect
        delay(620)
        launch { position.animateTo(collectTo, tween(430, easing = FastOutLinearInEasing)) }
        launch { scale.animateTo(0.3f, tween(430)) }
        launch { rotation.animateTo(rotation.value + if (collectTo.x < to.x) -40f else 40f, tween(430)) }
        alpha.animateTo(0f, tween(300, delayMillis = 160))
    }

    PlayingCard(
        card = play.card,
        width = width,
        highlighted = isWinner,
        modifier = Modifier
            .centredAt { position.value }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = rotation.value
                this.alpha = alpha.value
            },
    )
}

/** A big heart bursts out of the table the moment hearts are broken. */
@Composable
private fun HeartsBrokenBurst(broken: Boolean, handNumber: Int, modifier: Modifier) {
    // Only animate a change we witness, not a table that was already broken when shown.
    val seenBroken = remember(handNumber) { mutableStateOf(broken) }
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(broken) {
        if (broken && !seenBroken.value) {
            seenBroken.value = true
            scale.snapTo(0.3f)
            alpha.snapTo(1f)
            launch { scale.animateTo(2.6f, tween(1000, easing = FastOutSlowInEasing)) }
            alpha.animateTo(0f, tween(1000, easing = LinearEasing))
        }
        if (!broken) seenBroken.value = false
    }
    if (alpha.value > 0f) {
        Column(
            modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("♥︎", color = HeartRed, fontSize = 56.sp)
            Text("Hearts broken!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

private val AvatarColors = listOf(
    listOf(Color(0xFFEF5350), Color(0xFFB71C1C)),
    listOf(Color(0xFF42A5F5), Color(0xFF0D47A1)),
    listOf(Color(0xFFAB47BC), Color(0xFF4A148C)),
    listOf(Color(0xFFFFA726), Color(0xFFE65100)),
    listOf(Color(0xFF26A69A), Color(0xFF004D40)),
    listOf(Color(0xFF8D6E63), Color(0xFF3E2723)),
)

/** An opponent: avatar (gold pulse on their turn), name, a little fan of their cards. */
@Composable
private fun OpponentSeat(
    name: String,
    cardCount: Int,
    score: Int,
    taken: List<Card>,
    badge: String?,
    active: Boolean,
    turnKey: Any?,
    turnSeconds: Int?,
    compact: Boolean,
    modifier: Modifier,
) {
    val avatar = if (compact) 36.dp else 42.dp
    Column(modifier.width(if (compact) 76.dp else 88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Avatar(name, avatar, active, turnKey, turnSeconds)
        }
        NamePlate(name, score, taken, active, badge, Modifier.fillMaxWidth().padding(top = 2.dp))
        MiniFan(cardCount)
    }
}

/**
 * A round initial. On this player's turn it gets a ring: with a clock ([turnSeconds]) the
 * ring runs down, turning red with the seconds showing near the end; without one it
 * pulses gold.
 */
@Composable
private fun Avatar(name: String, size: Dp, active: Boolean, turnKey: Any?, turnSeconds: Int?) {
    val colors = remember(name) { Brush.linearGradient(AvatarColors[abs(name.hashCode()) % AvatarColors.size]) }
    Box(contentAlignment = Alignment.Center) {
        if (active && turnSeconds == null) PulseRing(size)
        Box(
            Modifier
                .size(size)
                .shadow(6.dp, CircleShape)
                .background(colors, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.43f).sp)
        }
        // Drawn over the avatar so the ring and the seconds badge are never hidden.
        if (active && turnSeconds != null) TurnClock(turnKey, turnSeconds, size + 14.dp)
    }
}

@Composable
private fun PulseRing(size: Dp) {
    val pulse = rememberInfiniteTransition(label = "seat")
    val ring = pulse.animateFloat(1f, 1.35f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "ring")
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = ring.value
                scaleY = ring.value
                alpha = (1.5f - ring.value).coerceIn(0f, 1f)
            }
            .background(ReceivedGold, CircleShape)
    )
}

/** A ring that empties over [seconds]; restarts whenever [turnKey] changes. */
@Composable
private fun TurnClock(turnKey: Any?, seconds: Int, size: Dp) {
    val left = remember(turnKey) { Animatable(1f) }
    LaunchedEffect(turnKey) {
        left.animateTo(0f, tween(seconds * 1000, easing = LinearEasing))
    }
    // Recomposes only when the whole second changes, for the number near the end.
    val secondsLeft by remember(turnKey) { derivedStateOf { ceil(left.value * seconds).toInt() } }
    val urgent = secondsLeft <= 10
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(Color.Black.copy(alpha = 0.35f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val f = left.value
            val colour = when {
                f > 0.5f -> ReceivedGold
                f > 0.34f -> Color(0xFFFF9800)
                else -> HeartRed
            }
            drawArc(colour, -90f, 360f * f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        if (urgent && secondsLeft > 0) {
            Text(
                "$secondsLeft",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(HeartRed, CircleShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun MiniFan(count: Int) {
    val shown = minOf(count, 5)
    Box(Modifier.size(width = 64.dp, height = 34.dp), contentAlignment = Alignment.BottomCenter) {
        for (i in 0 until shown) {
            val t = i - (shown - 1) / 2f
            CardBack(
                width = 18.dp,
                modifier = Modifier.graphicsLayer {
                    rotationZ = t * 14f
                    translationX = t * 7.dp.toPx()
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            )
        }
        if (count > 0) {
            Text(
                "$count",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 5.dp),
            )
        }
    }
}

@Composable
private fun RoundTitle(text: String, dealId: String?, onMoon: (String) -> Unit) {
    val feedback = LocalHapticFeedback.current
    Text(text, modifier = Modifier.pointerInput(dealId) {
        if (dealId == null) return@pointerInput
        val sequence = MoonSequence()
        detectTapGestures { point ->
            if (sequence.tap(point.x < size.width / 2f, android.os.SystemClock.uptimeMillis())) {
                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                onMoon(dealId)
            }
        }
    }.padding(vertical = 8.dp))
}

/** End-of-hand scores: they count up, and a moon shot gets a bouncing moon. */
@Composable
private fun HandSummaryDialog(ui: GameUiState, onNextHand: () -> Unit, onMoon: (String) -> Unit) {
    val result = ui.game.lastHandResult ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { RoundTitle("Round ${ui.game.handNumber + 1} complete", ui.game.dealId, onMoon) },
        text = {
            Column {
                result.moonShooter?.let { shooter ->
                    val bounce = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 120f))
                    }
                    val who = if (shooter == HUMAN_SEAT) "You" else ui.playerNames[shooter]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "🌙",
                            fontSize = 34.sp,
                            modifier = Modifier.graphicsLayer {
                                scaleX = bounce.value
                                scaleY = bounce.value
                                rotationZ = (1f - bounce.value) * 180f
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("$who shot the moon!", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                when {
                                    result.scoredPoints[shooter] < 0 -> "…and took 26 off their score"
                                    shooter == HUMAN_SEAT -> "…and mooned the whole table"
                                    else -> "…and mooned everyone else"
                                },
                                fontSize = 13.sp,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Mooning()
                    }
                    Spacer(Modifier.height(8.dp))
                }
                for (seat in 0 until ui.game.playerCount) {
                    CountUpRow(ui.playerNames[seat], result.scoredPoints[seat], ui.game.scores[seat], delayMs = seat * 120L)
                }
            }
        },
        confirmButton = {
            if (ui.isInControl) TextButton(onClick = onNextHand) { Text("Next hand") }
            else TextButton(onClick = {}, enabled = false) { Text("Waiting for the host…") }
        },
    )
}

/** A peach pops up from below, then wiggles cheekily at the table. */
@Composable
private fun Mooning() {
    val rise = remember { Animatable(0f) }
    val wiggle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(450) // after the moon lands
        rise.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f))
        repeat(4) {
            wiggle.animateTo(1f, tween(110))
            wiggle.animateTo(-1f, tween(110))
        }
        wiggle.animateTo(0f, tween(110))
    }
    Text(
        "🍑",
        fontSize = 30.sp,
        modifier = Modifier.graphicsLayer {
            translationY = (1f - rise.value) * 40.dp.toPx()
            alpha = rise.value.coerceIn(0f, 1f)
            rotationZ = wiggle.value * 18f
            translationX = wiggle.value * 3.dp.toPx()
            scaleX = 1f + abs(wiggle.value) * 0.08f
            transformOrigin = TransformOrigin(0.5f, 1f)
        },
    )
}

@Composable
private fun CountUpRow(name: String, added: Int, total: Int, delayMs: Long) {
    var target by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(delayMs)
        target = added
    }
    val shown by animateIntAsState(target, tween(700), label = "count")
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(name, Modifier.width(90.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (shown > 0) "+$shown" else "$shown",
            Modifier.width(56.dp),
            color = when {
                added > 0 -> HeartRed
                added < 0 -> Color(0xFF2E7D32)
                else -> MaterialTheme.colorScheme.onSurface
            },
            fontWeight = FontWeight.Bold,
        )
        Text("Total ${total - added + shown}", fontWeight = FontWeight.Bold)
    }
}
