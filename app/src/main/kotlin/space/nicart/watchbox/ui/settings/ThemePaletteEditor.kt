package space.nicart.watchbox.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.nicart.watchbox.core.ui.AppTheme
import space.nicart.watchbox.core.ui.CustomThemePalette
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.buildDarkPalette
import space.nicart.watchbox.core.ui.formatHexColor
import space.nicart.watchbox.core.ui.paletteForPreview
import space.nicart.watchbox.core.ui.parseColorHuntPalette
import space.nicart.watchbox.core.ui.parseHexColor
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import java.util.UUID

/**
 * Color Hunt-inspired multi-color palette gallery + user custom palettes bar.
 */
@Composable
internal fun PaletteGallerySection(
    activeTheme: AppTheme,
    customPalettes: List<CustomThemePalette>,
    activeCustomPaletteId: String?,
    onSelectPreset: (AppTheme) -> Unit,
    onSelectCustom: (CustomThemePalette) -> Unit,
    onCreateCustom: () -> Unit,
    onEditCustom: (CustomThemePalette) -> Unit,
    onDeleteCustom: (CustomThemePalette) -> Unit,
) {
    val tokens = MaterialTheme.wb
    val activeCustom = remember(customPalettes, activeCustomPaletteId) {
        customPalettes.firstOrNull { it.id == activeCustomPaletteId } ?: customPalettes.firstOrNull()
    }
    val activeSwatches = if (activeTheme == AppTheme.CUSTOM && activeCustom != null) {
        activeCustom.swatches
    } else {
        activeTheme.swatches
    }
    val activeName = if (activeTheme == AppTheme.CUSTOM && activeCustom != null) {
        activeCustom.name
    } else {
        activeTheme.label
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Active palette summary strip with its 4 hex swatches and quick customize action.
        ActivePaletteBanner(
            name = activeName,
            swatches = activeSwatches,
            onCreateCustom = onCreateCustom,
        )

        // Curated popular palettes from Color Hunt.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "POPULAR PALETTES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.9.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = tokens.colors.textMuted,
                )
                Text(
                    text = "Color Hunt",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(AppTheme.presets, key = { it.name }) { preset ->
                    PaletteCard(
                        name = preset.label,
                        swatches = preset.swatches,
                        selected = activeTheme == preset,
                        onClick = { onSelectPreset(preset) },
                    )
                }
            }
        }

        // User-created custom palettes + Add new button.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "YOUR PALETTES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.9.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = tokens.colors.textMuted,
                )
                if (customPalettes.isNotEmpty()) {
                    Text(
                        text = "${customPalettes.size} saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "create-custom") {
                    CreatePaletteCard(onClick = onCreateCustom)
                }
                items(customPalettes, key = { it.id }) { custom ->
                    PaletteCard(
                        name = custom.name,
                        swatches = custom.swatches,
                        selected = activeTheme == AppTheme.CUSTOM && activeCustom?.id == custom.id,
                        onClick = { onSelectCustom(custom) },
                        onEdit = { onEditCustom(custom) },
                        onDelete = { onDeleteCustom(custom) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivePaletteBanner(
    name: String,
    swatches: List<Long>,
    onCreateCustom: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val btnInteraction = rememberFocusInteraction()
    val bannerShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .background(tokens.colors.surface)
            .border(1.dp, tokens.colors.borderSubtle, bannerShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ACTIVE PALETTE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = tokens.colors.accent,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val btnShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .adaptiveFocus(btnInteraction, btnShape, scale = false)
                    .clip(btnShape)
                    .background(tokens.colors.accent.copy(alpha = 0.16f))
                    .border(1.dp, tokens.colors.accent.copy(alpha = 0.36f), btnShape)
                    .clickable(
                        interactionSource = btnInteraction,
                        indication = LocalIndication.current,
                        onClick = onCreateCustom,
                    )
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Customize",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.accent,
                )
            }
        }

        // 4 live palette swatches with hex tags.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            swatches.take(4).forEachIndexed { idx, argb ->
                val color = Color(argb)
                val ink = if (color.luminance() > 0.42f) Color(0xFF101114) else Color.White
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(color)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatHexColor(argb),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = ink.copy(alpha = 0.90f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Color Hunt-style 4-color band card with active badge and optional edit/delete actions. */
@Composable
private fun PaletteCard(
    name: String,
    swatches: List<Long>,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val accent = Color(swatches.getOrElse(2) { 0xFFFFFFFFL })
    val onAccent = if (accent.luminance() > 0.40f) Color(0xFF101114) else Color.White

    Column(
        modifier = Modifier
            .width(118.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else tokens.colors.borderSubtle,
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Color Hunt 4-band visual swatch stack.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(9.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(9.dp)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val weights = listOf(1.35f, 1.05f, 1.0f, 0.72f)
                swatches.take(4).forEachIndexed { index, argb ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(weights.getOrElse(index) { 1f })
                            .background(Color(argb)),
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        // Full-width palette name so custom action icons never clip the title.
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) tokens.colors.textPrimary else tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )

        if (onEdit != null || onDelete != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (onEdit != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(7.dp))
                            .clickable(onClick = onEdit)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit palette",
                            tint = tokens.colors.textSecondary,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = tokens.colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
                if (onDelete != null) {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(tokens.colors.danger.copy(alpha = 0.14f))
                            .border(1.dp, tokens.colors.danger.copy(alpha = 0.28f), RoundedCornerShape(7.dp))
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete palette",
                            tint = tokens.colors.danger,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePaletteCard(onClick: () -> Unit) {
    val tokens = MaterialTheme.wb
    val interaction = rememberFocusInteraction()
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .width(118.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(tokens.colors.accent.copy(alpha = 0.08f))
            .border(1.dp, tokens.colors.accent.copy(alpha = 0.36f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tokens.colors.surfaceCard),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(tokens.colors.accent.copy(alpha = 0.18f))
                    .border(1.dp, tokens.colors.accent.copy(alpha = 0.36f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Create custom palette",
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = "New Palette",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Full-featured custom palette creator & editor modal.
 *
 * Lets users paste any Color Hunt URL or 4 hex codes, pick colors via HSV sliders,
 * tap quick swatches, or enter exact `#RRGGBB` values with a live WatchBox UI preview.
 */
@Composable
internal fun CustomPaletteEditorDialog(
    initial: CustomThemePalette?,
    seedSwatches: List<Long> = listOf(0xFF14181E, 0xFF222831, 0xFF00ADB5, 0xFFEEEEEE),
    onSave: (CustomThemePalette) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val focusManager = LocalFocusManager.current
    // Remember the generated ID across recompositions so dragging sliders never resets editor state.
    val base = remember(initial) {
        initial ?: CustomThemePalette(
            id = "custom-${UUID.randomUUID()}",
            name = "My Palette",
            background = seedSwatches.getOrElse(0) { 0xFF14181E },
            surface = seedSwatches.getOrElse(1) { 0xFF222831 },
            accent = seedSwatches.getOrElse(2) { 0xFF00ADB5 },
            highlight = seedSwatches.getOrElse(3) { 0xFFEEEEEE },
        )
    }

    var name by remember(base.id) { mutableStateOf(base.name) }
    var bgColor by remember(base.id) { mutableLongStateOf(base.background) }
    var surfaceColor by remember(base.id) { mutableLongStateOf(base.surface) }
    var accentColor by remember(base.id) { mutableLongStateOf(base.accent) }
    var highlightColor by remember(base.id) { mutableLongStateOf(base.highlight) }
    var selectedSlot by remember(base.id) { mutableIntStateOf(2) } // Start on Accent for immediate impact

    var importText by remember(base.id) { mutableStateOf("") }
    var importFeedback by remember(base.id) { mutableStateOf<String?>(null) }

    fun slotColor(slot: Int): Long = when (slot) {
        0 -> bgColor
        1 -> surfaceColor
        2 -> accentColor
        else -> highlightColor
    }

    fun currentSlotColor(): Long = slotColor(selectedSlot)

    fun updateSlotColor(newColor: Long) {
        when (selectedSlot) {
            0 -> bgColor = newColor
            1 -> surfaceColor = newColor
            2 -> accentColor = newColor
            else -> highlightColor = newColor
        }
    }

    var hexDraft by remember(base.id) { mutableStateOf(formatHexColor(slotColor(2))) }

    val startHsv = remember(base.id) {
        FloatArray(3).also { AndroidColor.colorToHSV((slotColor(2) and 0xFFFFFFFFL).toInt(), it) }
    }
    var hue by remember(base.id) { mutableFloatStateOf(startHsv[0]) }
    var sat by remember(base.id) { mutableFloatStateOf(startHsv[1]) }
    var value by remember(base.id) { mutableFloatStateOf(startHsv[2]) }

    fun syncControlsFromColor(color: Long) {
        hexDraft = formatHexColor(color)
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV((color and 0xFFFFFFFFL).toInt(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
    }

    fun selectSlot(slot: Int) {
        selectedSlot = slot
        syncControlsFromColor(slotColor(slot))
    }

    fun applyExternalSlotColor(color: Long) {
        updateSlotColor(color)
        syncControlsFromColor(color)
    }

    fun applyHsv(h: Float, s: Float, v: Float) {
        hue = h
        sat = s
        value = v
        val rgb = AndroidColor.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0x00FFFFFFL
        val argb = 0xFF000000L or rgb
        updateSlotColor(argb)
        hexDraft = formatHexColor(argb)
    }

    val previewPalette = remember(bgColor, surfaceColor, accentColor, highlightColor) {
        buildDarkPalette(bgColor, surfaceColor, accentColor, highlightColor)
    }
    val dialogShape = RoundedCornerShape(18.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(dialogShape)
                .background(tokens.colors.surfaceDialog)
                .border(1.dp, tokens.colors.borderStrong, dialogShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(previewPalette.secondary).copy(alpha = 0.18f))
                            .border(
                                1.dp,
                                Color(previewPalette.secondary).copy(alpha = 0.36f),
                                RoundedCornerShape(10.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = Color(previewPalette.secondary),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initial == null) "Create Custom Palette" else "Edit Palette",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                        )
                        Text(
                            text = "Paste a Color Hunt link or craft 4 colors",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                        )
                    }
                    val closeInteraction = rememberFocusInteraction()
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .adaptiveFocus(closeInteraction, RoundedCornerShape(10.dp), scale = false)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = LocalIndication.current,
                                onClick = onDismiss,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = tokens.colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Live WatchBox UI preview rendered using the edited 4-color palette.
                LivePalettePreviewCard(
                    paletteName = name.ifBlank { "My Palette" },
                    palette = previewPalette,
                )

                // Color Hunt URL / 4-Hex quick import
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "IMPORT FROM COLOR HUNT OR HEX",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = tokens.colors.textMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = importText,
                            onValueChange = {
                                importText = it
                                importFeedback = null
                            },
                            placeholder = {
                                Text(
                                    text = "colorhunt.co/palette/... or 4 hexes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tokens.colors.surfaceCard,
                                unfocusedContainerColor = tokens.colors.surfaceCard,
                                focusedBorderColor = tokens.colors.accent,
                                unfocusedBorderColor = tokens.colors.borderSubtle,
                                focusedTextColor = tokens.colors.textPrimary,
                                unfocusedTextColor = tokens.colors.textPrimary,
                                cursorColor = tokens.colors.accent,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    val parsed = parseColorHuntPalette(importText)
                                    if (parsed != null) {
                                        bgColor = parsed[0]
                                        surfaceColor = parsed[1]
                                        accentColor = parsed[2]
                                        highlightColor = parsed[3]
                                        syncControlsFromColor(parsed[selectedSlot])
                                        importFeedback = "Imported 4 colors"
                                    } else {
                                        importFeedback = "Paste a Color Hunt URL or 4 hex codes"
                                    }
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        val importInteraction = rememberFocusInteraction()
                        Box(
                            modifier = Modifier
                                .adaptiveFocus(importInteraction, RoundedCornerShape(10.dp), scale = false)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.colors.surfaceCard)
                                .border(1.dp, tokens.colors.borderStrong, RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = importInteraction,
                                    indication = LocalIndication.current,
                                ) {
                                    focusManager.clearFocus()
                                    val parsed = parseColorHuntPalette(importText)
                                    if (parsed != null) {
                                        bgColor = parsed[0]
                                        surfaceColor = parsed[1]
                                        accentColor = parsed[2]
                                        highlightColor = parsed[3]
                                        syncControlsFromColor(parsed[selectedSlot])
                                        importFeedback = "Imported 4 colors"
                                    } else {
                                        importFeedback = "Paste a Color Hunt URL or 4 hex codes"
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = tokens.colors.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Apply",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.colors.textPrimary,
                                )
                            }
                        }
                    }
                    importFeedback?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (msg.startsWith("Imported")) tokens.colors.success else tokens.colors.warning,
                        )
                    }
                }

                // Palette name
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    label = { Text("Palette Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = tokens.colors.surfaceCard,
                        unfocusedContainerColor = tokens.colors.surfaceCard,
                        focusedBorderColor = tokens.colors.accent,
                        unfocusedBorderColor = tokens.colors.borderSubtle,
                        focusedTextColor = tokens.colors.textPrimary,
                        unfocusedTextColor = tokens.colors.textPrimary,
                        focusedLabelColor = tokens.colors.accent,
                        unfocusedLabelColor = tokens.colors.textMuted,
                        cursorColor = tokens.colors.accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                // 4 Slot Selector
                val slotLabels = listOf("Canvas", "Surface", "Accent", "Highlight")
                val slotColors = listOf(bgColor, surfaceColor, accentColor, highlightColor)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    slotLabels.forEachIndexed { idx, label ->
                        val isSelected = selectedSlot == idx
                        val slotShape = RoundedCornerShape(10.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(slotShape)
                                .background(
                                    if (isSelected) tokens.colors.surfaceCard else tokens.colors.surface,
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) tokens.colors.accent else tokens.colors.borderSubtle,
                                    shape = slotShape,
                                )
                                .clickable { selectSlot(idx) }
                                .padding(7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(slotColors[idx]))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp)),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) tokens.colors.textPrimary else tokens.colors.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Active Slot Editor (Hex + HSV sliders + Quick Swatches)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.colors.surfaceCard)
                        .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(currentSlotColor()))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(9.dp)),
                        )
                        OutlinedTextField(
                            value = hexDraft,
                            onValueChange = { raw ->
                                if (raw.length <= 7) {
                                    hexDraft = raw.uppercase()
                                    parseHexColor(raw)?.let { parsed ->
                                        updateSlotColor(parsed)
                                        val hsv = FloatArray(3)
                                        AndroidColor.colorToHSV((parsed and 0xFFFFFFFFL).toInt(), hsv)
                                        hue = hsv[0]
                                        sat = hsv[1]
                                        value = hsv[2]
                                    }
                                }
                            },
                            label = { Text("${slotLabels[selectedSlot]} Hex") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = tokens.colors.surface,
                                unfocusedContainerColor = tokens.colors.surface,
                                focusedBorderColor = tokens.colors.accent,
                                unfocusedBorderColor = tokens.colors.borderSubtle,
                                focusedTextColor = tokens.colors.textPrimary,
                                unfocusedTextColor = tokens.colors.textPrimary,
                                focusedLabelColor = tokens.colors.accent,
                                unfocusedLabelColor = tokens.colors.textMuted,
                                cursorColor = tokens.colors.accent,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Hue slider — if starting from a greyscale swatch, lift saturation so color changes immediately.
                    ColorChannelSlider(
                        label = "Hue",
                        value = hue,
                        range = 0f..360f,
                        gradient = listOf(
                            Color.Red, Color.Yellow, Color.Green, Color.Cyan,
                            Color.Blue, Color.Magenta, Color.Red,
                        ),
                        onValueChange = { newHue ->
                            val effectiveSat = if (sat < 0.05f) 0.72f else sat
                            val effectiveVal = if (value < 0.15f) 0.55f else value
                            applyHsv(newHue, effectiveSat, effectiveVal)
                        },
                    )
                    // Saturation slider
                    val fullHueColor = remember(hue) {
                        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, value.coerceAtLeast(0.3f))))
                    }
                    ColorChannelSlider(
                        label = "Saturation",
                        value = sat,
                        range = 0f..1f,
                        gradient = listOf(Color(0xFF808080), fullHueColor),
                        onValueChange = { applyHsv(hue, it, value) },
                    )
                    // Brightness slider
                    val brightHueColor = remember(hue, sat) {
                        Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, 1f)))
                    }
                    ColorChannelSlider(
                        label = "Brightness",
                        value = value,
                        range = 0.03f..1f,
                        gradient = listOf(Color(0xFF0A0A0D), brightHueColor),
                        onValueChange = { applyHsv(hue, sat, it) },
                    )

                    // Curated quick-pick swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val quickSwatches = if (selectedSlot <= 1) DARK_QUICK_SWATCHES else ACCENT_QUICK_SWATCHES
                        quickSwatches.forEach { argb ->
                            val swatchShape = RoundedCornerShape(7.dp)
                            val isMatch = currentSlotColor() == argb
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                                    .clip(swatchShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isMatch) 2.dp else 1.dp,
                                        color = if (isMatch) Color.White else Color.White.copy(alpha = 0.16f),
                                        shape = swatchShape,
                                    )
                                    .clickable { applyExternalSlotColor(argb) },
                            )
                        }
                    }
                }

                // Footer buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val cancelInteraction = rememberFocusInteraction()
                    val saveInteraction = rememberFocusInteraction()
                    val btnShape = RoundedCornerShape(12.dp)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .adaptiveFocus(cancelInteraction, btnShape, scale = false)
                            .clip(btnShape)
                            .background(tokens.colors.surfaceCard)
                            .border(1.dp, tokens.colors.borderSubtle, btnShape)
                            .clickable(
                                interactionSource = cancelInteraction,
                                indication = LocalIndication.current,
                                onClick = onDismiss,
                            )
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.colors.textSecondary,
                        )
                    }

                    val saveBg = Color(previewPalette.secondary)
                    val saveInk = Color(previewPalette.onSecondary)
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .adaptiveFocus(saveInteraction, btnShape, scale = false)
                            .clip(btnShape)
                            .background(saveBg)
                            .clickable(
                                interactionSource = saveInteraction,
                                indication = LocalIndication.current,
                            ) {
                                onSave(
                                    CustomThemePalette(
                                        id = base.id,
                                        name = name.trim().ifBlank { "My Palette" },
                                        background = bgColor,
                                        surface = surfaceColor,
                                        accent = accentColor,
                                        highlight = highlightColor,
                                    ),
                                )
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Save & Apply",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = saveInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePalettePreviewCard(
    paletteName: String,
    palette: space.nicart.watchbox.core.ui.ThemeColorPalette,
) {
    val bg = Color(palette.background)
    val surface = Color(palette.backgroundElevated)
    val card = Color(palette.backgroundCard)
    val accent = Color(palette.secondary)
    val onAccent = Color(palette.onSecondary)
    val highlight = Color(palette.highlight)
    val border = Color(palette.borderTint)
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = paletteName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF5F7F8),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(highlight.copy(alpha = 0.20f))
                    .border(1.dp, highlight.copy(alpha = 0.40f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "LIVE PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                    fontWeight = FontWeight.Bold,
                    color = highlight,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(surface)
                .border(1.dp, border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        Brush.verticalGradient(listOf(card, accent.copy(alpha = 0.35f))),
                    )
                    .border(1.dp, border, RoundedCornerShape(7.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.78f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.50f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(highlight.copy(alpha = 0.55f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(card),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .fillMaxHeight()
                            .background(accent),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Play",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = onAccent,
                )
            }
        }
    }
}

@Composable
private fun ColorChannelSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    gradient: List<Color>,
    onValueChange: (Float) -> Unit,
) {
    val tokens = MaterialTheme.wb
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
        )
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.horizontalGradient(gradient)),
            )
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            )
        }
    }
}

private val DARK_QUICK_SWATCHES = listOf(
    0xFF0A0A0D,
    0xFF14181E,
    0xFF0E1020,
    0xFF091413,
    0xFF0B192C,
    0xFF1B262C,
    0xFF2B2E4A,
    0xFF222831,
)

private val ACCENT_QUICK_SWATCHES = listOf(
    0xFF00ADB5,
    0xFFE94560,
    0xFF408A71,
    0xFFFF6500,
    0xFF3282B8,
    0xFFF3C623,
    0xFFA27B5C,
    0xFF8B5CF6,
)
