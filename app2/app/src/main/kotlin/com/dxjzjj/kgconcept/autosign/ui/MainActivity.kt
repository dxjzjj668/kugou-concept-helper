package com.dxjzjj.kgconcept.autosign.ui

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.dxjzjj.kgconcept.autosign.SettingsProvider
import com.dxjzjj.kgconcept.autosign.audio.AudioConverter
import com.dxjzjj.kgconcept.autosign.audio.AudioFormat
import com.dxjzjj.kgconcept.autosign.audio.AudioProbe
import com.dxjzjj.kgconcept.autosign.audio.AudioProbeResult
import com.dxjzjj.kgconcept.autosign.audio.ProtectedFormat
import com.dxjzjj.kgconcept.autosign.audio.TargetFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val KUGOU_PACKAGE = "com.kugou.android.lite"
private const val KUGOU_SUPPORTED = 10860

private val AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "ape", "wma", "aiff",
    "kgm", "mgk", "kgma", "vpr", "qmc0", "qmc2", "qmc3", "qmcflac", "qmcogg", "tkm")

/**
 * Playback tiers, mirroring com.kugou.common.entity.h inside the host.
 * The host skips 4 in its own numbering, so Hi-Res is 5, not 4.
 */
private enum class QualityTier(val value: Int, val label: String, val note: String) {
    STANDARD(1, "标准", "省流量，音质一般"),
    HIGH(2, "高品", "常见的有损高码率"),
    LOSSLESS(3, "无损", "CD 级，多数会员能听"),
    HIRES(5, "Hi-Res", "最高档，需要账号有该权益");

    companion object {
        fun of(value: Int): QualityTier = entries.firstOrNull { it.value == value } ?: HIRES
    }
}

class MainActivity : ComponentActivity() {
    private var pendingInput: ((Uri) -> Unit)? = null
    private var pendingOutput: ((Uri) -> Unit)? = null

    private val openInput = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) pendingInput?.invoke(uri)
        pendingInput = null
    }
    private val openOutput = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {
            }
            pendingOutput?.invoke(uri)
        }
        pendingOutput = null
    }

    fun launchInputPicker(onPicked: (Uri) -> Unit) {
        pendingInput = onPicked
        openInput.launch(null)
    }

    fun launchOutputPicker(onPicked: (Uri) -> Unit) {
        pendingOutput = onPicked
        openOutput.launch(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MiuixTheme {
                AppRoot(this)
            }
        }
    }
}

@Composable
private fun AppRoot(activity: MainActivity) {
    val prefs = activity.getSharedPreferences(SettingsProvider.PREFS, Context.MODE_PRIVATE)
    var tab by remember { mutableStateOf(0) }

    Scaffold(topBar = { SmallTopAppBar(title = "酷狗概念助手") }) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 14.dp)) {
            Row {
                Button(
                    onClick = { tab = 0 },
                    colors = if (tab == 0) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                    modifier = Modifier.weight(1f)) { Text("自动签到") }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { tab = 1 },
                    colors = if (tab == 1) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                    modifier = Modifier.weight(1f)) { Text("音乐格式转换") }
            }
            Spacer(Modifier.height(14.dp))
            if (tab == 0) SignTab(activity, prefs) else ConvertTab(activity, prefs)
        }
    }
}

