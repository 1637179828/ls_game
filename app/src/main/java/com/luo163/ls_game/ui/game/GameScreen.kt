package com.luo163.ls_game.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.luo163.ls_game.R
import com.luo163.ls_game.engine.GameInput
import com.luo163.ls_game.engine.combat.HealthConfig
import com.luo163.ls_game.model.PlayerProfile
import com.luo163.ls_game.ui.theme.GameAccent
import com.luo163.ls_game.ui.theme.GameBackgroundDark
import com.luo163.ls_game.ui.theme.GamePrimary
import com.luo163.ls_game.ui.theme.GameTextSecondary
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

@Composable
fun GameScreen(
    profile: PlayerProfile,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gameInput = remember { GameInput() }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { GameContainerView(it, gameInput) },
            modifier = Modifier.fillMaxSize(),
        )

        GameHudOverlay(
            profile = profile,
            gameInput = gameInput,
            onBack = onBack,
            modifier = Modifier.zIndex(10f),
        )
    }
}

@Composable
private fun GameHudOverlay(
    profile: PlayerProfile,
    gameInput: GameInput,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var gameTime by remember { mutableStateOf("07:00") }
    var isNight by remember { mutableStateOf(false) }
    var health by remember { mutableStateOf(HealthConfig.MAX_HEALTH) }
    var maxHealth by remember { mutableStateOf(HealthConfig.MAX_HEALTH) }
    var damageFlashAlpha by remember { mutableFloatStateOf(0f) }
    var floatingDelta by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(gameInput) {
        while (true) {
            gameTime = gameInput.gameTimeText
            isNight = gameInput.isNight
            health = gameInput.playerHealth
            maxHealth = gameInput.playerMaxHealth
            damageFlashAlpha = gameInput.damageFlashAlpha
            val delta = gameInput.healthDelta
            if (delta != 0) {
                floatingDelta = delta
            }
            delay(100)
        }
    }

    LaunchedEffect(floatingDelta) {
        if (floatingDelta != null) {
            delay(900)
            floatingDelta = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (damageFlashAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFF0000).copy(alpha = damageFlashAlpha * 0.35f)),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Text(
                    text = stringResource(R.string.action_back_to_start),
                    color = Color.White,
                )
            }

            GameClockDisplay(
                time = gameTime,
                isNight = isNight,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            Column(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                HealthHeartBar(
                    health = health,
                    maxHealth = maxHealth,
                )
                floatingDelta?.let { delta ->
                    Text(
                        text = if (delta > 0) "+$delta" else "$delta",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (delta > 0) Color(0xFF7CFC7C) else Color(0xFFFF6B6B),
                    )
                }
                Text(
                    text = stringResource(R.string.label_health, health, maxHealth),
                    style = MaterialTheme.typography.bodySmall,
                    color = GameTextSecondary,
                )
                Text(
                    text = profile.gender.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = GameTextSecondary,
                )
            }
        }

        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 2.dp)
                    .background(Color.White.copy(alpha = 0.9f)),
            )
            Box(
                modifier = Modifier
                    .size(width = 2.dp, height = 16.dp)
                    .background(Color.White.copy(alpha = 0.9f)),
            )
        }

        LeftMoveJoystick(
            gameInput = gameInput,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.5f)
                .fillMaxHeight(0.75f),
        )

        RightLookPad(
            gameInput = gameInput,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(0.5f)
                .fillMaxHeight(0.75f),
        )

        ActionButton(
            label = stringResource(R.string.action_jump),
            accent = true,
            onClick = { gameInput.requestJump() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp),
        )

        Text(
            text = stringResource(R.string.control_hint),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = GameTextSecondary.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun HealthHeartBar(
    health: Int,
    maxHealth: Int,
    modifier: Modifier = Modifier,
) {
    val heartCount = maxHealth / 2
    val isCritical = health <= maxHealth * HealthConfig.CRITICAL_HEALTH_RATIO
    val fullColor = if (isCritical) Color(0xFFFF4444) else Color(0xFFFF6B6B)
    val emptyColor = Color(0xFF555555)

    Row(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(heartCount) { index ->
            val heartHp = health - index * 2
            val symbol = if (heartHp >= 1) "♥" else "♡"
            val color = when {
                heartHp >= 2 -> fullColor
                heartHp == 1 -> fullColor.copy(alpha = 0.55f)
                else -> emptyColor
            }
            Text(
                text = symbol,
                fontSize = 16.sp,
                color = color,
            )
        }
    }
}

@Composable
private fun GameClockDisplay(
    time: String,
    isNight: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = time,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = 1.sp,
            ),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (isNight) "🌙 夜晚" else "☀ 白天",
            style = MaterialTheme.typography.labelMedium,
            color = if (isNight) Color(0xFFB0C4FF) else Color(0xFFFFE082),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RightLookPad(
    gameInput: GameInput,
    modifier: Modifier = Modifier,
) {
    val addLook = rememberUpdatedState { dx: Float, dy: Float ->
        gameInput.addLookDelta(dx, dy)
    }

    Box(
        modifier = modifier.pointerInput(gameInput) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                addLook.value(dragAmount.x, dragAmount.y)
            }
        },
    )
}

