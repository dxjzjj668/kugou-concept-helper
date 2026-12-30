package com.dxjzjj.kgconcept.autosign;

/**
 * The playback-quality ladder, kept free of Android and Xposed types so it can be
 * unit-tested on a plain JVM.
 *
 * Kugou's own tier numbering (com.kugou.common.entity.h &lt;clinit&gt;):
 *
 *   -1 QUALITY_NONE (".a")
 *    0 流畅   (".b")
 *    1 标准   (".c")
 *    2 高品   (".d")
 *    3 无损   (".e")
 *    5 Hi-Res (".h")     ← 4 is skipped; there is no constant for it
 *
 * When a forced tier will not play — the account has no right to it and the
 * server only returns a trial segment — the useful response is to try the next
 * tier down rather than to abandon the feature, because the tier below is
 * usually exactly what the account does have. This class owns that walk so the
 * hook code stays thin and the order is verifiable by test.
 */
public final class QualityLadder {

    public static final int TIER_HIRES = 5;
    public static final int TIER_LOSSLESS = 3;
    public static final int TIER_HIGH = 2;
    public static final int TIER_STANDARD = 1;
    public static final int TIER_LOW = 0;
    /** Nothing left to try; the host decides on its own. */
    public static final int TIER_NONE = -1;

    private QualityLadder() {}

    /**
     * One step down, following the host's numbering (so 5 → 3, never 4).
     * Returns {@link #TIER_NONE} when there is nothing below.
     */
    public static int nextLower(int tier) {
        switch (tier) {
            case TIER_HIRES:
                return TIER_LOSSLESS;
            case TIER_LOSSLESS:
                return TIER_HIGH;
            case TIER_HIGH:
                return TIER_STANDARD;
            case TIER_STANDARD:
                return TIER_LOW;
            default:
                return TIER_NONE;
        }
    }

    /** Human label for a tier, used in logs and the companion UI. */
    public static String label(int tier) {
        switch (tier) {
            case TIER_HIRES:
                return "Hi-Res";
            case TIER_LOSSLESS:
                return "无损";
            case TIER_HIGH:
                return "高品";
            case TIER_STANDARD:
                return "标准";
            case TIER_LOW:
                return "流畅";
            default:
                return "不强制";
        }
    }

    /** True when [tier] is a tier the host's enum can actually produce. */
    public static boolean isRealTier(int tier) {
        return tier == TIER_LOW || tier == TIER_STANDARD || tier == TIER_HIGH
                || tier == TIER_LOSSLESS || tier == TIER_HIRES;
    }
}
