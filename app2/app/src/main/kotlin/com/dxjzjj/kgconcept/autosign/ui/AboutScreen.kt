package com.dxjzjj.kgconcept.autosign.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * About sub-screen: what this module does, which host version it supports, the
 * manual update check and its automatic mode.
 *
 * Same shell as the other sub-screens: fixed back arrow, scrolling body.
 */
@Composable
fun AboutScreen(activity: MainActivity, prefs: android.content.SharedPreferences, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = true) { onBack() }

    val scope = rememberCoroutineScope()
    val version = remember { UpdateChecker.installedVersion(activity) }
    var checking by remember { mutableStateOf(false) }
    var autoCheck by remember { mutableStateOf(UpdateChecker.autoCheckEnabled(prefs)) }
    var lastCheck by remember { mutableStateOf(UpdateChecker.lastCheckedAt(prefs)) }
    // Result of the most recent check made while this screen is open, if any.
    var result by remember { mutableStateOf<UpdateChecker.Result?>(null) }

    fun runCheck() {
        if (checking) return
        checking = true
        result = null
        scope.launch {
            val outcome = UpdateChecker.check(version)
            checking = false
            result = outcome
            lastCheck = System.currentTimeMillis()
            if (outcome.ok) UpdateChecker.rememberCheck(prefs, outcome.latestVersion)
            val text = when {
                !outcome.ok -> outcome.message
                outcome.hasUpdate -> "发现新版本 ${outcome.latestVersion}"
                else -> "已是最新版本"
            }
            Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrl(url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(activity, "没有可用浏览器", Toast.LENGTH_SHORT).show()
        }
    }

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
                AboutBackArrow(tint = MiuixTheme.colorScheme.onSurfaceContainer)
            }
            Spacer(Modifier.size(10.dp))
            Text("关于", style = MiuixTheme.textStyles.headline2)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // ---- what it is -------------------------------------------------
            Card {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("酷狗概念助手", style = MiuixTheme.textStyles.headline2)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "版本 $version · 仅适配酷狗概念版 3.4.4（10860）",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                    Spacer(Modifier.height(10.dp))
                    AboutLine("自动签到",
                        "打开酷狗概念版时自动领取当日概念 VIP，同一天不会重复领。")
                    AboutLine("音质设置",
                        "让 3.4.4 显示新版才有的 Hi-Res 档位，并可锁定目标档、把被降低的档位自动抬回去。")
                    AboutLine("格式转换",
                        "把酷狗 KGM/VPR、QQ 音乐 QMC、网易云 NCM 解密，再转成 MP3 / M4A / FLAC / WAV，" +
                            "也能只解密保持原样。")
                    AboutLine("主题",
                        "配色、Monet 取色、自定义主题色、底栏模糊与悬浮样式。")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "本模块只改酷狗客户端的本地判断，不修改账号数据，也不影响服务端权益。" +
                            "能不能真的听到 Hi-Res，最终由账号权益决定。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                }
            }
            Spacer(Modifier.height(12.dp))

            // ---- update -----------------------------------------------------
            Card {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("检查更新", style = MiuixTheme.textStyles.subtitle)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "上次检查：${UpdateChecker.formatTime(lastCheck)}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                        }
                        Button(
                            onClick = { runCheck() },
                            enabled = !checking,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text(if (checking) "检查中…" else "检查") }
                    }
                    val shown = result
                    if (shown != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            when {
                                !shown.ok -> shown.message
                                shown.hasUpdate ->
                                    "发现新版本 ${shown.latestVersion}（当前 $version）"
                                else -> "已是最新版本（$version）"
                            },
                            style = MiuixTheme.textStyles.body1,
                            color = if (shown.ok && shown.hasUpdate) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurfaceContainer)
                        if (shown.ok && shown.hasUpdate && shown.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                shown.notes.trim().take(600),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis)
                        }
                        if (shown.ok && shown.hasUpdate) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { openUrl(shown.downloadUrl) },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("去下载 ${shown.latestVersion}") }
                        } else if (!shown.ok) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { openUrl(UpdateChecker.releasesUrl()) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("手动打开 Releases 页面") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            Card {
                SwitchPreference(
                    title = "自动检查更新",
                    summary = "每天最多检查一次，只读取版本号，不上传任何信息",
                    checked = autoCheck,
                    onCheckedChange = { enable ->
                        autoCheck = enable
                        UpdateChecker.setAutoCheck(prefs, enable)
                    })
            }
            Spacer(Modifier.height(12.dp))

            // ---- links ------------------------------------------------------
            Card {
                ArrowPreference(
                    title = "项目主页与更新日志",
                    summary = "github.com/dxjzjj668/kugou-concept-helper",
                    onClick = { openUrl(UpdateChecker.releasesUrl()) })
                ArrowPreference(
                    title = "开源许可",
                    summary = "界面库 Miuix（Apache-2.0）、FFmpeg Kit、XZ（0BSD）",
                    onClick = {
                        Toast.makeText(
                            activity,
                            "详细清单见仓库 THIRD_PARTY_NOTICES.md",
                            Toast.LENGTH_LONG).show()
                    })
            }
            Spacer(Modifier.height(BAR_CLEARANCE))
        }
    }
}

/** One title + explanation pair inside the "what it does" card. */
@Composable
private fun AboutLine(title: String, body: String) {
    Row(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            title,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 10.dp))
        Text(
            body,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceContainer)
    }
}

/** Minimal chevron pointing left, matching the other sub-screens. */
@Composable
private fun AboutBackArrow(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawLine(tint, Offset(w * 0.62f, h * 0.20f), Offset(w * 0.34f, h * 0.50f), sw, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.62f, h * 0.80f), sw, StrokeCap.Round)
    }
}
