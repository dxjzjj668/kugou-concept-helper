package com.dxjzjj.kgconcept.autosign.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ColorPicker
import top.yukonga.miuix.kmp.basic.ColorSpace
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/**
 * Appearance sub-screen, following KernelSU's theme page layout: a back arrow in
 * the top-left, two big preview cards for light and dark, then the switches.
 */
@Composable
fun AppearanceScreen(state: AppearanceState, onBack: () -> Unit) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()

    // While this screen is on top, the system back gesture should close it
    // instead of leaving the app. BackHandler only fires for the enabled
    // handler closest to the root of the current composition.
    androidx.activity.compose.BackHandler(enabled = true) { onBack() }

    // The header sits outside the scroll container so the arrow stays put while
    // the settings scroll underneath, like the reference app.
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                BackArrow(tint = MiuixTheme.colorScheme.onSurfaceContainer)
            }
            Spacer(Modifier.size(10.dp))
            Text("主题设置", style = MiuixTheme.textStyles.headline2)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
        // ---- Light / dark preview cards ------------------------------------
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeCard(
                label = "浅色",
                mode = ColorSchemeMode.Light,
                selected = state.scheme == ColorSchemeMode.Light,
                light = true,
                modifier = Modifier.weight(1f),
                onClick = { state.saveScheme(ColorSchemeMode.Light) })
            ThemeCard(
                label = "深色",
                mode = ColorSchemeMode.Dark,
                selected = state.scheme == ColorSchemeMode.Dark,
                light = false,
                modifier = Modifier.weight(1f),
                onClick = { state.saveScheme(ColorSchemeMode.Dark) })
        }
        Spacer(Modifier.height(10.dp))

        // "Follow system" lives between the cards and the switches, like KSU.
        Card {
            SwitchPreference(
                title = "跟随系统",
                summary = "配色随系统深色模式变化",
                checked = state.scheme == ColorSchemeMode.System,
                onCheckedChange = { follow ->
                    if (follow) {
                        state.saveScheme(ColorSchemeMode.System)
                    } else {
                        // Leaving "follow system" keeps whichever scheme it was
                        // already showing, so the preview does not jump.
                        state.saveScheme(
                            if (systemDark) ColorSchemeMode.Dark else ColorSchemeMode.Light)
                    }
                })
        }
        Spacer(Modifier.height(10.dp))

        Card {
            SwitchPreference(
                title = "启用 Monet 颜色",
                summary = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                    "从壁纸取色，配色随壁纸变化"
                else "需要 Android 12 及以上，当前系统不支持",
                checked = state.monet,
                // A custom seed replaces the wallpaper, so the two switches are
                // mutually exclusive instead of stacking.
                enabled = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                    !state.customColorEnabled,
                onCheckedChange = { state.saveMonet(it) })
        }
        Spacer(Modifier.height(10.dp))

        // ---- Custom seed colour --------------------------------------------
        Card {
            SwitchPreference(
                title = "自定义主题色",
                summary = "自己指定一个颜色当取色来源。部分系统（如小米）没有开放壁纸取色，" +
                    "Monet 只能拿到系统默认色，这里可以绕过",
                checked = state.customColorEnabled,
                onCheckedChange = { state.saveCustomColorEnabled(it) })
        }

        if (state.customColorEnabled) {
            Spacer(Modifier.height(10.dp))
            Card {
                Column(modifier = Modifier.padding(14.dp)) {
                    // The picker emits on every drag frame. Rebuilding the palette
                    // (and with it every blur layer) at that rate stutters, so the
                    // finger-down value stays local and the palette follows once
                    // it rests, plus once more if this card leaves mid-drag.
                    LaunchedEffect(Unit) {
                        snapshotFlow { state.editingColor }
                            .drop(1)
                            .collectLatest {
                                delay(180)
                                state.applyCustomColor()
                            }
                    }
                    DisposableEffect(Unit) {
                        onDispose { state.applyCustomColor() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(color = state.editingColor, size = 44, selected = true, onClick = null)
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text("当前主题色", style = MiuixTheme.textStyles.subtitle)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                hexLabel(state.editingColor),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Miuix's own picker: three sliders plus alpha, all drawn in
                    // the theme's primary colour. Alpha is pinned to 1 on save,
                    // because a translucent seed produces a grey palette.
                    ColorPicker(
                        color = state.editingColor,
                        onColorChanged = { state.previewCustomColor(it) },
                        colorSpace = ColorSpace.OKLCH,
                        modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    Text("预设", style = MiuixTheme.textStyles.subtitle)
                    Spacer(Modifier.height(8.dp))
                    // FlowRow, not Row: eight 38dp swatches plus gaps overflows
                    // the card on a 360dp-wide phone, and they must wrap rather
                    // than get clipped.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SEED_PRESETS.forEach { preset ->
                            ColorDot(
                                color = preset,
                                size = 36,
                                selected = preset.toArgb() == state.editingColor.toArgb(),
                                onClick = { state.saveCustomColor(preset) })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // ---- Bar effect ----------------------------------------------------
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("底栏效果", style = MiuixTheme.textStyles.subtitle)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                        "对底栏下方的内容实时采样；液态玻璃会叠多层混合色和噪点"
                    else "需要 Android 12 及以上，当前只能选「无」",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                Spacer(Modifier.height(10.dp))
                val supported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BarEffect.entries.forEach { effect ->
                        val selectable = supported || effect == BarEffect.None
                        ChoiceChip(
                            label = effect.label,
                            selected = state.barEffect == effect && selectable,
                            enabled = selectable,
                            modifier = Modifier.weight(1f),
                            onClick = { if (selectable) state.saveBarEffect(effect) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    state.barEffect.summary,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
            }
        }
        Spacer(Modifier.height(10.dp))

        Card {
            SwitchPreference(
                title = "悬浮底栏",
                summary = "底栏悬浮在内容之上，而不是占一条独立的横带",
                checked = state.floatingBar,
                onCheckedChange = { state.saveFloatingBar(it) })
        }

        Spacer(Modifier.height(120.dp))
        }
    }
}

/**
 * One colour-scheme preview: a mini phone drawn in that palette, with a ring
 * around it when selected.
 */
@Composable
private fun ThemeCard(
    label: String,
    mode: ColorSchemeMode,
    selected: Boolean,
    light: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val pageBg = if (light) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
    val cardBg = if (light) Color.White else Color(0xFF2C2C2E)
    val barBg = if (light) Color.White else Color(0xFF3A3A3C)
    val line = if (light) Color(0xFFD8D8DD) else Color(0xFF48484A)

    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(pageBg)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 2.5.dp,
                            color = accent,
                            shape = RoundedCornerShape(20.dp))
                    } else Modifier
                )
                .padding(10.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Two content rows.
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(cardBg)
                    )
                    Spacer(Modifier.height(7.dp))
                }
                Spacer(Modifier.weight(1f))
                // Bottom bar strip.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(barBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        repeat(3) { index ->
                            Box(
                                modifier = Modifier
                                    .size(if (index == 0) 8.dp else 6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (index == 0) accent else line)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MiuixTheme.textStyles.body2,
            color = if (selected) accent else MiuixTheme.colorScheme.onSurfaceContainerVariant)
    }
}

