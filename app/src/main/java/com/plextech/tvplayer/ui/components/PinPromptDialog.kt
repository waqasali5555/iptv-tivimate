package com.plextech.tvplayer.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.util.ParentalControlManager

enum class PinPromptMode {
    VERIFY_UNLOCK,
    SET_NEW_PIN,
    CHANGE_PIN,
    DISABLE_PIN
}

/**
 * D-Pad & touch-friendly 4-digit Parental Control PIN dialog supporting both
 * on-screen keypad navigation and physical remote/keyboard numeric keys.
 */
@Composable
fun PinPromptDialog(
    mode: PinPromptMode,
    title: String,
    subtitle: String? = null,
    onVerifyPin: (String) -> Boolean,
    onSetNewPin: (String) -> Boolean,
    onClearPin: (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    // Steps: 0 = verify current (for VERIFY_UNLOCK / CHANGE_PIN / DISABLE_PIN), 1 = enter new, 2 = confirm new
    var step by remember(mode) {
        mutableIntStateOf(if (mode == PinPromptMode.SET_NEW_PIN) 1 else 0)
    }
    var enteredDigits by remember { mutableStateOf("") }
    var pendingNewPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val initialKeyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { initialKeyFocus.requestFocus() }
    }

    val stepHint = when (step) {
        0 -> when (mode) {
            PinPromptMode.CHANGE_PIN -> "Enter current 4-digit PIN"
            PinPromptMode.DISABLE_PIN -> "Enter current PIN to disable"
            else -> subtitle ?: "Enter 4-digit Parental PIN"
        }
        1 -> "Enter new 4-digit PIN"
        else -> "Confirm new 4-digit PIN"
    }

    fun handleDigit(digit: String) {
        if (enteredDigits.length >= ParentalControlManager.PIN_LENGTH) return
        errorMessage = null
        val updated = enteredDigits + digit
        enteredDigits = updated

        if (updated.length == ParentalControlManager.PIN_LENGTH) {
            when (step) {
                0 -> {
                    when (mode) {
                        PinPromptMode.VERIFY_UNLOCK -> {
                            if (onVerifyPin(updated)) {
                                onSuccess()
                            } else {
                                errorMessage = "Incorrect PIN. Try again."
                                enteredDigits = ""
                            }
                        }
                        PinPromptMode.DISABLE_PIN -> {
                            if (onClearPin(updated)) {
                                onSuccess()
                            } else {
                                errorMessage = "Incorrect PIN. Try again."
                                enteredDigits = ""
                            }
                        }
                        PinPromptMode.CHANGE_PIN -> {
                            if (onVerifyPin(updated)) {
                                enteredDigits = ""
                                step = 1
                            } else {
                                errorMessage = "Incorrect current PIN."
                                enteredDigits = ""
                            }
                        }
                        PinPromptMode.SET_NEW_PIN -> Unit
                    }
                }
                1 -> {
                    pendingNewPin = updated
                    enteredDigits = ""
                    step = 2
                }
                2 -> {
                    if (updated == pendingNewPin && onSetNewPin(updated)) {
                        onSuccess()
                    } else {
                        errorMessage = "PINs did not match. Re-enter new PIN."
                        pendingNewPin = ""
                        enteredDigits = ""
                        step = 1
                    }
                }
            }
        }
    }

    fun handleBackspace() {
        errorMessage = null
        if (enteredDigits.isNotEmpty()) {
            enteredDigits = enteredDigits.dropLast(1)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = BrandConfig.ThemeColors.Surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, BrandConfig.ThemeColors.Divider),
            modifier = Modifier
                .width(340.dp)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val digit = keyToDigit(keyEvent.key)
                    when {
                        digit != null -> {
                            handleDigit(digit)
                            true
                        }
                        keyEvent.key == Key.Backspace -> {
                            handleBackspace()
                            true
                        }
                        else -> false
                    }
                }
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = BrandConfig.ThemeColors.Warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        color = BrandConfig.ThemeColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = stepHint,
                    color = BrandConfig.ThemeColors.TextSecondary,
                    fontSize = 13.sp
                )

                // 4 PIN Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    for (idx in 0 until ParentalControlManager.PIN_LENGTH) {
                        val filled = idx < enteredDigits.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(
                                    color = if (filled) BrandConfig.ThemeColors.Primary else BrandConfig.ThemeColors.SurfaceElevated,
                                    shape = CircleShape
                                )
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage!!,
                        color = BrandConfig.ThemeColors.Error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // D-Pad Friendly 3x4 Numeric Keypad
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    rows.forEachIndexed { rowIdx, rowDigits ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowDigits.forEachIndexed { colIdx, digit ->
                                val mod = if (rowIdx == 0 && colIdx == 0) {
                                    Modifier
                                        .weight(1f)
                                        .focusRequester(initialKeyFocus)
                                } else {
                                    Modifier.weight(1f)
                                }
                                PinKeypadButton(
                                    label = digit,
                                    onClick = { handleDigit(digit) },
                                    modifier = mod
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PinKeypadButton(
                            label = "CLR",
                            onClick = {
                                errorMessage = null
                                enteredDigits = ""
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PinKeypadButton(
                            label = "0",
                            onClick = { handleDigit("0") },
                            modifier = Modifier.weight(1f)
                        )
                        PinKeypadIconButton(
                            onClick = ::handleBackspace,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                PinKeypadButton(
                    label = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PinKeypadButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1.0f, label = "pinBtnScale")

    Surface(
        onClick = onClick,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
        ),
        modifier = modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = BrandConfig.ThemeColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PinKeypadIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1.0f, label = "pinIconScale")

    Surface(
        onClick = onClick,
        color = if (focused) BrandConfig.ThemeColors.FocusSurface else BrandConfig.ThemeColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) BrandConfig.ThemeColors.FocusBorder else BrandConfig.ThemeColors.Divider
        ),
        modifier = modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Backspace",
                tint = BrandConfig.ThemeColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun keyToDigit(key: Key): String? = when (key) {
    Key.Zero, Key.NumPad0 -> "0"
    Key.One, Key.NumPad1 -> "1"
    Key.Two, Key.NumPad2 -> "2"
    Key.Three, Key.NumPad3 -> "3"
    Key.Four, Key.NumPad4 -> "4"
    Key.Five, Key.NumPad5 -> "5"
    Key.Six, Key.NumPad6 -> "6"
    Key.Seven, Key.NumPad7 -> "7"
    Key.Eight, Key.NumPad8 -> "8"
    Key.Nine, Key.NumPad9 -> "9"
    else -> null
}
