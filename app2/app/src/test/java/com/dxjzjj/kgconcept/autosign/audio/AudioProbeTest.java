package com.dxjzjj.kgconcept.autosign.audio;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AudioProbeTest {

    private static AudioProbeResult probe(String name, String header) {
        return AudioProbe.INSTANCE.probeResult(name,
                new ByteArrayInputStream(header.getBytes(StandardCharsets.ISO_8859_1)));
    }

    private static AudioProbeResult probeBytes(String name, byte[] header) {
        return AudioProbe.INSTANCE.probeResult(name, new ByteArrayInputStream(header));
    }

    @Test
    public void detectsStandardContainers() {
        assertEquals(AudioFormat.MP3, probe("song.bin", "ID3\u0004\u0000\u0000\u0000\u0000\u0000\u0000").getFormat());
        assertEquals(AudioFormat.FLAC, probe("song.bin", "fLaC\u0000\u0000\u0000\u0000").getFormat());
        assertEquals(AudioFormat.WAV, probe("song.bin", "RIFF1234WAVEfmt ").getFormat());
        assertEquals(AudioFormat.OGG, probe("song.bin", "OggS\u0000\u0002\u0000\u0000").getFormat());
        assertEquals(AudioFormat.M4A, probe("song.bin", "\u0000\u0000\u0000\u0018ftypM4A ").getFormat());
    }

    @Test
    public void detectsMp3FrameSync() {
        byte[] bytes = {(byte) 0xff, (byte) 0xfb, 0, 0};
        assertEquals(AudioFormat.MP3, probeBytes("song.bin", bytes).getFormat());
    }

    @Test
    public void encryptedExtensionsMapToTheirDecoder() {
        assertEquals(ProtectedFormat.NCM, probe("SONG.NCM", "CTENFDAM").getProtectedFormat());
        assertEquals(ProtectedFormat.QMC_MP3, probe("song.QMC3", "anything").getProtectedFormat());
        assertEquals(ProtectedFormat.QMC_MP3, probe("song.qmc0", "anything").getProtectedFormat());
        assertEquals(ProtectedFormat.QMC_FLAC, probe("song.qmcflac", "anything").getProtectedFormat());
        assertEquals(ProtectedFormat.QMC_OGG, probe("song.qmcogg", "anything").getProtectedFormat());

        AudioProbeResult kgm = probe("SONG.KGM", "ID3\u0004\u0000");
        assertEquals(AudioFormat.ENCRYPTED, kgm.getFormat());
        assertEquals(ProtectedFormat.KGM, kgm.getProtectedFormat());
        assertTrue(kgm.getProtectedFormat().isSupported());
    }

    @Test
    public void kgmMagicWinsOverFakeFlacExtension() {
        byte[] header = {
                0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
                (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f, (byte) 0xf9,
                (byte) 0x91, (byte) 0xe4
        };
        AudioProbeResult result = probeBytes("song.flac", header);
        assertEquals(AudioFormat.ENCRYPTED, result.getFormat());
        assertEquals(ProtectedFormat.KGM, result.getProtectedFormat());
    }

    /**
     * A real 3.4.x download: same first 13 magic bytes, different last 3.
     * Comparing all 16 rejected the file, so only 13 may be compared.
     */
    @Test
    public void kgmMagicMatchesOnFirst13BytesOnly() {
        byte[] header = {
                0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
                (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f,
                (byte) 0xff, (byte) 0x99, 0x14
        };
        AudioProbeResult result = probeBytes("song.kgm.flac", header);
        assertEquals(AudioFormat.ENCRYPTED, result.getFormat());
        assertEquals(ProtectedFormat.KGM, result.getProtectedFormat());
    }

    @Test
    public void kgmMagicRejectsDifferentPrefix() {
        byte[] header = {
                0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
                (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x00,
                (byte) 0xff, (byte) 0x99, 0x14
        };
        AudioProbeResult result = probeBytes("song.flac", header);
        assertFalse(result.getProtectedFormat() == ProtectedFormat.KGM);
    }

    @Test
    public void vprMagicIsDetected() {
        byte[] header = {
                0x05, 0x28, (byte) 0xbc, (byte) 0x96, (byte) 0xe9, (byte) 0xe4, 0x5a, 0x43,
                (byte) 0x91, (byte) 0xaa, (byte) 0xbd, (byte) 0xd0, 0x7a, (byte) 0xf5,
                0x36, 0x31
        };
        AudioProbeResult result = probeBytes("song.vpr", header);
        assertEquals(AudioFormat.ENCRYPTED, result.getFormat());
        assertEquals(ProtectedFormat.VPR, result.getProtectedFormat());
    }

    @Test
    public void unknownEncryptedExtensionHasNoDecoder() {
        AudioProbeResult result = probe("song.tkm", "anything");
        assertEquals(AudioFormat.ENCRYPTED, result.getFormat());
        assertFalse(result.getProtectedFormat().isSupported());
    }

    @Test
    public void kggHasNoDecoder() {
        AudioProbeResult result = probe("song.kgg", "anything");
        assertEquals(AudioFormat.ENCRYPTED, result.getFormat());
        assertFalse(result.getProtectedFormat().isSupported());
    }

    @Test
    public void unknownDataStaysUnknown() {
        AudioProbeResult result = probe("song.bin", "not an audio file");
        assertEquals(AudioFormat.UNKNOWN, result.getFormat());
        assertFalse(result.getProtectedFormat().isSupported());
    }
}
