package com.dxjzjj.kgconcept.autosign.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.dxjzjj.kgconcept.autosign.SettingsProvider
import androidx.compose.foundation.background

/**
 * Quality sub-screen: Hi-Res option, target tier picker, lock and auto-raise.
 *
 * Same shell as the appearance page: a fixed back arrow in the top-left with
 * the scrolling content underneath it.
 */
@Composable
fun QualityScreen(activity: MainActivity, prefs: android.content.SharedPreferences, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = true) { onBack() }

    var hiresEnabled by remember { mutableStateOf(prefs.getBoolean("hires", false)) }
    var qualityLock by remember { mutableStateOf(prefs.getBoolean("quality_lock", false)) }
    var qualityAuto by remember { mutableStateOf(prefs.getBoolean("quality_auto", false)) }
    var qualityTier by remember {
        mutableStateOf(QualityTier.of(prefs.getInt("quality_target", QualityTier.HIRES.value)))
    }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                "hires" -> hiresEnabled = prefs.getBoolean("hires", false)
                "quality_lock" -> qualityLock = prefs.getBoolean("quality_lock", false)
                "quality_auto" -> qualityAuto = prefs.getBoolean("quality_auto", false)
                "quality_target" ->
                    qualityTier = QualityTier.of(prefs.getInt("quality_target", QualityTier.HIRES.value))
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun pushQuality(lock: Boolean, auto: Boolean, tier: QualityTier) {
        prefs.edit()
            .putBoolean("quality_lock", lock)
            .putBoolean("quality_auto", auto)
            .putInt("quality_target", tier.value)
            .apply()
        val extras = android.os.Bundle().apply {
            putBoolean("quality_lock", lock)
            putBoolean("quality_auto", auto)
            putInt("quality_target", tier.value)
        }
        try {
            activity.contentResolver.call(SettingsProvider.URI, "set_quality", null, extras)
        } catch (_: Exception) {
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Fixed header: arrow + title do not scroll.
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
                QualityBackArrow(tint = MiuixTheme.colorScheme.onSurfaceContainer)
            }
            Spacer(Modifier.size(10.dp))
            Text("音质设置", style = MiuixTheme.textStyles.headline2)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Hi-Res display gate.
            Card {
                SwitchPreference(
                    title = "显示 Hi-Res 音质选项",
                    summary = "让 3.4.4 显示新版才有的 Hi-Res 档位。只是让选项出现，" +
                        "不会改变账号能听到什么；账号没有 Hi-Res 权益时选了它只会返回试听片段",
                    checked = hiresEnabled,
                    onCheckedChange = { enable ->
                        hiresEnabled = enable
                        prefs.edit().putBoolean("hires", enable).apply()
                        val extras = android.os.Bundle().apply { putBoolean("hires", enable) }
                        try {
                            activity.contentResolver.call(SettingsProvider.URI, "set_hires", null, extras)
                        } catch (_: Exception) {
                        }
                    })
            }
            Spacer(Modifier.height(12.dp))

            // Target tier.
            Card {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("目标档位", style = MiuixTheme.textStyles.subtitle)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "酷狗会把「你选的档位」和「它认为账号能听的上限」取小，" +
                            "上限被低估时就自己往下掉。下面的锁定和自动抬起会强制按目标档播放，" +
                            "账号没有该档权益时新歌会播不出来——真出现时模块会自动停下，见页面底部。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        QualityTier.entries.take(2).forEach { tier ->
                            QualityChip(
                                label = tier.label,
                                selected = qualityTier == tier,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    qualityTier = tier
                                    pushQuality(qualityLock, qualityAuto, tier)
                                })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        QualityTier.entries.drop(2).forEach { tier ->
                            QualityChip(
                                label = tier.label,
                                selected = qualityTier == tier,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    qualityTier = tier
                                    pushQuality(qualityLock, qualityAuto, tier)
                                })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "当前：${qualityTier.label} · ${qualityTier.note}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                }
            }
            Spacer(Modifier.height(12.dp))

            Card {
                SwitchPreference(
                    title = "锁定音质（治自动降档）",
                    summary = "把账号音质上限固定为目标档位，音乐播放和下载都不再被自己调低",
                    checked = qualityLock,
                    onCheckedChange = { enable ->
                        qualityLock = enable
                        pushQuality(enable, qualityAuto, qualityTier)
                    })
            }
            Spacer(Modifier.height(12.dp))

            Card {
                SwitchPreference(
                    title = "检测到低音质时自动抬起",
                    summary = "播放前发现档位低于目标，就自动换成目标档，不用手动改",
                    checked = qualityAuto,
                    onCheckedChange = { enable ->
                        qualityAuto = enable
                        pushQuality(qualityLock, enable, qualityTier)
                    })
            }

            Spacer(Modifier.height(BAR_CLEARANCE))
        }
    }
}

@Composable
private fun QualityBackArrow(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawLine(tint, Offset(w * 0.62f, h * 0.20f), Offset(w * 0.34f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.62f, h * 0.80f), sw, StrokeCap.Round)
    }
}

/** One tier button (标准 / 高品 / 无损 / Hi-Res). */
@Composable
private fun QualityChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val idlePlate = Color.Black.copy(alpha = 0.05f)
    val textColor = if (selected) Color.White else MiuixTheme.colorScheme.onSurfaceContainer
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(
                Modifier.then(
                    if (selected) {
                        Modifier.background(accent)
                    } else {
                        Modifier.background(idlePlate)
                    }
                )
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MiuixTheme.textStyles.body1, color = textColor)
    }
}
