package space.nicart.watchbox.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import space.nicart.watchbox.core.ui.wb

/**
 * Rounded search input.
 *
 * Extracted because the same field is now needed on the search page, the
 * extension list and the per-source browse screen. Duplicating the colour recipe
 * a third time would let the three drift apart, which is exactly the kind of
 * inconsistency that looks like a bug rather than a style choice.
 *
 * [onSubmit] is optional: filter-as-you-type callers (the extension list) have
 * nothing to submit, while network-backed callers need an explicit search action
 * on the keyboard.
 */
@Composable
fun WbSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
    /** Set false when reused as a plain text field rather than a search box. */
    showSearchIcon: Boolean = true,
    imeAction: ImeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val tokens = MaterialTheme.wb
    val metrics = LocalLayoutMetrics.current
    val visualTransformation = remember(keyboardType) { textFieldVisualTransformation(keyboardType) }
    val isPassword = keyboardType == KeyboardType.Password || keyboardType == KeyboardType.NumberPassword

    /**
     * True once the user has asked to type.
     *
     * On a television the field must not be editable until then. A focused TextField
     * raises the IME, and the IME consumes every D-pad press - the remote then appears to
     * move only keyboard keys, and nothing else on the screen can be reached. Since this
     * field is usually the first focusable item on its screen, the initial focus claim
     * would otherwise open the keyboard on entry, every time.
     */
    var editing by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    if (metrics.isFocusDriven && !editing) {
        WbSearchFieldButton(
            // A TV's closed/focusable preview must not expose an unsubmitted password.
            value = visualTransformation.filter(AnnotatedString(value)).text.text,
            placeholder = placeholder,
            showSearchIcon = showSearchIcon,
            onClick = { editing = true },
            modifier = modifier,
        )
        return
    }

    // Requested only after the user opened the field, so the keyboard never appears
    // unbidden.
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
                    tint = tokens.colors.textMuted,
                )
            }
        } else {
            null
        },
        trailingIcon = {
            // Only present when there is something to clear, so the field does
            // not carry a dead control.
            if (value.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = tokens.colors.textMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onValueChange("") },
                )
            }
        },
        singleLine = true,
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(
            imeAction = imeAction,
            keyboardType = keyboardType,
            autoCorrectEnabled = if (isPassword) false else null,
        ),
        keyboardActions = KeyboardActions(
            onSearch = {
                onSubmit?.invoke()
                // Closed on submit so the results are reachable without first having to
                // escape the field.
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
            focusedContainerColor = tokens.colors.surfaceElevated,
            unfocusedContainerColor = tokens.colors.surfaceCard,
            focusedBorderColor = tokens.colors.accent.copy(alpha = 0.72f),
            unfocusedBorderColor = tokens.colors.borderSubtle,
            focusedTextColor = tokens.colors.textPrimary,
            unfocusedTextColor = tokens.colors.textPrimary,
            cursorColor = tokens.colors.accent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                // KeyDown, not KeyUp: a TextField consumes directional keys on KeyDown,
                // so a KeyUp-gated handler never runs.
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        if (onSubmit == null) return@onPreviewKeyEvent false
                        // Consume hardware Enter so the TextField does not also
                        // dispatch an IME action and submit the same code twice.
                        onSubmit()
                        editing = false
                        focusManager.clearFocus()
                        true
                    }

                    // Both give the field back, so focus is never trapped in it.
                    Key.Back, Key.Escape, Key.DirectionUp -> {
                        editing = false
                        focusManager.clearFocus()
                        // Back is not consumed: swallowing it would stop the next press
                        // leaving the screen.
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

/**
 * The closed state of a search field on a focus-driven device.
 *
 * A plain focusable row that looks like the field it replaces, so the screen reads the
 * same whether or not the keyboard is open.
 */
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, RoundedCornerShape(12.dp), scale = false)
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.colors.surfaceCard)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showSearchIcon) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = tokens.colors.textMuted,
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
