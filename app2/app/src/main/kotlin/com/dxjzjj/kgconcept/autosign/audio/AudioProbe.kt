package com.dxjzjj.kgconcept.autosign.audio

import java.io.InputStream

enum class AudioFormat(val label: String, val ext: String) {
    MP3("MP3", "mp3"),
    M4A("AAC / M4A", "m4a"),
    FLAC("FLAC", "flac"),
    WAV("WAV", "wav"),
    OGG("OGG / Opus", "ogg"),
    ENCRYPTED("加密容器", "bin"),
    UNKNOWN("未知格式", "bin");

    val isEncrypted: Boolean
        get() = this == ENCRYPTED
}

/** Format plus, for encrypted files, which decoder applies. */
data class AudioProbeResult(
    val format: AudioFormat,
    val protectedFormat: ProtectedFormat = ProtectedFormat.UNSUPPORTED,
)

/**
 * Detects the container from magic bytes. Encrypted store containers are
 * reported as [AudioFormat.ENCRYPTED] together with the [ProtectedFormat] that
 * can decode them; containers without a known decoder stay ENCRYPTED with
 * [ProtectedFormat.UNSUPPORTED] so the UI can say so honestly.
 */
object AudioProbe {

    fun probeResult(name: String, input: InputStream): AudioProbeResult {
        val header = ByteArray(16)
        val read = try {
            val n = input.read(header)
            if (n < 0) 0 else n
        } catch (_: Exception) {
            0
        }
        val head = String(header, 0, read, Charsets.ISO_8859_1)
        val lower = name.lowercase()
        val extension = lower.substringAfterLast('.', "")

        // 1. Extensions that only ever belong to encrypted stores.
        if (extension in ENCRYPTED_EXTENSIONS) {
            return AudioProbeResult(
                AudioFormat.ENCRYPTED,
                ProtectedFormat.detect(name, header))
        }

        // 2. Plain, already-playable containers.
        if (head.startsWith("ID3") ||
            (read >= 2 && header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0)) {
            return AudioProbeResult(AudioFormat.MP3)
        }
        if (head.startsWith("fLaC")) return AudioProbeResult(AudioFormat.FLAC)
        if (head.startsWith("RIFF") && head.length >= 12 && head.substring(8, 12) == "WAVE") {
            return AudioProbeResult(AudioFormat.WAV)
        }
        if (head.startsWith("OggS")) return AudioProbeResult(AudioFormat.OGG)
        if (head.length >= 12 && head.substring(4, 8) == "ftyp" &&
            head.substring(8, 12) in setOf("M4A ", "mp42", "isom", "3gp4")) {
            return AudioProbeResult(AudioFormat.M4A)
        }

        // 3. KGM/VPR hidden behind a .flac or .kgm extension.
        val byMagic = ProtectedFormat.detect(name, header)
        if (byMagic.isSupported) return AudioProbeResult(AudioFormat.ENCRYPTED, byMagic)

        return AudioProbeResult(AudioFormat.UNKNOWN)
    }

    private val ENCRYPTED_EXTENSIONS: Set<String> = ProtectedFormat.encryptedExtensions()

    /** Kept for callers that only need the container family. */
    fun probe(name: String, input: InputStream): AudioFormat = probeResult(name, input).format
}
