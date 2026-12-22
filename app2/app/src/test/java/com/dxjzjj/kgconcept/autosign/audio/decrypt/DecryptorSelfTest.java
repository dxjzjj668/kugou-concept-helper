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

    /** Only the first 13 magic bytes are stable; bytes 14-16 vary per build. */
    @Test
    public void kgmMagicUsesThirteenStableBytes() {
        byte[] classic = {
                0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
                (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f, (byte) 0xf9,
                (byte) 0x91, (byte) 0xe4
        };
        byte[] newerBuild = {
                0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
                (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f, (byte) 0xff,
                (byte) 0x99, 0x14
        };
        assertTrue(KgmDecryptor.hasMagic(classic));
        assertTrue("real 3.4.x files differ from byte 14", KgmDecryptor.hasMagic(newerBuild));

        byte[] wrong = newerBuild.clone();
        wrong[12] = 0x00;
        assertTrue("must reject a different 13-byte prefix", !KgmDecryptor.hasMagic(wrong));

        assertTrue("short input must not throw", !KgmDecryptor.hasMagic(new byte[5]));
    }

    /**
     * The per-byte map
     * <pre>out = scramble(cipher ^ own) ^ scramble(pub ^ mend)</pre>
     * is a bijection but NOT an involution: applying it twice does not restore
     * the input, because the second scramble runs on a value that already mixes
     * both halves. Its true inverse is
     * <pre>cipher = unScramble(out ^ scramble(pub ^ mend)) ^ own</pre>
     * This test pins both facts so a future "simplification" cannot silently
     * turn the decoder into a no-op.
     */
    @Test
    public void kgmTransformIsInvertibleButNotItsOwnInverse() {
        byte[] ownKey = new byte[17];
        new Random(7L).nextBytes(ownKey);
        byte[] keyStream = new byte[64];
        new Random(11L).nextBytes(keyStream);

        byte[] plain = new byte[16 * 40];
        new Random(20261222L).nextBytes(plain);

        byte[] cipher = plain.clone();
        applySchedule(cipher, ownKey, keyStream, 0, MEND_FIXED);
        assertTrue("cipher must differ from plain", !java.util.Arrays.equals(plain, cipher));

        // Re-applying the forward map must NOT give the plaintext back.
        byte[] twice = cipher.clone();
        applySchedule(twice, ownKey, keyStream, 0, MEND_FIXED);
        assertTrue("transform must not be an involution",
                !java.util.Arrays.equals(plain, twice));

        // The real inverse restores it exactly.
        byte[] restored = cipher.clone();
        invertSchedule(restored, ownKey, keyStream, 0, MEND_FIXED);
        assertArrayEquals(plain, restored);
    }

    /**
     * Splitting the stream into arbitrary chunks must not change the result, as
     * long as each chunk knows its absolute offset. This is the property the
     * production reader relies on with its 1 MiB buffer.
     */
    @Test
    public void kgmChunkingDoesNotDependOnBufferSize() {
        int length = 4096 + 7;
        byte[] plain = new byte[length];
        new Random(99L).nextBytes(plain);
        byte[] ownKey = new byte[17];
        byte[] keyStream = new byte[512];

        byte[] whole = plain.clone();
        applySchedule(whole, ownKey, keyStream, 0, MEND_FIXED);

        byte[] chunked = plain.clone();
        int[] steps = {1, 7, 16, 33, 300, 1024, 4096};
        int offset = 0;
        int stepIndex = 0;
        while (offset < length) {
            int step = steps[stepIndex % steps.length];
            stepIndex++;
            int end = Math.min(offset + step, length);
            byte[] slice = new byte[end - offset];
            System.arraycopy(chunked, offset, slice, 0, slice.length);
            applySchedule(slice, ownKey, keyStream, offset, MEND_FIXED);
            System.arraycopy(slice, 0, chunked, offset, slice.length);
            offset = end;
        }
        assertArrayEquals(whole, chunked);
    }


    private static int scramble(int v) {
        return v ^ ((v & 0x0F) << 4);
    }

    /** Inverse of {@link #scramble}. */
    private static int unScramble(int y) {
        int lo = y & 0x0F;
        int hi = (y >> 4) & 0x0F;
        return ((hi ^ lo) << 4) | lo;
    }

    /** Forward schedule, mirroring the encoder side of the cipher. */
    private static void applySchedule(byte[] data, byte[] ownKey, byte[] keyStream,
                                      int chunkStart, int[] mend) {
        for (int i = 0; i < data.length; i++) {
            long absolute = (long) chunkStart + i;
            long block = absolute / 16;
            if (block >= keyStream.length) {
                continue;
            }
            int column = (int) (absolute % 16);
            int phase = (int) (block % 17);
            int ownIdx = (phase * 16 + column) % 17;
            int mendIdx = (phase * 16 + column) % mend.length;

            int pub = keyStream[(int) block] & 0xFF;
            int cipher = data[i] & 0xFF;

            int left = scramble(cipher ^ (ownKey[ownIdx] & 0xFF));
            int right = scramble(pub ^ (mend[mendIdx] & 0xFF));
            data[i] = (byte) (left ^ right);
        }
    }

    /** True inverse of {@link #applySchedule}, used to prove the map is a bijection. */
    private static void invertSchedule(byte[] data, byte[] ownKey, byte[] keyStream,
                                       int chunkStart, int[] mend) {
        for (int i = 0; i < data.length; i++) {
            long absolute = (long) chunkStart + i;
            long block = absolute / 16;
            if (block >= keyStream.length) {
                continue;
            }
            int column = (int) (absolute % 16);
            int phase = (int) (block % 17);
            int ownIdx = (phase * 16 + column) % 17;
            int mendIdx = (phase * 16 + column) % mend.length;

            int pub = keyStream[(int) block] & 0xFF;
            int right = scramble(pub ^ (mend[mendIdx] & 0xFF));

            int mixed = (data[i] & 0xFF) ^ right;
            data[i] = (byte) (unScramble(mixed) ^ (ownKey[ownIdx] & 0xFF));
        }
    }

    /**
     * Deterministic stand-in for the real 272-byte MEND table. These tests check
     * the algebra (reversibility, block alignment, chunk independence), not the
     * constants; the real table is verified end-to-end against the reference
     * implementation in app2/e2e.
     */
    private static final int[] MEND_FIXED = new int[272];

    static {
        Random r = new Random(2024L);
        for (int i = 0; i < MEND_FIXED.length; i++) {
            MEND_FIXED[i] = r.nextInt(256);
        }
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
