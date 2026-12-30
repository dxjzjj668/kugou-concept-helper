package com.dxjzjj.kgconcept.autosign;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The update check must never offer a "new" version that is equal to or older
 * than the installed one, whatever prefix or pre-release suffix the tag carries.
 */
public final class VersionCompareTest {

    @Test
    public void equalVersionsAreNotNewer() {
        assertFalse(VersionCompare.isNewer("3.1.0", "3.1.0"));
        assertFalse(VersionCompare.isNewer("v3.1.0", "3.1.0"));
        assertFalse(VersionCompare.isNewer("3.1", "3.1.0"));
        assertFalse(VersionCompare.isNewer("V3.1.0", "v3.1.0"));
    }

    @Test
    public void olderVersionsAreNotNewer() {
        assertFalse(VersionCompare.isNewer("3.0.0", "3.1.0"));
        assertFalse(VersionCompare.isNewer("2.9.15", "3.0.0"));
        assertFalse(VersionCompare.isNewer("3.0.9", "3.0.10"));
    }

    @Test
    public void newerVersionsAreDetected() {
        assertTrue(VersionCompare.isNewer("3.1.0", "3.0.0"));
        assertTrue(VersionCompare.isNewer("v3.2.0", "v3.1.0"));
        assertTrue(VersionCompare.isNewer("3.0.10", "3.0.9"));
        assertTrue(VersionCompare.isNewer("4.0", "3.99.99"));
    }

    @Test
    public void preReleaseSuffixIsIgnored() {
        assertFalse(VersionCompare.isNewer("3.1.0-beta2", "3.1.0"));
        assertTrue(VersionCompare.isNewer("3.1.0-beta2", "3.0.0"));
        assertTrue(VersionCompare.isNewer("3.1.0+build7", "3.0.9"));
    }

    @Test
    public void junkDoesNotClaimAnUpgrade() {
        assertFalse(VersionCompare.isNewer("", "3.1.0"));
        assertFalse(VersionCompare.isNewer(null, "3.1.0"));
        assertFalse(VersionCompare.isNewer("abc", "3.1.0"));
        assertTrue(VersionCompare.isNewer("3.1.0", ""));
    }
}
