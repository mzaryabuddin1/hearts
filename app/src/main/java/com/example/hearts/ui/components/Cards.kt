package com.example.hearts.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.hearts.game.Card
import com.example.hearts.game.Rank
import com.example.hearts.game.Suit
import kotlinx.coroutines.delay

val CardWidth = 56.dp
const val CARD_ASPECT = 1.43f

val FeltGreen = Color(0xFF1E6B3A)
val FeltLight = Color(0xFF2E8B57)
val FeltDark = Color(0xFF0E3B20)
val SelectedBlue = Color(0xFF1E88E5)
val ReceivedGold = Color(0xFFFFC107)
val HeartRed = Color(0xFFE53935)
/** Marks the cards someone passed to you. */
val PassedTeal = Color(0xFF26C6DA)
private val CardRed = Color(0xFFC62828)
/** Shared by every card instead of building a new gradient per card per frame. */
private val CardFace = Brush.verticalGradient(listOf(Color.White, Color(0xFFF4EFE4)))
private val CardBackFace = Brush.linearGradient(listOf(Color(0xFF3F51B5), Color(0xFF283593)))
private val CardBlack = Color(0xFF212121)
private val CardBackBlue = Color(0xFF283593)
private val CardBackBlueLight = Color(0xFF3F51B5)

/** The green table cloth: lighter in the middle, like a lamp over the table. */
fun Modifier.feltBackground(): Modifier = background(
    Brush.radialGradient(listOf(FeltLight, FeltGreen, FeltDark), radius = 1400f)
)

private val Suit.color: Color
    get() = if (this == Suit.HEARTS || this == Suit.DIAMONDS) CardRed else CardBlack

/** Suit symbol forced to text style (U+FE0E), so Android doesn't draw it as a colour emoji. */
val Suit.glyph: String get() = "$symbol︎"

private val Rank.spoken: String
    get() = name.lowercase().replaceFirstChar { it.uppercase() }

fun Card.spokenName(): String = "${rank.spoken} of ${suit.name.lowercase()}"

/** Chess pieces stand in for court-card portraits. */
private val Rank.courtGlyph: String?
    get() = when (this) {
        Rank.KING -> "♚︎"
        Rank.QUEEN -> "♛︎"
        Rank.JACK -> "♞︎"
        else -> null
    }

/**
 * A face-up card. [enabled] = false greys it out (an illegal play); [selected] gives a
 * blue border, [highlighted] a gold one, and [glow] a soft gold halo (a playable card).
 */
@Composable
fun PlayingCard(
    card: Card,
    modifier: Modifier = Modifier,
    width: Dp = CardWidth,
    enabled: Boolean = true,
    selected: Boolean = false,
    highlighted: Boolean = false,
    glow: Boolean = false,
    highlightColor: Color = ReceivedGold,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(width * 0.12f)
    val borderColor = when {
        selected -> SelectedBlue
        highlighted -> highlightColor
        glow -> ReceivedGold
        else -> Color(0xFFB0A99A)
    }
    val borderWidth = if (selected || highlighted) 3.dp else if (glow) 2.dp else 1.dp
    val scale = width / CardWidth
    val elevation = when {
        selected || highlighted -> 12.dp
        glow -> 8.dp
        else -> 3.dp
    }
    val shadowColor = when {
        glow -> ReceivedGold
        highlighted -> highlightColor
        else -> Color.Black
    }
    Box(
        modifier = modifier
            .size(width, width * CARD_ASPECT)
            .shadow(elevation, shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(CardFace)
            .border(borderWidth, borderColor, shape)
            .semantics {
                contentDescription = card.spokenName()
                if (!enabled) disabled()
            }
            .then(
                if (onClick != null && enabled) {
                    Modifier.clickable(onClickLabel = "Choose", role = Role.Button, onClick = onClick)
                } else Modifier
            ),
    ) {
        val color = card.suit.color
        CornerIndex(card, color, scale, Modifier.padding(start = 4.dp * scale, top = 2.dp * scale))
        CornerIndex(
            card, color, scale,
            Modifier.align(Alignment.BottomEnd).padding(end = 4.dp * scale, bottom = 2.dp * scale).rotate(180f),
        )
        Text(
            card.rank.courtGlyph ?: card.suit.glyph,
            color = color.copy(alpha = if (card.rank.courtGlyph != null) 0.9f else 1f),
            fontSize = (if (card.rank == Rank.ACE) 34.sp else 26.sp) * scale,
            modifier = Modifier.align(Alignment.Center).padding(top = 4.dp * scale).clearAndSetSemantics {},
        )
        if (!enabled) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        }
    }
}

