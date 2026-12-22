package com.dxjzjj.kgconcept.autosign.audio

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.dxjzjj.kgconcept.autosign.audio.decrypt.KgmDecryptor
import com.dxjzjj.kgconcept.autosign.audio.decrypt.NcmDecryptor
import com.dxjzjj.kgconcept.autosign.audio.decrypt.QmcDecryptor
import java.io.File

/**
 * Converts locally readable audio through FFmpeg so unsupported containers
 * (APE, WMA, AIFF, odd AAC streams) become playable files.
 *
 * Encrypted store containers (NCM / KGM / VPR / QMC family) are decrypted first
 * by the ported music-decode cores, then either copied out with their real
 * extension or handed to FFmpeg for re-encoding.
 */
object AudioConverter {

    sealed class Outcome {
        data class Success(val detail: String) : Outcome()
        data class Skipped(val reason: String) : Outcome()
        data class Failed(val reason: String) : Outcome()
    }

    fun convert(context: Context, source: DocumentFile, targetDir: DocumentFile,
                target: TargetFormat): Outcome {
        val name = source.name ?: return Outcome.Failed("文件名不可读")
        val probe = probeFormat(context, source)
        if (probe.format.isEncrypted) {
            if (!probe.protectedFormat.isSupported) {
                return Outcome.Skipped("未识别的加密容器，没有对应解码器")
            }
            return decryptAndExport(context, source, targetDir, name, probe.protectedFormat, target)
        }

        // A readable standard container only needs the right extension.
        if (target == TargetFormat.COPY || probe.format.tagMatches(target)) {
            return copyThrough(context, source, targetDir, name, probe.format, target)
        }

        val input = cacheSource(context, source, name) ?: return Outcome.Failed("无法读取源文件")
        val outputName = baseName(name) + "." + target.extension
        return transcode(context, input, targetDir, outputName, target, source)
    }

    // ------------------------------------------------------------- encrypted

    /**
     * Decrypts {@code source} into the app cache, then either copies the plain
     * file out (COPY / already-matching target) or transcodes it.
     */
    private fun decryptAndExport(context: Context, source: DocumentFile, targetDir: DocumentFile,
                                 name: String, format: ProtectedFormat,
                                 target: TargetFormat): Outcome {
        val rawName = when (format) {
            ProtectedFormat.QMC_MP3 -> "qmc"
            ProtectedFormat.QMC_FLAC -> "qmc"
            ProtectedFormat.QMC_OGG -> "qmc"
            else -> "enc"
        }
        val staged = File(context.cacheDir, "dec_" + System.nanoTime() + "." + rawName)
        var suggestion: String? = null
        val decodedExtension: String = try {
            val isVprOrKgm = format == ProtectedFormat.KGM || format == ProtectedFormat.VPR
            // KGM/VPR need the 78 MiB mask; expand it before the long read so a
            // failure surfaces as a clear message instead of a partial file.
            if (isVprOrKgm) {
                KgmDecryptor.mask(context)
            }
            var extension = "bin"
            context.contentResolver.openInputStream(source.uri).use { input ->
                requireNotNull(input) { "无法打开源文件" }
                staged.outputStream().use { sink ->
                    extension = when (format) {
                        ProtectedFormat.NCM -> {
                            val decoded = NcmDecryptor.decode(input, sink)
                            suggestion = decoded.suggestedBaseName()
                            decoded.extension
                        }

                        ProtectedFormat.QMC_MP3, ProtectedFormat.QMC_FLAC, ProtectedFormat.QMC_OGG -> {
                            QmcDecryptor.decode(input, sink)
                            when (format) {
                                ProtectedFormat.QMC_FLAC -> "flac"
                                ProtectedFormat.QMC_OGG -> "ogg"
                                else -> "mp3"
                            }
                        }

                        ProtectedFormat.KGM, ProtectedFormat.VPR ->
                            KgmDecryptor.decode(context, input, sink).extension

                        ProtectedFormat.UNSUPPORTED -> "bin"
                    }
                }
            }
            extension
        } catch (error: Exception) {
            deleteTemp(staged)
            val tail = error.message?.take(160) ?: error.javaClass.simpleName
            return Outcome.Failed("解密失败：$tail")
        }

        if (staged.length() == 0L) {
            deleteTemp(staged)
            return Outcome.Failed("解密后没有音频数据")
        }

        val base = sanitize(suggestion ?: baseName(name))
        val keepPlain = target == TargetFormat.COPY ||
            target.extension.equals(decodedExtension, ignoreCase = true)

        return try {
            if (keepPlain) {
                val outName = "$base.$decodedExtension"
                val out = createOutput(targetDir, outName, mimeOfExtension(decodedExtension))
                    ?: return Outcome.Failed("无法创建输出文件")
                context.contentResolver.openOutputStream(out.uri).use { sink ->
                    requireNotNull(sink) { "无法创建输出文件" }
                    staged.inputStream().use { it.copyTo(sink, 64 * 1024) }
                }
                Outcome.Success("已解密为 ${format.label} → $decodedExtension：${out.name}")
            } else {
                val outName = "$base.${target.extension}"
                transcode(context, staged, targetDir, outName, target, null)
                    .let { outcome ->
                        if (outcome is Outcome.Success) {
                            Outcome.Success("已解密为 ${format.label}，并转码：${outnameOf(outcome.detail)}")
                        } else {
                            outcome
                        }
                    }
            }
        } catch (error: Exception) {
            Outcome.Failed("写入失败：${error.javaClass.simpleName}")
        } finally {
            deleteTemp(staged)
        }
    }

    // ------------------------------------------------------------ transcoding

