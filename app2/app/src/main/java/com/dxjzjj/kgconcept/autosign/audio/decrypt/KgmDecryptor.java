package com.dxjzjj.kgconcept.autosign.audio.decrypt;

import android.content.Context;

import org.tukaani.xz.XZInputStream;

import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * KGM / KGMA / VPR decoder for Kugou v3 and v4 containers.
 *
 * Container layout (read off real 3.4.x downloads):
 *
 * <pre>
 * @0x00   13-byte magic (the classic 16-byte constant's first 13 bytes are
 *         stable; bytes 14-16 vary between builds, so only 13 are compared)
 * @0x10   u32 LE  audio offset (1024)
 * @0x14   u32 LE  crypto version (3 or 4; 5 means KGG, unsupported)
 * @0x1C   16-byte per-file key material
 * @offset encrypted audio
 * </pre>
 *
 * The cipher is a blockwise XOR driven by two tables:
 *
 * <ul>
 *   <li>a 272-byte fixed table {@code MEND}</li>
 *   <li>a 73 MiB public key stream, shipped xz-compressed as {@code kugou_key.xz}</li>
 * </ul>
 *
 * For each 16-byte block b, the phase is {@code b % 17} and one public key byte
 * {@code pub[b]} applies to the whole block. Per column c within the block:
 *
 * <pre>
 *   plain = scramble(cipher ^ ownKey[(phase * 16 + c) % 17])
 *         ^ scramble(pub[b] ^ MEND[(phase * 16 + c) % 272])
 *   scramble(x) = x ^ ((x &amp; 0x0F) &lt;&lt; 4)
 * </pre>
 *
 * The reference implementation precomputes a 256x256x16 table per phase for
 * speed; evaluating the expression inline produces byte-identical output and
 * avoids 17 MiB of lookups, which matters on a phone.
 *
 * Ported from music-geshizhuanhuan (MIT). The key stream is public data from
 * the unlock-music project.
 */
public final class KgmDecryptor {

