import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * End-to-end harness: decodes a real .ncm with the production decoder and
 * compares the result to the known plaintext, so a passing run proves the
 * whole header/AES/keybox/metadata pipeline (not just unit arithmetic).
 *
 * Run: java -cp <classes> NcmE2e <input.ncm> <out.mp3> <expected.bin>
 */
public final class NcmE2e {

    public static void main(String[] args) throws Exception {
        File input = new File(args[0]);
        File output = new File(args[1]);
        File expected = new File(args[2]);

        byte[] plain;
        try (FileInputStream in = new FileInputStream(input);
             FileOutputStream out = new FileOutputStream(output)) {
            com.dxjzjj.kgconcept.autosign.audio.decrypt.NcmDecryptor.Decoded decoded =
                    com.dxjzjj.kgconcept.autosign.audio.decrypt.NcmDecryptor.decode(in, out);
            plain = readAll(expected);
            System.out.println("decoder extension = " + decoded.extension);
            System.out.println("decoder suggested name = " + decoded.suggestedBaseName());
            System.out.println("decoder artist = " + decoded.artist);
            System.out.println("decoder album = " + decoded.album);
        }

        byte[] produced = readAll(output);
        // MP3 path prepends an ID3 tag; the payload follows it.
        int offset = 0;
        if (produced.length >= 10 && produced[0] == 'I' && produced[1] == 'D' && produced[2] == '3') {
            int size = ((produced[6] & 0x7f) << 21) | ((produced[7] & 0x7f) << 14)
                    | ((produced[8] & 0x7f) << 7) | (produced[9] & 0x7f);
            offset = 10 + size;
            System.out.println("skipping ID3 tag of " + size + " bytes");
        }
        int payloadLength = produced.length - offset;
        if (payloadLength != plain.length) {
            System.out.println("FAIL length: produced " + payloadLength + " vs expected " + plain.length);
            System.exit(1);
        }
        for (int i = 0; i < plain.length; i++) {
            if (produced[offset + i] != plain[i]) {
                System.out.println("FAIL byte mismatch at " + i);
                System.exit(1);
            }
        }
        System.out.println("PASS audio payload identical (" + plain.length + " bytes)");
    }

    private static byte[] readAll(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int offset = 0;
            while (offset < data.length) {
                int read = in.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
            return data;
        }
    }
}
