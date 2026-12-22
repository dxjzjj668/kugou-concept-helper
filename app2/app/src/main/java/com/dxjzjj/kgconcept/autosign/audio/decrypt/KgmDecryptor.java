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
 * KGM / KGMA / VPR decoder.
 *
 * The XOR key schedule needs a 78 MiB mask table. music_decode ships it as an
 * xz-compressed asset which is expanded once into app-private storage and then
 * memory-mapped, so the RSS cost stays low while decoding stays fast.
 *
 * Ported from music-decode (MIT) + unlock-music KGM implementation (BSD-3-Clause).
 */
public final class KgmDecryptor {

    private static final byte[] KGM_HEADER = {
            0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
            (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f, (byte) 0xf9, (byte) 0x91, (byte) 0xe4
    };
    private static final byte[] VPR_HEADER = {
            0x05, 0x28, (byte) 0xbc, (byte) 0x96, (byte) 0xe9, (byte) 0xe4, 0x5a, 0x43,
            (byte) 0x91, (byte) 0xaa, (byte) 0xbd, (byte) 0xd0, 0x7a, (byte) 0xf5, 0x36, 0x31
    };
    private static final byte[] KGM_KEY = {
            0x2a, (byte) 0xd6, 0x01, 0x3b, 0x64, (byte) 0xf9, (byte) 0x9f, 0x01, (byte) 0x8c,
            (byte) 0xa6, 0x49, (byte) 0xe5, (byte) 0xf0, 0x5d, 0x3f, (byte) 0xa7, 0x2b
    };
    private static final byte[] VPR_KEY = {
            0x05, 0x28, (byte) 0xbc, (byte) 0x96, (byte) 0xe9, (byte) 0xe4, 0x5a, 0x43, (byte) 0x91,
            (byte) 0xaa, (byte) 0xbd, (byte) 0xd0, 0x7a, (byte) 0xf5, 0x36, 0x31, 0x00
    };

    static final long MASK_SIZE = 81979061L;
    private static final String MASK_ASSET = "kgm.mask";
    private static final String MASK_FILE = "kgm-mask.bin";
    private static final Object MASK_LOCK = new Object();
    private static volatile MappedByteBuffer cachedMask;

    /** Result of a decode: the real container that was hiding inside. */
    public static final class Decoded {
        public final String extension;
        public final String mimeType;

        Decoded(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }
    }

    /**
     * Thrown when the header parsed fine but the payload did not decrypt into a
     * recognisable audio container. Distinguishing this from a generic IO error
     * lets the UI say "this build's encryption is not supported" instead of
     * handing the user a file that will not play.
     */
    public static final class UnsupportedVariant extends IOException {
        public UnsupportedVariant(String message) {
            super(message);
        }
    }

    private KgmDecryptor() {
    }

    public static boolean looksLikeVpr(byte[] header) {
        return startsWith(header, VPR_HEADER);
    }

    public static boolean looksLikeKgm(byte[] header) {
        return startsWith(header, KGM_HEADER);
    }

    /**
     * Decodes a KGM/KGMA/VPR file. The mask is expanded on first use, which
     * takes a moment and ~78 MiB of private storage.
     */
    public static Decoded decode(Context context, InputStream rawInput, OutputStream output)
            throws Exception {
        MappedByteBuffer mask = mask(context);

        InputStream input = rawInput.markSupported()
                ? rawInput : new java.io.BufferedInputStream(rawInput, 64 * 1024);
        byte[] header = readBytes(input, 44);
        int headerLength = readIntLe(header, 16);
        if (headerLength < 44) {
            throw new IOException("KGM 文件头长度无效");
        }
        byte[] predefinedKey = new byte[16];
        System.arraycopy(header, 28, predefinedKey, 0, predefinedKey.length);
        skipFully(input, headerLength - 44);

        boolean vpr = looksLikeVpr(header);
        byte[] formatKey = vpr ? VPR_KEY : KGM_KEY;

        byte[] buffer = new byte[1024 * 1024];
        int read = input.read(buffer);
        if (read <= 0) {
            throw new IOException("KGM 音频数据为空");
        }
        long offset = decryptChunk(buffer, read, 0, predefinedKey, mask, formatKey);

        String extension = detectExtension(buffer, read);
        if ("bin".equals(extension)) {
            // The header was structurally valid but the payload is not audio:
            // this build uses a different key schedule than the one we know.
            throw new UnsupportedVariant("这个版本的酷狗加密格式暂不支持");
        }
        output.write(buffer, 0, read);
        while ((read = input.read(buffer)) != -1) {
            offset = decryptChunk(buffer, read, offset, predefinedKey, mask, formatKey);
            output.write(buffer, 0, read);
        }

        return new Decoded(extension, mimeOf(extension));
    }

    // ---------------------------------------------------------------- mask

    /** Expands the bundled xz asset on first call and maps it read-only. */
    public static MappedByteBuffer mask(Context context) throws IOException {
        MappedByteBuffer local = cachedMask;
        if (local != null) {
            return local;
        }
        synchronized (MASK_LOCK) {
            if (cachedMask != null) {
                return cachedMask;
            }
            File file = new File(context.getFilesDir(), MASK_FILE);
            if (!file.isFile() || file.length() != MASK_SIZE) {
                unpackMask(context, file);
            }
            RandomAccessFile raf = new RandomAccessFile(file, "r");
            try {
                cachedMask = raf.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, MASK_SIZE);
            } finally {
                raf.close();
            }
            return cachedMask;
        }
    }

    /** True when the mask is already expanded, so callers can show a hint. */
    public static boolean maskReady(Context context) {
        if (cachedMask != null) {
            return true;
        }
        File file = new File(context.getFilesDir(), MASK_FILE);
        return file.isFile() && file.length() == MASK_SIZE;
    }

    private static void unpackMask(Context context, File target) throws IOException {
        File temp = new File(target.getParentFile(), MASK_FILE + ".tmp");
        InputStream assetInput = null;
        XZInputStream xzInput = null;
        FileOutputStream output = null;
        try {
            assetInput = context.getAssets().open(MASK_ASSET);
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

        if (temp.length() != MASK_SIZE) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException("KGM 掩码解压长度异常");
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("无法替换旧的 KGM 掩码缓存");
        }
        if (!temp.renameTo(target)) {
            throw new IOException("无法保存 KGM 掩码缓存");
        }
    }

    // -------------------------------------------------------------- crypto

    private static long decryptChunk(byte[] buffer, int length, long offset, byte[] predefinedKey,
                                     MappedByteBuffer mask, byte[] formatKey) {
        for (int i = 0; i < length; i++, offset++) {
            int value = (predefinedKey[(int) (offset % predefinedKey.length)] & 0xff)
                    ^ (mask.get((int) (offset % MASK_SIZE)) & 0xff)
                    ^ (formatKey[(int) (offset % formatKey.length)] & 0xff);
            value ^= (value << 4) & 0xf0;
            buffer[i] = (byte) ((buffer[i] & 0xff) ^ value);
        }
        return offset;
    }

    // ------------------------------------------------------------- helpers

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

    private static String mimeOf(String extension) {
        switch (extension) {
            case "flac":
                return "audio/flac";
            case "ogg":
                return "audio/ogg";
            case "mp3":
                return "audio/mpeg";
            default:
                return "application/octet-stream";
        }
    }

    private static boolean startsWith(byte[] actual, byte[] expected) {
        if (actual.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (actual[i] != expected[i]) {
                return false;
            }
        }
        return true;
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
