package com.dxjzjj.kgconcept.autosign;

public final class SignPolicyTest {
    public static void main(String[] args) {
        check(SignPolicy.evaluate(true, 0, "").kind == SignPolicy.SUCCESS, "success");
        check(SignPolicy.evaluate(false, 131001, "").kind == SignPolicy.ALREADY, "already");
        check(SignPolicy.evaluate(false, 130012, "").kind == SignPolicy.ALREADY, "already alternate");
        check(SignPolicy.evaluate(false, 20028, "").message.contains("风控"), "risk");
        check(SignPolicy.evaluate(false, 20018, "").message.contains("重新登录"), "login");
        check(SignPolicy.evaluate(false, 12345, "失败").message.contains("12345"), "server code");
        check(SignPolicy.evaluate(false, 0, "").kind == SignPolicy.ERROR, "status required");
        check("1970-01-01".equals(SignPolicy.day(0)), "epoch in Beijing");
        check("2026-12-21".equals(SignPolicy.day(1797782400000L)), "Beijing next day");
        check(SignPolicy.evaluate(false, 1, "a\nb\tc").message.contains("a b c"), "message cleanup");
        System.out.println("SignPolicyTest: 10 checks passed");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }
}