/** Minimal chevron pointing left. */
@Composable
private fun BackArrow(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.62f, h * 0.20f), Offset(w * 0.34f, h * 0.50f), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.62f, h * 0.80f), stroke.width, StrokeCap.Round)
    }
}

/** Small pill used for the three-way bar-effect picker. */
@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    // Unselected chips need a fill of their own, otherwise they read as plain
    // text floating in the card and the three options look like one block.
    val idlePlate = Color.Black.copy(alpha = 0.05f)
    val textColor = when {
        !enabled -> MiuixTheme.colorScheme.onSurfaceContainerVariant.copy(alpha = 0.4f)
        selected -> Color.White
        else -> MiuixTheme.colorScheme.onSurfaceContainer
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accent
                // A faint tinted plate so each option is a distinct target.
                else idlePlate)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MiuixTheme.textStyles.body1, color = textColor)
    }
}

/** Seed colours worth one tap: a cool blue (the common case), plus the usual suspects. */
private val SEED_PRESETS = listOf(
    Color(0xFF3482FF), // 蓝
    Color(0xFF2EA3A8), // 青
    Color(0xFF37A34A), // 绿
    Color(0xFFE9A31C), // 橙
    Color(0xFFE0574B), // 红
    Color(0xFF9A5BD6), // 紫
    Color(0xFFE0639B), // 粉
    Color(0xFF7E8697), // 灰
)

/** "#RRGGBB" without the alpha channel; that is what a colour picker should show. */
private fun hexLabel(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return "#" + rgb.toString(16).uppercase().padStart(6, '0')
}

/**
 * A round colour swatch.
 *
 * Selected swatches get the theme accent as a ring with a card-coloured gap
 * between ring and fill, the same way Miuix marks a checked radio button, so a
 * selected swatch is still readable when its own colour matches the accent.
 */
@Composable
private fun ColorDot(
    color: Color,
    size: Int,
    selected: Boolean,
    onClick: (() -> Unit)?,
) {
    val accent = MiuixTheme.colorScheme.primary
    val gap = MiuixTheme.colorScheme.surfaceContainer
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .padding(2.5.dp)
            .clip(CircleShape)
            .background(if (selected) gap else Color.Transparent)
            .padding(2.5.dp)
            .clip(CircleShape)
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}
