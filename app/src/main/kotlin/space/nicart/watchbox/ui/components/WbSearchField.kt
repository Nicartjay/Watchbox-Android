package space.nicart.watchbox.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.wb

/**
 * Stadium-pill elevated cinema search bar (matching Apple TV / Hulu / iOS Search).
 *
 * Preserves the non-editing TV D-pad button guard so the remote never gets trapped inside the IME.
 */
@Composable
fun WbSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
    showSearchIcon: Boolean = true,
    imeAction: ImeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    val visualTransformation = remember(keyboardType) { textFieldVisualTransformation(keyboardType) }
    val isPassword = keyboardType == KeyboardType.Password || keyboardType == KeyboardType.NumberPassword
    val pillShape = RoundedCornerShape(999.dp)

    var editing by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    if (metrics.isFocusDriven && !editing) {
        WbSearchFieldButton(
            value = visualTransformation.filter(AnnotatedString(value)).text.text,
            placeholder = placeholder,
            showSearchIcon = showSearchIcon,
            onClick = { editing = true },
            modifier = modifier,
        )
        return
    }

    LaunchedEffect(editing) {
        if (editing) runCatching { focusRequester.requestFocus() }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(text = placeholder, color = tokens.colors.textMuted)
        },
        leadingIcon = if (showSearchIcon) {
            {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = tokens.colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            null
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = tokens.colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        singleLine = true,
        visualTransformation = visualTransformation,
        shape = pillShape,
        keyboardOptions = KeyboardOptions(
            imeAction = imeAction,
            keyboardType = keyboardType,
            autoCorrectEnabled = if (isPassword) false else null,
        ),
        keyboardActions = KeyboardActions(
            onSearch = {
                onSubmit?.invoke()
                editing = false
                focusManager.clearFocus()
            },
            onDone = {
                onSubmit?.invoke()
                editing = false
                focusManager.clearFocus()
            },
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = tokens.colors.surfaceContainerLow,
            unfocusedContainerColor = tokens.colors.surfaceContainerLow,
            focusedBorderColor = tokens.colors.accent,
            unfocusedBorderColor = tokens.colors.borderDefault,
            focusedTextColor = tokens.colors.textPrimary,
            unfocusedTextColor = tokens.colors.textPrimary,
            cursorColor = tokens.colors.accent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        if (onSubmit == null) return@onPreviewKeyEvent false
                        onSubmit()
                        editing = false
                        focusManager.clearFocus()
                        true
                    }

                    Key.Back, Key.Escape, Key.DirectionUp -> {
                        editing = false
                        focusManager.clearFocus()
                        event.key != Key.Back
                    }

                    else -> false
                }
            },
    )
}

internal fun textFieldVisualTransformation(keyboardType: KeyboardType): VisualTransformation =
    when (keyboardType) {
        KeyboardType.Password, KeyboardType.NumberPassword -> PasswordVisualTransformation()
        else -> VisualTransformation.None
    }

@Composable
private fun WbSearchFieldButton(
    value: String,
    placeholder: String,
    showSearchIcon: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .adaptiveFocus(interaction, pillShape, scale = false)
            .clip(pillShape)
            .background(tokens.colors.surfaceContainerHigh)
            .border(0.75.dp, tokens.colors.borderDefault, pillShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showSearchIcon) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = tokens.colors.textSecondary,
            )
        }
        Text(
            text = value.ifBlank { placeholder },
            style = MaterialTheme.typography.titleMedium,
            color = if (value.isBlank()) tokens.colors.textMuted else tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
