import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

/** Prints the parsed metadata as UTF-8 hex so console code pages cannot lie. */
public final class NcmMeta {
    public static void main(String[] args) throws Exception {
        byte[] data;
        try (FileInputStream in = new FileInputStream(new File(args[0]))) {
            data = new byte[(int) new File(args[0]).length()];
            int off = 0;
            while (off < data.length) {
                int r = in.read(data, off, data.length - off);
                if (r < 0) break;
                off += r;
            }
        }
        java.io.ByteArrayOutputStream sink = new java.io.ByteArrayOutputStream();
        com.dxjzjj.kgconcept.autosign.audio.decrypt.NcmDecryptor.Decoded d =
                com.dxjzjj.kgconcept.autosign.audio.decrypt.NcmDecryptor.decode(
                        new java.io.ByteArrayInputStream(data), sink);

        StringBuilder sb = new StringBuilder();
        sb.append("TITLE   ").append(hex(d.title)).append("  = ").append(nullSafe(d.title)).append('\n');
        sb.append("ARTIST  ").append(hex(d.artist)).append("  = ").append(nullSafe(d.artist)).append('\n');
        sb.append("ALBUM   ").append(hex(d.album)).append("  = ").append(nullSafe(d.album)).append('\n');
        sb.append("EXT     ").append(d.extension).append('\n');
        sb.append("NAME    ").append(nullSafe(d.suggestedBaseName())).append('\n');
        sb.append("OUTLEN  ").append(sink.size()).append('\n');
        java.nio.file.Files.write(java.nio.file.Paths.get(args[1]),
                sb.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("wrote " + args[1]);
    }

    private static String nullSafe(String s) { return s == null ? "<null>" : s; }

    private static String hex(String s) {
        if (s == null) return "-";
        StringBuilder b = new StringBuilder();
        for (byte x : s.getBytes(StandardCharsets.UTF_8)) b.append(String.format("%02X", x));
        return b.toString();
    }
}