@Composable
private fun CornerIndex(card: Card, color: Color, scale: Float, modifier: Modifier) {
    Column(modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(card.rank.label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp * scale, lineHeight = 14.sp * scale)
        Text(card.suit.glyph, color = color, fontSize = 12.sp * scale, lineHeight = 12.sp * scale)
    }
}

/** Card back: blue diamond lattice with a heart in the middle. */
@Composable
fun CardBack(modifier: Modifier = Modifier, width: Dp = 36.dp) {
    val shape = RoundedCornerShape(width * 0.12f)
    Box(
        modifier = modifier
            .size(width, width * CARD_ASPECT)
            .shadow(2.dp, shape)
            .clip(shape)
            .background(Color.White)
            .padding(width * 0.07f)
            .clip(RoundedCornerShape(width * 0.08f))
            .background(CardBackFace),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / 4f
            val line = Color.White.copy(alpha = 0.18f)
            var x = -size.height
            while (x < size.width + size.height) {
                drawLine(line, Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = 1.5f)
                drawLine(line, Offset(x + size.height, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                x += step
            }
        }
        Text("♥︎", color = Color.White.copy(alpha = 0.75f), fontSize = (width.value * 0.4f).sp)
    }
}

/**
 * The player's hand as a curved fan that always fits the screen.
 *
 * - Selected cards rise; [isLifted] cards (playable on your turn) rise a little and glow.
 * - Whenever [dealKey] changes (a new hand) the cards are dealt in one after another;
 *   a card that arrives later (passed to you) flies in on its own.
 * - When a card leaves, the others slide together.
 */
@Composable
fun HandRow(
    cards: List<Card>,
    modifier: Modifier = Modifier,
    isEnabled: (Card) -> Boolean = { true },
    isSelected: (Card) -> Boolean = { false },
    isHighlighted: (Card) -> Boolean = { false },
    isLifted: (Card) -> Boolean = { false },
    dealKey: Any? = null,
    onCardClick: ((Card) -> Unit)? = null,
) {
    val raise = 26.dp
    val arcDepth = 14.dp
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().height(CardWidth * 1.2f * CARD_ASPECT + raise + arcDepth)) {
        val cardWidth = min(CardWidth * 1.2f, maxWidth / 4.2f)
        val count = cards.size
        // The tilt swings the outer cards' tops outwards, so keep the fan clear of the edges.
        val sideInset = cardWidth * 0.4f
        val step = if (count > 1) min((maxWidth - cardWidth - sideInset * 2) / (count - 1), cardWidth * 0.68f) else 0.dp
        val start = (maxWidth - (cardWidth + step * (count - 1))) / 2
        val half = (count - 1) / 2f
        val maxTilt = minOf(12f, count * 1.1f)
        val centreX = (maxWidth - cardWidth) / 2

        cards.forEachIndexed { index, card ->
            key(card) {
                val t = if (half == 0f) 0f else (index - half) / half
                val selected = isSelected(card)
                val lifted = isLifted(card)
                val x by animateDpAsState(start + step * index, spring(stiffness = 300f), label = "x")
                val tilt by animateFloatAsState(t * maxTilt, label = "tilt")
                val lift by animateDpAsState(
                    when {
                        selected -> 0.dp
                        lifted -> raise - 10.dp
                        else -> raise
                    },
                    spring(dampingRatio = 0.5f, stiffness = 420f),
                    label = "lift",
                )
                val dealt = remember(dealKey) { Animatable(0f) }
                LaunchedEffect(dealKey) {
                    delay(index * 45L)
                    dealt.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                }
                val arcY = arcDepth * (t * t)
                PlayingCard(
                    card = card,
                    width = cardWidth,
                    enabled = isEnabled(card),
                    selected = selected,
                    highlighted = isHighlighted(card),
                    highlightColor = PassedTeal,
                    glow = lifted && !selected,
                    onClick = onCardClick?.let { { it(card) } },
                    modifier = Modifier
                        .offset { IntOffset(x.roundToPx(), (lift + arcY).roundToPx()) }
                        .graphicsLayer {
                            val d = dealt.value
                            // Fly in from the middle of the table, spinning into place.
                            translationX = (1f - d) * with(density) { (centreX - x).toPx() }
                            translationY = (1f - d) * -size.height * 2.5f
                            rotationZ = tilt + (1f - d) * -50f
                            alpha = d
                            transformOrigin = TransformOrigin(0.5f, 1.4f)
                        },
                )
            }
        }
    }
}
