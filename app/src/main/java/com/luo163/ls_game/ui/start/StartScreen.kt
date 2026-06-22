package com.luo163.ls_game.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luo163.ls_game.R
import com.luo163.ls_game.model.PlayerGender
import com.luo163.ls_game.model.PlayerProfile
import com.luo163.ls_game.ui.theme.GameAccent
import com.luo163.ls_game.ui.theme.GameBackgroundDark
import com.luo163.ls_game.ui.theme.GameBackgroundLight
import com.luo163.ls_game.ui.theme.GameCard
import com.luo163.ls_game.ui.theme.GameCardSelected
import com.luo163.ls_game.ui.theme.GamePrimary
import com.luo163.ls_game.ui.theme.GameTextSecondary
import com.luo163.ls_game.ui.theme.Ls_gameTheme

private const val MAX_NAME_LENGTH = 12

@Composable
fun StartScreen(
    onStartGame: (PlayerProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var selectedGender by rememberSaveable { mutableStateOf<PlayerGender?>(null) }
    var showNameError by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val trimmedName = name.trim()
    val canStart = trimmedName.isNotEmpty() && selectedGender != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(GameBackgroundDark, GameBackgroundLight),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.game_title),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    letterSpacing = 2.sp,
                ),
                color = Color.White,
            )
            Text(
                text = stringResource(R.string.game_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = GameTextSecondary,
                modifier = Modifier.padding(top = 8.dp, bottom = 40.dp),
            )

            Text(
                text = stringResource(R.string.label_player_name),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { input ->
                    if (input.length <= MAX_NAME_LENGTH) {
                        name = input
                        showNameError = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = stringResource(R.string.hint_player_name),
                        color = GameTextSecondary,
                    )
                },
                singleLine = true,
                isError = showNameError,
                supportingText = {
                    if (showNameError) {
                        Text(stringResource(R.string.error_name_empty))
                    } else {
                        Text(
                            text = "${trimmedName.length}/$MAX_NAME_LENGTH",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                            color = GameTextSecondary,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() },
                ),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = GamePrimary,
                    unfocusedBorderColor = GameCard,
                    cursorColor = GameAccent,
                    focusedContainerColor = GameCard.copy(alpha = 0.5f),
                    unfocusedContainerColor = GameCard.copy(alpha = 0.3f),
                ),
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.label_gender),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                GenderOption(
                    gender = PlayerGender.MALE,
                    icon = "♂",
                    isSelected = selectedGender == PlayerGender.MALE,
                    onClick = { selectedGender = PlayerGender.MALE },
                    modifier = Modifier.weight(1f),
                )
                GenderOption(
                    gender = PlayerGender.FEMALE,
                    icon = "♀",
                    isSelected = selectedGender == PlayerGender.FEMALE,
                    onClick = { selectedGender = PlayerGender.FEMALE },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(40.dp))

            Button(
                onClick = {
                    if (trimmedName.isEmpty()) {
                        showNameError = true
                        return@Button
                    }
                    val gender = selectedGender ?: return@Button
                    onStartGame(PlayerProfile(name = trimmedName, gender = gender))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = canStart,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GamePrimary,
                    contentColor = Color.White,
                    disabledContainerColor = GameCard,
                    disabledContentColor = GameTextSecondary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.action_start_game),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun GenderOption(
    gender: PlayerGender,
    icon: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = if (isSelected) GameCardSelected else GameCard.copy(alpha = 0.4f)
    val borderColor = if (isSelected) GameAccent else GameCard

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = icon,
            fontSize = 32.sp,
            color = if (isSelected) GameAccent else Color.White,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = gender.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = if (isSelected) Color.White else GameTextSecondary,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun StartScreenPreview() {
    Ls_gameTheme(darkTheme = true, dynamicColor = false) {
        StartScreen(onStartGame = {})
    }
}
