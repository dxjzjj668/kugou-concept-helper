package com.dxjzjj.kgconcept.autosign.audio.decrypt;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * QMC (QQ Music) decoder — a pure XOR keystream, no container header at all.
 *
 * Ported from music-decode (MIT); the seed stream itself is adapted from
 * Preburger/qmc-decoder (MIT).
 */
public final class QmcDecryptor {

    /** Output extension for a given QMC flavour. */
    public enum Kind {
        MP3("mp3", "audio/mpeg"),
        FLAC("flac", "audio/flac"),
        OGG("ogg", "audio/ogg");

        public final String extension;
        public final String mimeType;

        Kind(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }
    }

    private QmcDecryptor() {
    }

    /** Streams the whole file through the keystream. Does not close either stream. */
    public static void decode(InputStream input, OutputStream output) throws IOException {
        Seed seed = new Seed();
        byte[] buffer = new byte[1024 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            for (int i = 0; i < read; i++) {
                buffer[i] = (byte) ((buffer[i] & 0xff) ^ seed.next());
            }
            output.write(buffer, 0, read);
        }
    }

    private static final class Seed {
        private final int[][] seedMap = {
                {0x4a, 0xd6, 0xca, 0x90, 0x67, 0xf7, 0x52},
                {0x5e, 0x95, 0x23, 0x9f, 0x13, 0x11, 0x7e},
                {0x47, 0x74, 0x3d, 0x90, 0xaa, 0x3f, 0x51},
                {0xc6, 0x09, 0xd5, 0x9f, 0xfa, 0x66, 0xf9},
                {0xf3, 0xd6, 0xa1, 0x90, 0xa0, 0xf7, 0xf0},
                {0x1d, 0x95, 0xde, 0x9f, 0x84, 0x11, 0xf4},
                {0x0e, 0x74, 0xbb, 0x90, 0xbc, 0x3f, 0x92},
                {0x00, 0x09, 0x5b, 0x9f, 0x62, 0x66, 0xa1}
        };
        private int x = -1;
        private int y = 8;
        private int dx = 1;
        private int index = -1;

        int next() {
            index++;
            int result;
            if (x < 0) {
                dx = 1;
                y = (8 - y) % 8;
                result = 0xc3;
            } else if (x > 6) {
                dx = -1;
                y = 7 - y;
                result = 0xd8;
            } else {
                result = seedMap[y][x];
            }
            x += dx;
            if (index == 0x8000 || (index > 0x8000 && (index + 1) % 0x8000 == 0)) {
                return next();
            }
            return result;
        }
    }
}
