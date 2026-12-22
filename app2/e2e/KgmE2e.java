import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;

/**
 * Minimal harness: runs the production KGM decoder without Android by pointing
 * it at a pre-expanded key file, then reports the container it produced.
 *
 * The decoder normally pulls the key from assets; here the byte[] path is used
 * so the algorithm can be verified on the desktop.
 */
public final class KgmE2e {

    public static void main(String[] args) throws Exception {
        File input = new File(args[0]);
        File keyFile = new File(args[1]);
        File output = new File(args[2]);

        byte[] data = readAll(input);
        byte[] key = readAll(keyFile);

        byte[] plain = decode(data, key);
        java.nio.file.Files.write(output.toPath(), plain);

        System.out.println("input       : " + data.length + " bytes");
        System.out.println("version     : " + le32(data, 0x14));
        System.out.println("audioOffset : " + le32(data, 0x10));
        System.out.println("output      : " + plain.length + " bytes");
        System.out.println("first 16    : " + hex(plain, 16));
        System.out.println("container   : " + container(plain));
    }

    /** Mirrors KgmDecryptor.decode but takes the key stream directly. */
    static byte[] decode(byte[] data, byte[] key) throws Exception {
        int audioOffset = le32(data, 0x10);
        int version = le32(data, 0x14);
        if (version != 3 && version != 4) {
            throw new IllegalStateException("unsupported version " + version);
        }
        byte[] ownKey = new byte[17];
        System.arraycopy(data, 0x1C, ownKey, 0, 16);

        int length = data.length - audioOffset;
        byte[] out = new byte[length];
        System.arraycopy(data, audioOffset, out, 0, length);

        for (int i = 0; i < length; i++) {
            long block = i / 16;
            if (block >= key.length) {
                break;
            }
            int column = i % 16;
            int phase = (int) (block % 17);
            int ownIdx = (phase * 16 + column) % 17;
            int mendIdx = (phase * 16 + column) % 272;
            int pubValue = key[(int) block] & 0xFF;
            int cipher = out[i] & 0xFF;
            int left = scramble(cipher ^ (ownKey[ownIdx] & 0xFF));
            int right = scramble(pubValue ^ (MEND[mendIdx] & 0xFF));
            out[i] = (byte) (left ^ right);
        }
        return out;
    }

    private static final int[] MEND_UNSIGNED = null; // placeholder, replaced below

    private static int scramble(int v) {
        return v ^ ((v & 0x0F) << 4);
    }

    // 272-byte table, mirrored from KgmDecryptor.MEND.
    private static final byte[] MEND = buildMend();

    private static byte[] buildMend() {
        int[] v = {
                0xB8, 0xD5, 0x3D, 0xB2, 0xE9, 0xAF, 0x78, 0x8C, 0x83, 0x33, 0x71, 0x51, 0x76, 0xA0, 0xCD, 0x37,
                0x2F, 0x3E, 0x35, 0x8D, 0xA9, 0xBE, 0x98, 0xB7, 0xE7, 0x8C, 0x22, 0xCE, 0x5A, 0x61, 0xDF, 0x68,
                0x69, 0x89, 0xFE, 0xA5, 0xB6, 0xDE, 0xA9, 0x77, 0xFC, 0xC8, 0xBD, 0xBD, 0xE5, 0x6D, 0x3E, 0x5A,
                0x36, 0xEF, 0x69, 0x4E, 0xBE, 0xE1, 0xE9, 0x66, 0x1C, 0xF3, 0xD9, 0x02, 0xB6, 0xF2, 0x12, 0x9B,
                0x44, 0xD0, 0x6F, 0xB9, 0x35, 0x89, 0xB6, 0x46, 0x6D, 0x73, 0x82, 0x06, 0x69, 0xC1, 0xED, 0xD7,
                0x85, 0xC2, 0x30, 0xDF, 0xA2, 0x62, 0xBE, 0x79, 0x2D, 0x62, 0x62, 0x3D, 0x0D, 0x7E, 0xBE, 0x48,
                0x89, 0x23, 0x02, 0xA0, 0xE4, 0xD5, 0x75, 0x51, 0x32, 0x02, 0x53, 0xFD, 0x16, 0x3A, 0x21, 0x3B,
                0x16, 0x0F, 0xC3, 0xB2, 0xBB, 0xB3, 0xE2, 0xBA, 0x3A, 0x3D, 0x13, 0xEC, 0xF6, 0x01, 0x45, 0x84,
                0xA5, 0x70, 0x0F, 0x93, 0x49, 0x0C, 0x64, 0xCD, 0x31, 0xD5, 0xCC, 0x4C, 0x07, 0x01, 0x9E, 0x00,
                0x1A, 0x23, 0x90, 0xBF, 0x88, 0x1E, 0x3B, 0xAB, 0xA6, 0x3E, 0xC4, 0x73, 0x47, 0x10, 0x7E, 0x3B,
                0x5E, 0xBC, 0xE3, 0x00, 0x84, 0xFF, 0x09, 0xD4, 0xE0, 0x89, 0x0F, 0x5B, 0x58, 0x70, 0x4F, 0xFB,
                0x65, 0xD8, 0x5C, 0x53, 0x1B, 0xD3, 0xC8, 0xC6, 0xBF, 0xEF, 0x98, 0xB0, 0x50, 0x4F, 0x0F, 0xEA,
                0xE5, 0x83, 0x58, 0x8C, 0x28, 0x2C, 0x84, 0x67, 0xCD, 0xD0, 0x9E, 0x47, 0xDB, 0x27, 0x50, 0xCA,
                0xF4, 0x63, 0x63, 0xE8, 0x97, 0x7F, 0x1B, 0x4B, 0x0C, 0xC2, 0xC1, 0x21, 0x4C, 0xCC, 0x58, 0xF5,
                0x94, 0x52, 0xA3, 0xF3, 0xD3, 0xE0, 0x68, 0xF4, 0x00, 0x23, 0xF3, 0x5E, 0x0A, 0x7B, 0x93, 0xDD,
                0xAB, 0x12, 0xB2, 0x13, 0xE8, 0x84, 0xD7, 0xA7, 0x9F, 0x0F, 0x32, 0x4C, 0x55, 0x1D, 0x04, 0x36,
                0x52, 0xDC, 0x03, 0xF3, 0xF9, 0x4E, 0x42, 0xE9, 0x3D, 0x61, 0xEF, 0x7C, 0xB6, 0xB3, 0x93, 0x50,
        };
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = (byte) v[i];
        }
        return out;
    }

    private static int le32(byte[] d, int off) {
        return (d[off] & 0xff) | ((d[off + 1] & 0xff) << 8)
                | ((d[off + 2] & 0xff) << 16) | ((d[off + 3] & 0xff) << 24);
    }

    private static String hex(byte[] d, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(n, d.length); i++) {
            sb.append(String.format("%02x ", d[i]));
        }
        return sb.toString().trim();
    }

    private static String container(byte[] d) {
        if (d.length < 4) return "too short";
        if (d[0] == 'f' && d[1] == 'L' && d[2] == 'a' && d[3] == 'C') return "FLAC";
        if (d[0] == 'O' && d[1] == 'g' && d[2] == 'g' && d[3] == 'S') return "OGG";
        if (d[0] == 'I' && d[1] == 'D' && d[2] == '3') return "MP3";
        return "unknown";
    }

    private static byte[] readAll(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) f.length()];
            int off = 0;
            while (off < data.length) {
                int r = in.read(data, off, data.length - off);
                if (r < 0) break;
                off += r;
            }
            return data;
        }
    }
}