@Composable
private fun SignTab(activity: MainActivity, prefs: SharedPreferences) {
    var autoEnabled by remember { mutableStateOf(!prefs.getBoolean("disabled", false)) }
    var hiresEnabled by remember { mutableStateOf(prefs.getBoolean("hires", false)) }
    var qualityLock by remember { mutableStateOf(prefs.getBoolean("quality_lock", false)) }
    var qualityAuto by remember { mutableStateOf(prefs.getBoolean("quality_auto", false)) }
    var qualityTier by remember {
        mutableStateOf(QualityTier.of(prefs.getInt("quality_target", QualityTier.HIRES.value)))
    }
    var lastResult by remember { mutableStateOf(prefs.getString("result", "").orEmpty()) }
    var hostStatus by remember { mutableStateOf(hostStatusText(activity)) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                "disabled" -> autoEnabled = !prefs.getBoolean("disabled", false)
                "hires" -> hiresEnabled = prefs.getBoolean("hires", false)
                "result" -> lastResult = prefs.getString("result", "").orEmpty()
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
        val extras = Bundle().apply {
            putBoolean("quality_lock", lock)
            putBoolean("quality_auto", auto)
            putInt("quality_target", tier.value)
        }
        try {
            activity.contentResolver.call(SettingsProvider.URI, "set_quality", null, extras)
        } catch (_: Exception) {
        }
    }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Card {
            SwitchPreference(
                title = "自动签到",
                summary = "打开酷狗概念版时自动领取当日概念 VIP",
                checked = autoEnabled,
                onCheckedChange = { enable ->
                    autoEnabled = enable
                    activity.getSharedPreferences(SettingsProvider.PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean("disabled", !enable).apply()
                    val extras = Bundle().apply { putBoolean("disabled", !enable) }
                    try {
                        activity.contentResolver.call(SettingsProvider.URI, "set_disabled", null, extras)
                    } catch (_: Exception) {
                    }
                })
        }
        Spacer(Modifier.height(12.dp))
        Card {
            SwitchPreference(
                title = "显示 Hi-Res 音质选项",
                summary = "让 3.4.4 显示新版才有的 Hi-Res 档位；能否真正播放 Hi-Res 由服务端按账号权益决定",
                checked = hiresEnabled,
                onCheckedChange = { enable ->
                    hiresEnabled = enable
                    activity.getSharedPreferences(SettingsProvider.PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean("hires", enable).apply()
                    val extras = Bundle().apply { putBoolean("hires", enable) }
                    try {
                        activity.contentResolver.call(SettingsProvider.URI, "set_hires", null, extras)
                    } catch (_: Exception) {
                    }
                })
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("音质", style = MiuixTheme.textStyles.subtitle)
                Spacer(Modifier.height(6.dp))
                Text(
                    "酷狗会把「你选的档位」和「它认为账号能听的上限」取小，" +
                        "上限被低估时就自己往下掉。下面两项分别治这个问题。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                Spacer(Modifier.height(10.dp))
                Text("目标档位", style = MiuixTheme.textStyles.body2)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityTier.entries.take(2).forEach { tier ->
                        Button(
                            onClick = {
                                qualityTier = tier
                                pushQuality(qualityLock, qualityAuto, tier)
                            },
                            colors = if (qualityTier == tier) ButtonDefaults.buttonColorsPrimary()
                            else ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f)) { Text(tier.label) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityTier.entries.drop(2).forEach { tier ->
                        Button(
                            onClick = {
                                qualityTier = tier
                                pushQuality(qualityLock, qualityAuto, tier)
                            },
                            colors = if (qualityTier == tier) ButtonDefaults.buttonColorsPrimary()
                            else ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f)) { Text(tier.label) }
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
        Spacer(Modifier.height(12.dp))
        Card {
            ArrowPreference(
                title = "立即手动签到一次",
                summary = "点这里，然后马上打开酷狗概念版，即使开关关闭也会执行",
                onClick = {
                    try {
                        activity.contentResolver.call(SettingsProvider.URI, "request_manual", null, null)
                    } catch (_: Exception) {
                    }
                    hostStatus = "已排队：请现在打开酷狗概念版完成领取"
                })
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Text("签到状态", style = MiuixTheme.textStyles.subtitle)
            Spacer(Modifier.height(6.dp))
            Text(hostStatus, color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
            Spacer(Modifier.height(6.dp))
            Text(
                if (lastResult.isBlank()) "暂无签到记录" else "最近结果：$lastResult",
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "说明：签到由酷狗自身的官方领取请求完成，本模块不保存账号令牌；" +
                "同一天成功后不会重复请求，失败时下次打开可重试。",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

private fun hostStatusText(activity: MainActivity): String = try {
    val info = activity.packageManager.getPackageInfo(KUGOU_PACKAGE, 0)
    @Suppress("DEPRECATION")
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
        info.longVersionCode.toInt()
    } else {
        info.versionCode
    }
    if (code == KUGOU_SUPPORTED) {
        "已检测到酷狗概念版 ${info.versionName}（$code），兼容签到"
    } else {
        "酷狗概念版版本为 ${info.versionName}（$code），本模块仅支持 3.4.4（$KUGOU_SUPPORTED）"
    }
} catch (_: PackageManager.NameNotFoundException) {
    "未检测到酷狗概念版，请先安装 3.4.4"
}

private data class AudioEntry(
    val file: DocumentFile,
    val size: Long,
    val format: AudioFormat,
    val protectedFormat: ProtectedFormat = ProtectedFormat.UNSUPPORTED)

@Composable
private fun ConvertTab(activity: MainActivity, prefs: SharedPreferences) {
    val scope = rememberCoroutineScope()
    var inputName by remember { mutableStateOf<String?>(null) }
    var outputName by remember { mutableStateOf<String?>(null) }
    var outputUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var target by remember {
        mutableStateOf(
            runCatching { TargetFormat.valueOf(prefs.getString("target_format", "")!!) }
                .getOrDefault(TargetFormat.MP3))
    }
    val entries = remember { mutableStateListOf<AudioEntry>() }
    val statuses = remember { mutableStateMapOf<String, String>() }

    val savedOutput = prefs.getString("output_tree", null)
    if (outputUri == null && savedOutput != null) {
        outputUri = Uri.parse(savedOutput)
        outputName = DocumentFile.fromTreeUri(activity, outputUri!!)?.name
    }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Card {
            ArrowPreference(
                title = "选择歌曲文件夹",
                summary = inputName?.let { "当前：$it" }
                    ?: "选择酷狗下载目录；若系统不允许选择 Android/data，请选普通音乐文件夹",
                onClick = {
                    activity.launchInputPicker { uri ->
                        inputName = DocumentFile.fromTreeUri(activity, uri)?.name ?: "已选择"
                        busy = true
                        message = "正在扫描音频文件…"
                        entries.clear()
                        statuses.clear()
                        scope.launch(Dispatchers.IO) {
                            try {
                                val found = ArrayList<AudioEntry>()
                                walkTree(activity, DocumentFile.fromTreeUri(activity, uri), found, 0)
                                withContext(Dispatchers.Main) {
                                    entries.addAll(found)
                                    message = if (found.isEmpty()) "未在该文件夹中找到音频文件"
                                    else "共发现 ${found.size} 个音频文件"
                                }
                            } catch (error: Exception) {
                                withContext(Dispatchers.Main) {
                                    message = "扫描失败：${error.javaClass.simpleName}，请重新选择文件夹"
                                }
                            } finally {
                                withContext(Dispatchers.Main) { busy = false }
                            }
                        }
                    }
                })
            ArrowPreference(
                title = "选择输出文件夹",
                summary = outputName?.let { "当前：$it" } ?: "转换结果保存到这里",
                onClick = {
                    activity.launchOutputPicker { uri ->
                        outputUri = uri
                        outputName = DocumentFile.fromTreeUri(activity, uri)?.name ?: "已选择"
                        prefs.edit().putString("output_tree", uri.toString()).apply()
                    }
                })
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("输出格式", style = MiuixTheme.textStyles.subtitle)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            target = TargetFormat.MP3
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.MP3) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("MP3") }
                    Button(
                        onClick = {
                            target = TargetFormat.M4A
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.M4A) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("M4A") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            target = TargetFormat.FLAC
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.FLAC) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("FLAC") }
                    Button(
                        onClick = {
                            target = TargetFormat.WAV
                            prefs.edit().putString("target_format", target.name).apply()
                        },
                        colors = if (target == TargetFormat.WAV) ButtonDefaults.buttonColorsPrimary()
                        else ButtonDefaults.buttonColors(),
                        modifier = Modifier.weight(1f)) { Text("WAV") }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前：${target.label}。MP3/M4A 为有损压缩；FLAC/WAV 保留原始采样，体积更大。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(14.dp)) {
                Button(
                    onClick = {
                        val targetUri = outputUri
                        if (targetUri == null) {
                            message = "请先选择输出文件夹"
                            return@Button
                        }
                        if (entries.isEmpty()) {
                            message = "请先选择歌曲文件夹并扫描"
                            return@Button
                        }
                        val outDir = DocumentFile.fromTreeUri(activity, targetUri)
                        if (outDir == null || !outDir.canWrite()) {
                            message = "输出文件夹不可写，请重新选择"
                            return@Button
                        }
                        busy = true
                        message = "正在转换…"
                        scope.launch(Dispatchers.IO) {
                            var ok = 0
                            var skipped = 0
                            var failed = 0
                            try {
                                for (entry in entries) {
                                    val key = entry.file.uri.toString()
                                    if (statuses[key]?.startsWith("成功：") == true) continue
                                    if (entry.format == AudioFormat.ENCRYPTED &&
                                        !entry.protectedFormat.isSupported) {
                                        skipped++
                                        withContext(Dispatchers.Main) {
                                            statuses[key] = "未识别的加密容器，没有对应解码器"
                                        }
                                        continue
                                    }
                                    if (entry.protectedFormat == ProtectedFormat.KGM ||
                                        entry.protectedFormat == ProtectedFormat.VPR) {
                                        withContext(Dispatchers.Main) {
                                            statuses[key] = "首次解密需展开 KGM 掩码，请稍候…"
                                        }
                                    }
                                    val outcome = AudioConverter.convert(
                                        activity, entry.file, outDir, target)
                                    withContext(Dispatchers.Main) {
                                        statuses[key] = when (outcome) {
                                            is AudioConverter.Outcome.Success -> { ok++; "成功：${outcome.detail}" }
                                            is AudioConverter.Outcome.Skipped -> { skipped++; outcome.reason }
                                            is AudioConverter.Outcome.Failed -> { failed++; outcome.reason }
                                        }
                                    }
                                }
                            } catch (error: Exception) {
                                failed++
                                withContext(Dispatchers.Main) {
                                    message = "转换中断：${error.javaClass.simpleName}"
                                }
                            } finally {
                                withContext(Dispatchers.Main) {
                                    busy = false
                                    if (failed == 0 || !message.startsWith("转换中断")) {
                                        message = "转换完成：成功 $ok，跳过 $skipped，失败 $failed"
                                    }
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    enabled = !busy,
                    modifier = Modifier.weight(1f)) { Text("开始转换") }
            }
        }
        if (message.isNotEmpty()) {
            Text(
                message,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
        }
        Spacer(Modifier.height(8.dp))
        items@ for (entry in entries) {
            val key = entry.file.uri.toString()
            val status = statuses[key]
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        entry.file.name ?: "未命名文件",
                        style = MiuixTheme.textStyles.main,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Row {
                    Text(
                            "${formatSize(entry.size)} · " +
                                if (entry.format == AudioFormat.ENCRYPTED &&
                                    entry.protectedFormat.isSupported) {
                                    "可解密 · ${entry.protectedFormat.label}"
                                } else {
                                    entry.format.label
                                },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                    }
                    if (entry.format == AudioFormat.ENCRYPTED) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (entry.protectedFormat.isSupported) {
                                "将解密为原始 ${entry.protectedFormat.label} 音频"
                            } else {
                                "未识别的加密容器，没有对应解码器"
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary)
                    }
                    if (status != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            status,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceContainerVariant)
                    }
                }
            }
        }
        if (entries.isEmpty() && !busy) {
            Text(
                "先选择歌曲文件夹。普通 MP3/FLAC/WAV/M4A 等会被修复为标准扩展名；" +
                    "能被系统解码的其他音频会转成 M4A；" +
                    "酷狗 KGM/VPR、QQ 音乐 QMC、网易云 NCM 会先解密再按所选格式导出。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
                modifier = Modifier.padding(8.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun walkTree(context: Context, dir: DocumentFile?, out: MutableList<AudioEntry>, depth: Int) {
    if (dir == null || depth > 6 || out.size >= 500) return
    for (child in dir.listFiles()) {
        if (out.size >= 500) return
        if (child.isDirectory) {
            walkTree(context, child, out, depth + 1)
        } else {
            val name = child.name ?: continue
            if (name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS) {
                val probe = probeFormat(context, child)
                out += AudioEntry(child, child.length(), probe.format, probe.protectedFormat)
            }
        }
    }
}

private fun probeFormat(context: Context, file: DocumentFile): AudioProbeResult = try {
    context.contentResolver.openInputStream(file.uri)?.use {
        AudioProbe.probeResult(file.name ?: "", it)
    } ?: AudioProbeResult(AudioFormat.UNKNOWN)
} catch (_: Exception) {
    AudioProbeResult(AudioFormat.UNKNOWN)
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}