    /** First 13 bytes are stable across Kugou builds. */
    private static final int MAGIC_LEN = 13;
    private static final byte[] KGM_MAGIC_PREFIX = {
            0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
            (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f
    };

    private static final int HEADER_READ = 1024;
    private static final int BLOCK = 16;
    private static final int OWN_KEY_LEN = 17;
    private static final int PHASES = 17;

    /** 272-byte fixed transform table. */
    private static final byte[] MEND = {
            (byte) 0xB8, (byte) 0xD5, 0x3D, (byte) 0xB2, (byte) 0xE9, (byte) 0xAF, 0x78, (byte) 0x8C,
            (byte) 0x83, 0x33, 0x71, 0x51, 0x76, (byte) 0xA0, (byte) 0xCD, 0x37,
            0x2F, 0x3E, 0x35, (byte) 0x8D, (byte) 0xA9, (byte) 0xBE, (byte) 0x98, (byte) 0xB7,
            (byte) 0xE7, (byte) 0x8C, 0x22, (byte) 0xCE, 0x5A, 0x61, (byte) 0xDF, 0x68,
            0x69, (byte) 0x89, (byte) 0xFE, (byte) 0xA5, (byte) 0xB6, (byte) 0xDE, (byte) 0xA9, 0x77,
            (byte) 0xFC, (byte) 0xC8, (byte) 0xBD, (byte) 0xBD, (byte) 0xE5, 0x6D, 0x3E, 0x5A,
            0x36, (byte) 0xEF, 0x69, 0x4E, (byte) 0xBE, (byte) 0xE1, (byte) 0xE9, 0x66,
            0x1C, (byte) 0xF3, (byte) 0xD9, 0x02, (byte) 0xB6, (byte) 0xF2, 0x12, (byte) 0x9B,
            0x44, (byte) 0xD0, 0x6F, (byte) 0xB9, 0x35, (byte) 0x89, (byte) 0xB6, 0x46,
            0x6D, 0x73, (byte) 0x82, 0x06, 0x69, (byte) 0xC1, (byte) 0xED, (byte) 0xD7,
            (byte) 0x85, (byte) 0xC2, 0x30, (byte) 0xDF, (byte) 0xA2, 0x62, (byte) 0xBE, 0x79,
            0x2D, 0x62, 0x62, 0x3D, 0x0D, 0x7E, (byte) 0xBE, 0x48,
            (byte) 0x89, 0x23, 0x02, (byte) 0xA0, (byte) 0xE4, (byte) 0xD5, 0x75, 0x51,
            0x32, 0x02, 0x53, (byte) 0xFD, 0x16, 0x3A, 0x21, 0x3B,
            0x16, 0x0F, (byte) 0xC3, (byte) 0xB2, (byte) 0xBB, (byte) 0xB3, (byte) 0xE2, (byte) 0xBA,
            0x3A, 0x3D, 0x13, (byte) 0xEC, (byte) 0xF6, 0x01, 0x45, (byte) 0x84,
            (byte) 0xA5, 0x70, 0x0F, (byte) 0x93, 0x49, 0x0C, 0x64, (byte) 0xCD,
            0x31, (byte) 0xD5, (byte) 0xCC, 0x4C, 0x07, 0x01, (byte) 0x9E, 0x00,
            0x1A, 0x23, (byte) 0x90, (byte) 0xBF, (byte) 0x88, 0x1E, 0x3B, (byte) 0xAB,
            (byte) 0xA6, 0x3E, (byte) 0xC4, 0x73, 0x47, 0x10, 0x7E, 0x3B,
            0x5E, (byte) 0xBC, (byte) 0xE3, 0x00, (byte) 0x84, (byte) 0xFF, 0x09, (byte) 0xD4,
            (byte) 0xE0, (byte) 0x89, 0x0F, 0x5B, 0x58, 0x70, 0x4F, (byte) 0xFB,
            0x65, (byte) 0xD8, 0x5C, 0x53, 0x1B, (byte) 0xD3, (byte) 0xC8, (byte) 0xC6,
            (byte) 0xBF, (byte) 0xEF, (byte) 0x98, (byte) 0xB0, 0x50, 0x4F, 0x0F, (byte) 0xEA,
            (byte) 0xE5, (byte) 0x83, 0x58, (byte) 0x8C, 0x28, 0x2C, (byte) 0x84, 0x67,
            (byte) 0xCD, (byte) 0xD0, (byte) 0x9E, 0x47, (byte) 0xDB, 0x27, 0x50, (byte) 0xCA,
            (byte) 0xF4, 0x63, 0x63, (byte) 0xE8, (byte) 0x97, 0x7F, 0x1B, 0x4B,
            0x0C, (byte) 0xC2, (byte) 0xC1, 0x21, 0x4C, (byte) 0xCC, 0x58, (byte) 0xF5,
            (byte) 0x94, 0x52, (byte) 0xA3, (byte) 0xF3, (byte) 0xD3, (byte) 0xE0, 0x68, (byte) 0xF4,
            0x00, 0x23, (byte) 0xF3, 0x5E, 0x0A, 0x7B, (byte) 0x93, (byte) 0xDD,
            (byte) 0xAB, 0x12, (byte) 0xB2, 0x13, (byte) 0xE8, (byte) 0x84, (byte) 0xD7, (byte) 0xA7,
            (byte) 0x9F, 0x0F, 0x32, 0x4C, 0x55, 0x1D, 0x04, 0x36,
            0x52, (byte) 0xDC, 0x03, (byte) 0xF3, (byte) 0xF9, 0x4E, 0x42, (byte) 0xE9,
            0x3D, 0x61, (byte) 0xEF, 0x7C, (byte) 0xB6, (byte) 0xB3, (byte) 0x93, 0x50,
    };

    private static final String KEY_ASSET = "kugou_key.xz";
    private static final String KEY_FILE = "kugou-key.bin";
    private static final Object KEY_LOCK = new Object();
    private static volatile MappedByteBuffer cachedKey;

    /** Result of a decode. */
    public static final class Decoded {
        public final String extension;
        public final String mimeType;

        Decoded(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }
    }

    private KgmDecryptor() {
    }

    public static boolean hasMagic(byte[] header) {
        if (header.length < MAGIC_LEN) {
            return false;
        }
        for (int i = 0; i < MAGIC_LEN; i++) {
            if (header[i] != KGM_MAGIC_PREFIX[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Decodes a v3/v4 KGM/VPR/KGMA container into {@code output}.
     *
     * @throws UnsupportedVariant when the container is v5 (KGG) or a version
     *                            this build does not implement
     */
    public static Decoded decode(Context context, InputStream rawInput, OutputStream output)
            throws Exception {
        MappedByteBuffer keyStream = keyStream(context);

        InputStream input = rawInput.markSupported()
                ? rawInput : new java.io.BufferedInputStream(rawInput, 64 * 1024);

        byte[] header = readBytes(input, HEADER_READ);
        if (!hasMagic(header)) {
            throw new IOException("不是 KGM 文件");
        }

        int audioOffset = readIntLe(header, 0x10);
        int cryptoVersion = readIntLe(header, 0x14);
        if (cryptoVersion == 5) {
            throw new UnsupportedVariant("KGG（v5）需要酷狗客户端密钥库，暂不支持");
        }
        if (cryptoVersion != 3 && cryptoVersion != 4) {
            throw new UnsupportedVariant("未支持的酷狗加密版本 v" + cryptoVersion);
        }
        if (audioOffset < HEADER_READ || audioOffset > 64 * 1024) {
            throw new IOException("KGM 音频偏移异常: " + audioOffset);
        }

        // 17-byte per-file key: 16 bytes from the header plus a zero pad.
        byte[] ownKey = new byte[OWN_KEY_LEN];
        System.arraycopy(header, 0x1C, ownKey, 0, 16);

        // The header block is 1024 bytes; skip any remainder before the audio.
        if (audioOffset > HEADER_READ) {
            skipFully(input, audioOffset - HEADER_READ);
        }

        int keyLength = keyStream.capacity();
        long audioOffsetConsumed = 0;   // bytes of audio processed so far
        byte[] buffer = new byte[1024 * 1024];

        while (true) {
            int read = input.read(buffer);
            if (read <= 0) {
                break;
            }
            decryptChunk(buffer, read, audioOffsetConsumed, ownKey, keyStream, keyLength);
            audioOffsetConsumed += read;
            output.write(buffer, 0, read);
        }

        return new Decoded("flac", "audio/flac");
    }

    /**
     * Decrypts one chunk in place.
     *
     * @param chunkStart absolute byte offset of {@code buffer[0]} within the
     *                   audio stream, so chunk boundaries never disturb the
     *                   16-byte block alignment
     */
    private static void decryptChunk(byte[] buffer, int length, long chunkStart,
                                     byte[] ownKey, MappedByteBuffer keyStream, int keyLength) {
        for (int i = 0; i < length; i++) {
            long absolute = chunkStart + i;
            long block = absolute / BLOCK;
            if (block >= keyLength) {
                // Past the end of the key stream: leave the tail untouched.
                return;
            }
            int column = (int) (absolute % BLOCK);
            int phase = (int) (block % PHASES);
            int ownIdx = (phase * BLOCK + column) % OWN_KEY_LEN;
            int mendIdx = (phase * BLOCK + column) % MEND.length;

            int pubValue = keyStream.get((int) block) & 0xFF;
            int cipher = buffer[i] & 0xFF;

            int left = scramble(cipher ^ (ownKey[ownIdx] & 0xFF));
            int right = scramble(pubValue ^ (MEND[mendIdx] & 0xFF));
            buffer[i] = (byte) (left ^ right);
        }
    }

    private static int scramble(int value) {
        return value ^ ((value & 0x0F) << 4);
    }

    // ------------------------------------------------------------ key stream

    /** Expands the bundled xz key on first use and maps it read-only. */
    public static MappedByteBuffer keyStream(Context context) throws IOException {
        MappedByteBuffer local = cachedKey;
        if (local != null) {
            return local;
        }
        synchronized (KEY_LOCK) {
            if (cachedKey != null) {
                return cachedKey;
            }
            File file = new File(context.getFilesDir(), KEY_FILE);
            if (!file.isFile() || file.length() < BLOCK) {
                unpackKey(context, file);
            }
            RandomAccessFile raf = new RandomAccessFile(file, "r");
            try {
                cachedKey = raf.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, raf.length());
            } finally {
                raf.close();
            }
            return cachedKey;
        }
    }

    private static void unpackKey(Context context, File target) throws IOException {
        File temp = new File(target.getParentFile(), KEY_FILE + ".tmp");
        InputStream assetInput = null;
        XZInputStream xzInput = null;
        FileOutputStream output = null;
        try {
            assetInput = context.getAssets().open(KEY_ASSET);
            xzInput = new XZInputStream(assetInput);
            output = new FileOutputStream(temp);
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = xzInput.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        } finally {
            if (output != null) {
                output.close();
            }
            if (xzInput != null) {
                xzInput.close();
            }
            if (assetInput != null) {
                assetInput.close();
            }
        }

        if (temp.length() < BLOCK) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException("酷狗公钥解压失败");
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("无法替换旧的酷狗公钥缓存");
        }
        if (!temp.renameTo(target)) {
            throw new IOException("无法保存酷狗公钥缓存");
        }
    }

    // --------------------------------------------------------------- helpers

    static String detectExtension(byte[] data, int length) {
        if (length >= 4 && data[0] == 'f' && data[1] == 'L' && data[2] == 'a' && data[3] == 'C') {
            return "flac";
        }
        if (length >= 4 && data[0] == 'O' && data[1] == 'g' && data[2] == 'g' && data[3] == 'S') {
            return "ogg";
        }
        if (length >= 3 && data[0] == 'I' && data[1] == 'D' && data[2] == '3') {
            return "mp3";
        }
        if (length >= 2 && (data[0] & 0xff) == 0xff && ((data[1] & 0xff) & 0xe0) == 0xe0) {
            return "mp3";
        }
        return "bin";
    }

    /** Thrown for a container version this build cannot open. */
    public static final class UnsupportedVariant extends IOException {
        public UnsupportedVariant(String message) {
            super(message);
        }
    }

    private static int readIntLe(byte[] data, int offset) {
        return (data[offset] & 0xff)
                | ((data[offset + 1] & 0xff) << 8)
                | ((data[offset + 2] & 0xff) << 16)
                | ((data[offset + 3] & 0xff) << 24);
    }

    private static byte[] readBytes(InputStream input, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = input.read(data, offset, length - offset);
            if (read < 0) {
                throw new EOFException("文件数据不完整");
            }
            offset += read;
        }
        return data;
    }

    private static void skipFully(InputStream input, int length) throws IOException {
        int remaining = length;
        while (remaining > 0) {
            long skipped = input.skip(remaining);
            if (skipped <= 0) {
                if (input.read() == -1) {
                    throw new EOFException("文件数据不完整");
                }
                skipped = 1;
            }
            remaining -= skipped;
        }
    }
}
