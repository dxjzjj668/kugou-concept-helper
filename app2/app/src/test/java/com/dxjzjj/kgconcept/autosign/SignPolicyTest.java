package com.dxjzjj.kgconcept.autosign;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class SignPolicyTest {
    @Test
    public void successAndAlreadyAreDone() {
        assertTrue(SignPolicy.evaluate(true, 0, "").isDone());
        assertTrue(SignPolicy.evaluate(false, 131001, "").isDone());
        assertTrue(SignPolicy.evaluate(false, 130012, "").isDone());
        assertFalse(SignPolicy.evaluate(false, 0, "").isDone());
    }

    @Test
    public void serverErrorsAreNotDone() {
        assertEquals(SignPolicy.ERROR, SignPolicy.evaluate(true, 20028, "").kind);
        assertTrue(SignPolicy.evaluate(false, 20018, "").message.contains("重新登录"));
        assertTrue(SignPolicy.evaluate(false, 12345, "失败").message.contains("12345"));
    }

    @Test
    public void dateUsesBeijingCalendar() {
        assertEquals("1970-01-01", SignPolicy.day(0));
        assertEquals("2026-12-21", SignPolicy.day(1797782400000L));
    }

    @Test
    public void serverMessageIsSingleLine() {
        assertTrue(SignPolicy.evaluate(false, 1, "a\nb\tc").message.contains("a b c"));
    }
}
