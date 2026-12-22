package com.dxjzjj.kgconcept.autosign.audio.decrypt;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class DecryptorSelfTest {

    /** QMC is pure XOR, so decoding twice must return the original bytes. */
    @Test
    public void qmcKeystreamIsItsOwnInverse() throws Exception {
        byte[] original = randomBytes(300_000);
        ByteArrayOutputStream first = new ByteArrayOutputStream();
        QmcDecryptor.decode(new ByteArrayInputStream(original), first);
        byte[] scrambled = first.toByteArray();
        assertEquals(original.length, scrambled.length);
        assertTrue("keystream must actually change bytes", !java.util.Arrays.equals(original, scrambled));

        ByteArrayOutputStream second = new ByteArrayOutputStream();
        QmcDecryptor.decode(new ByteArrayInputStream(scrambled), second);
        assertArrayEquals(original, second.toByteArray());
    }

    /** The QMC seed must stay deterministic across 0x8000 boundaries. */
    @Test
    public void qmcKeystreamIsStableAcrossBlockBoundaries() throws Exception {
        byte[] zeros = new byte[0x8000 * 2 + 17];
        ByteArrayOutputStream once = new ByteArrayOutputStream();
        QmcDecryptor.decode(new ByteArrayInputStream(zeros), once);
        ByteArrayOutputStream twice = new ByteArrayOutputStream();
        QmcDecryptor.decode(new ByteArrayInputStream(zeros), twice);
        assertArrayEquals(once.toByteArray(), twice.toByteArray());
    }

    /** Encrypted payloads must be recognised as their real container. */
    @Test
    public void kgmDetectsHiddenContainer() {
        byte[] flac = {'f', 'L', 'a', 'C', 0, 0, 0, 0};
        assertEquals("flac", KgmDecryptor.detectExtension(flac, flac.length));

        byte[] ogg = {'O', 'g', 'g', 'S', 0, 0, 0, 0};
        assertEquals("ogg", KgmDecryptor.detectExtension(ogg, ogg.length));

        byte[] id3 = {'I', 'D', '3', 4, 0, 0};
        assertEquals("mp3", KgmDecryptor.detectExtension(id3, id3.length));

        byte[] frame = {(byte) 0xff, (byte) 0xfb, 0, 0};
        assertEquals("mp3", KgmDecryptor.detectExtension(frame, frame.length));

        byte[] other = {1, 2, 3, 4};
        assertEquals("bin", KgmDecryptor.detectExtension(other, other.length));
    }

    @Test
    public void ncmRejectsForeignMagic() {
        byte[] notNcm = "NOTANCM!".getBytes();
        try {
            NcmDecryptor.decode(new ByteArrayInputStream(notNcm), new ByteArrayOutputStream());
            org.junit.Assert.fail("expected rejection of non-NCM data");
        } catch (Exception expected) {
            assertTrue(expected.getMessage() != null && expected.getMessage().contains("ncm"));
        }
    }

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        new Random(20261222L).nextBytes(data);
        return data;
    }
}