    private fun transcode(context: Context, input: File, targetDir: DocumentFile,
                         outputName: String, target: TargetFormat,
                         sourceToDelete: DocumentFile?): Outcome {
        val output = createOutput(targetDir, outputName, mimeOf(target))
            ?: return Outcome.Failed("无法创建输出文件")
        val temp = File(context.cacheDir, "out_" + System.nanoTime() + "." + target.extension)
        return try {
            val session = FFmpegKit.execute(
                "-hide_banner -nostdin -y -i \"${input.absolutePath}\" " +
                    "-vn -map_metadata 0 ${target.ffmpegArgs} \"${temp.absolutePath}\"")
            val code = session.returnCode
            if (!ReturnCode.isSuccess(code) || !temp.exists() || temp.length() == 0L) {
                deleteQuietly(output)
                val tail = session.failStackTrace
                    ?.lineSequence()?.lastOrNull { it.isNotBlank() }?.take(120)
                    ?: session.output?.lineSequence()
                        ?.lastOrNull { it.contains("Error", true) || it.contains("error", true) }
                        ?.trim()?.take(120)
                return Outcome.Failed("转码失败" + if (tail.isNullOrBlank()) "" else "：$tail")
            }
            context.contentResolver.openOutputStream(output.uri).use { sink ->
                requireNotNull(sink)
                temp.inputStream().use { it.copyTo(sink, 64 * 1024) }
            }
            Outcome.Success("已转为 ${target.label}：${output.name}")
        } catch (error: Exception) {
            deleteQuietly(output)
            Outcome.Failed("转码异常：${error.javaClass.simpleName}")
        } finally {
            runCatching { temp.delete() }
            if (sourceToDelete != null) {
                // Only staged copies made by cacheSource are ours to delete.
                runCatching { input.delete() }
            }
        }
    }

    /** Copies bytes and fixes the extension; used for already-standard files. */
    private fun copyThrough(context: Context, source: DocumentFile, targetDir: DocumentFile,
                            name: String, format: AudioFormat,
                            target: TargetFormat): Outcome {
        val extension = if (target == TargetFormat.COPY || target.extension.isEmpty()) {
            format.ext
        } else {
            target.extension
        }
        if (format == AudioFormat.UNKNOWN && target == TargetFormat.COPY) {
            return Outcome.Failed("无法识别的容器，请选择具体输出格式")
        }
        val outName = baseName(name) + "." + extension
        val out = createOutput(targetDir, outName, mimeOf(target))
            ?: return Outcome.Failed("无法创建输出文件")
        return try {
            context.contentResolver.openInputStream(source.uri).use { from ->
                context.contentResolver.openOutputStream(out.uri).use { to ->
                    requireNotNull(from)
                    requireNotNull(to)
                    from.copyTo(to, 64 * 1024)
                }
            }
            Outcome.Success("已修复为标准 ${format.label}：${out.name}")
        } catch (error: Exception) {
            deleteQuietly(out)
            Outcome.Failed("复制失败：${error.javaClass.simpleName}")
        }
    }

    private fun probeFormat(context: Context, source: DocumentFile): AudioProbeResult = try {
        context.contentResolver.openInputStream(source.uri)?.use {
            AudioProbe.probeResult(source.name ?: "", it)
        } ?: AudioProbeResult(AudioFormat.UNKNOWN)
    } catch (_: Exception) {
        AudioProbeResult(AudioFormat.UNKNOWN)
    }

    /** FFmpeg needs a real path, so copy the content:// stream into the cache. */
    private fun cacheSource(context: Context, source: DocumentFile, name: String): File? = try {
        val suffix = name.substringAfterLast('.', "bin")
        val file = File(context.cacheDir, "in_" + System.nanoTime() + "." + suffix)
        context.contentResolver.openInputStream(source.uri).use { from ->
            requireNotNull(from)
            file.outputStream().use { from.copyTo(it, 64 * 1024) }
        }
        if (file.length() == 0L) null else file
    } catch (_: Exception) {
        null
    }

    private fun AudioFormat.tagMatches(target: TargetFormat): Boolean =
        target.extension.isNotEmpty() && target.extension.equals(ext, ignoreCase = true)

    private fun baseName(name: String): String = sanitize(name.substringBeforeLast('.'))

    private fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "output" }
    }

    private fun outnameOf(detail: String): String =
        detail.substringAfterLast('：').ifEmpty { detail }

    private fun mimeOf(target: TargetFormat): String = when (target) {
        TargetFormat.MP3 -> "audio/mpeg"
        TargetFormat.M4A -> "audio/mp4"
        TargetFormat.FLAC -> "audio/flac"
        TargetFormat.WAV -> "audio/wav"
        TargetFormat.COPY -> "application/octet-stream"
    }

    private fun mimeOfExtension(extension: String): String = when (extension) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "m4a" -> "audio/mp4"
        else -> "application/octet-stream"
    }

    /** Never overwrites an earlier result; repeats get "name (1).ext". */
    private fun createOutput(targetDir: DocumentFile, requestedName: String,
                             mime: String): DocumentFile? {
        if (targetDir.findFile(requestedName) == null) {
            return targetDir.createFile(mime, requestedName)
        }
        val base = baseName(requestedName)
        val extension = requestedName.substringAfterLast('.', "")
        for (index in 1..999) {
            val candidate = "$base ($index).$extension"
            if (targetDir.findFile(candidate) == null) {
                return targetDir.createFile(mime, candidate)
            }
        }
        return null
    }

    private fun deleteQuietly(file: DocumentFile) {
        runCatching { file.delete() }
    }

    private fun deleteTemp(file: File) {
        runCatching { file.delete() }
    }
}
