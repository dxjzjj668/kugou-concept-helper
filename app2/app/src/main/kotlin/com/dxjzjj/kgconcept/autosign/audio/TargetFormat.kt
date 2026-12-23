package com.dxjzjj.kgconcept.autosign.audio

/** Output formats the converter can produce. */
enum class TargetFormat(
    val label: String,
    val extension: String,
    val ffmpegArgs: String,
    /** Short explanation shown under the format picker. */
    val note: String,
) {
    MP3("MP3", "mp3", "-c:a libmp3lame -b:a 320k", "有损压缩，兼容性最好，320 kbps"),
    M4A("M4A (AAC)", "m4a", "-c:a aac -b:a 256k", "有损压缩，体积小，256 kbps"),
    FLAC("FLAC 无损", "flac", "-c:a flac -compression_level 5", "无损压缩，保留原始采样"),
    WAV("WAV 未压缩", "wav", "-c:a pcm_s16le", "完全不压缩，体积最大"),
    COPY("保持原样", "", "-c:a copy", "只解密和修正扩展名，不做二次压缩");

    val isLossless: Boolean
        get() = this == FLAC || this == WAV || this == COPY
}
