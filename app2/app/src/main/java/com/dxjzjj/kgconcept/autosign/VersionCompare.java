package com.dxjzjj.kgconcept.autosign;

/**
 * Version comparison for the update check, kept free of Android types so it can
 * be unit-tested on a plain JVM.
 *
 * Rules, chosen to match what "is there a newer release" means for this module:
 *   - only the dotted numeric part counts; "-beta2", "+build" and the leading
 *     "v" are ignored, so 3.1.0-beta2 and 3.1.0 compare equal;
 *   - missing components count as 0, so 3.1 == 3.1.0;
 *   - anything unparsable degrades to 0 rather than throwing.
 */
public final class VersionCompare {

    private VersionCompare() {}

    /** Negative when [a] is older, 0 when equal, positive when [a] is newer. */
    public static int compare(String a, String b) {
        int[] left = numbers(a);
        int[] right = numbers(b);
        int length = Math.max(left.length, right.length);
        for (int i = 0; i < length; i++) {
            int l = i < left.length ? left[i] : 0;
            int r = i < right.length ? right[i] : 0;
            if (l != r) return l > r ? 1 : -1;
        }
        return 0;
    }

    /** True when [candidate] is strictly newer than [installed]. */
    public static boolean isNewer(String candidate, String installed) {
        return compare(candidate, installed) > 0;
    }

    private static int[] numbers(String version) {
        if (version == null) return new int[0];
        String head = version.trim();
        if (head.startsWith("v") || head.startsWith("V")) head = head.substring(1);
        int cut = head.length();
        int dash = head.indexOf('-');
        int plus = head.indexOf('+');
        if (dash >= 0) cut = Math.min(cut, dash);
        if (plus >= 0) cut = Math.min(cut, plus);
        head = head.substring(0, cut);
        if (head.isEmpty()) return new int[0];
        String[] parts = head.split("\\.");
        int[] values = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = leadingInt(parts[i]);
        }
        return values;
    }

    private static int leadingInt(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) end++;
        if (end == 0) return 0;
        try {
            return Integer.parseInt(part.substring(0, end));
        } catch (NumberFormatException overflow) {
            return Integer.MAX_VALUE;
        }
    }
}
