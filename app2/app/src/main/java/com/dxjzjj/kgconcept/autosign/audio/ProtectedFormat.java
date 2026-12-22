package com.dxjzjj.kgconcept.autosign.audio;

/**
 * The exact flavour of an encrypted music container, decided by extension for
 * QMC/QMC-OGG (which carry no header) and by magic bytes for KGM/VPR (where the
 * extension lies often enough that it cannot be trusted).
 */
public enum ProtectedFormat {

    NCM("NCM 网易云", "ncm"),
    QMC_MP3("QMC / QQ 音乐", "qmc3"),
    QMC_FLAC("QMC FLAC / QQ 音乐", "qmcflac"),
    QMC_OGG("QMC OGG / QQ 音乐", "qmcogg"),
    KGM("KGM 酷狗", "kgm"),
    VPR("VPR 酷狗", "vpr"),
    UNSUPPORTED("未知加密容器", "");

    private final String label;
    private final String extension;

    ProtectedFormat(String label, String extension) {
        this.label = label;
        this.extension = extension;
    }

    public String getLabel() {
        return label;
    }

    public String getExtension() {
        return extension;
    }

    /** True when this build actually has a decoder for the container. */
    public boolean isSupported() {
        return this != UNSUPPORTED;
    }

    /**
     * Only the first 13 bytes are stable across Kugou builds. A 3.4.x download
     * was observed with "7c d5 32 eb 86 02 7f 4b a8 af a6 8e 0f" followed by
     * "ff 99 14" instead of the classic "f9 91 e4", so comparing all 16 bytes
     * rejects real files.
     */
    private static final int KGM_MAGIC_LEN = 13;
    private static final byte[] KGM_HEADER = {
            0x7c, (byte) 0xd5, 0x32, (byte) 0xeb, (byte) 0x86, 0x02, 0x7f, 0x4b,
            (byte) 0xa8, (byte) 0xaf, (byte) 0xa6, (byte) 0x8e, 0x0f
    };

    private static final byte[] VPR_HEADER = {
            0x05, 0x28, (byte) 0xbc, (byte) 0x96, (byte) 0xe9, (byte) 0xe4, 0x5a, 0x43,
            (byte) 0x91, (byte) 0xaa, (byte) 0xbd, (byte) 0xd0, 0x7a, (byte) 0xf5, 0x36, 0x31
    };

    /** Extensions that only ever appear on encrypted files. */
    public static java.util.Set<String> encryptedExtensions() {
        return new java.util.HashSet<>(java.util.Arrays.asList(
                "ncm", "kgm", "kgma", "mgk", "kgg", "vpr", "tkm",
                "qmc0", "qmc2", "qmc3", "qmcflac", "qmcogg"));
    }

    /**
     * @param header first bytes of the file (may be shorter than 16)
     */
    public static ProtectedFormat detect(String name, byte[] header) {
        // 1. Magic bytes are authoritative: they also catch KGM/VPR files that
        //    were renamed to .flac, and tell VPR apart from KGM.
        if (startsWith(header, VPR_HEADER)) {
            return VPR;
        }
        if (startsWith(header, KGM_HEADER, KGM_MAGIC_LEN)) {
            return KGM;
        }

        // 2. Extensions that belong exclusively to one store's format.
        String lower = name == null ? "" : name.toLowerCase();
        int dot = lower.lastIndexOf('.');
        String extension = dot < 0 ? "" : lower.substring(dot + 1);
        switch (extension) {
            case "ncm":
                return NCM;
            case "qmc3":
            case "qmc0":
            case "qmc2":
                return QMC_MP3;
            case "qmcflac":
                return QMC_FLAC;
            case "qmcogg":
                return QMC_OGG;
            case "kgm":
            case "kgma":
            case "mgk":
                return KGM;
            case "vpr":
                return VPR;
            default:
                return UNSUPPORTED;
        }
    }

    private static boolean startsWith(byte[] actual, byte[] expected) {
        return startsWith(actual, expected, expected.length);
    }

    private static boolean startsWith(byte[] actual, byte[] expected, int length) {
        if (actual.length < length || expected.length < length) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            if (actual[i] != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