@Composable
private fun LeftMoveJoystick(
    gameInput: GameInput,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }
    var anchorX by remember { mutableFloatStateOf(0f) }
    var anchorY by remember { mutableFloatStateOf(0f) }
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }
    val setMove = rememberUpdatedState { forward: Float, right: Float ->
        gameInput.setMove(forward, right)
    }
    val maxRadius = 72f

    Box(
        modifier = modifier.pointerInput(gameInput) {
            val anchor = FloatArray(2)
            val knob = FloatArray(2)

            fun calcAndSend() {
                val dx = knob[0] - anchor[0]
                val dy = knob[1] - anchor[1]
                val distance = sqrt(dx * dx + dy * dy)
                val clampedDist = distance.coerceAtMost(maxRadius)
                val angle = atan2(dy, dx)
                val normX = cos(angle) * clampedDist / maxRadius
                val normY = sin(angle) * clampedDist / maxRadius
                setMove.value(-normY, -normX)
            }

            detectDragGestures(
                onDragStart = { offset ->
                    active = true
                    anchor[0] = offset.x
                    anchor[1] = offset.y
                    knob[0] = offset.x
                    knob[1] = offset.y
                    anchorX = offset.x
                    anchorY = offset.y
                    knobX = offset.x
                    knobY = offset.y
                    calcAndSend()
                },
                onDrag = { change, _ ->
                    change.consume()
                    knob[0] = change.position.x
                    knob[1] = change.position.y
                    knobX = change.position.x
                    knobY = change.position.y
                    calcAndSend()
                },
                onDragEnd = {
                    active = false
                    setMove.value(0f, 0f)
                },
                onDragCancel = {
                    active = false
                    setMove.value(0f, 0f)
                },
            )
        },
    ) {
        if (active) {
            val dx = knobX - anchorX
            val dy = knobY - anchorY
            val dist = sqrt(dx * dx + dy * dy).coerceAtMost(maxRadius)
            val angle = atan2(dy, dx)
            val drawKnobX = (anchorX + cos(angle) * dist - maxRadius).roundToInt()
            val drawKnobY = (anchorY + sin(angle) * dist - maxRadius).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset((anchorX - maxRadius).roundToInt(), (anchorY - maxRadius).roundToInt()) }
                    .size((maxRadius * 2).dp)
                    .clip(CircleShape)
                    .background(GameBackgroundDark.copy(alpha = 0.4f)),
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(drawKnobX, drawKnobY) }
                    .size((maxRadius * 0.72f).dp)
                    .clip(CircleShape)
                    .background(GamePrimary.copy(alpha = 0.9f)),
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 24.dp)
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(GameBackgroundDark.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(GamePrimary.copy(alpha = 0.85f)),
                )
            }
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    onClick: () -> Unit,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 140.dp, height = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (accent) GameAccent.copy(alpha = 0.88f)
                else GamePrimary.copy(alpha = 0.85f),
            )
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (accent) GameBackgroundDark else Color.White,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
    }
}
