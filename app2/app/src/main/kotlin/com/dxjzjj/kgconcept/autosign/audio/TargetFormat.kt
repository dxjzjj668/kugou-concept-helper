package com.dxjzjj.kgconcept.autosign.audio

/** Output formats the converter can produce. */
enum class TargetFormat(val label: String, val extension: String, val ffmpegArgs: String) {
    MP3("MP3", "mp3", "-c:a libmp3lame -b:a 320k"),
    M4A("M4A (AAC)", "m4a", "-c:a aac -b:a 256k"),
    FLAC("FLAC 无损", "flac", "-c:a flac -compression_level 5"),
    WAV("WAV 未压缩", "wav", "-c:a pcm_s16le"),
    COPY("保持原样", "", "-c:a copy");

    val isLossless: Boolean
        get() = this == FLAC || this == WAV || this == COPY
}
