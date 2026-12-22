package com.dxjzjj.kgconcept.autosign;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Pure Java result and date policy, kept separate for local tests. */
public final class SignPolicy {
    public static final int ALREADY = 1;
    public static final int SUCCESS = 0;
    public static final int ERROR = -1;

    private SignPolicy() {}

    public static String day(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return format.format(new Date(millis));
    }

    public static Result evaluate(boolean statusOk, int errorCode, String serverMessage) {
        String message = cleanMessage(serverMessage);
        if (errorCode == 131001 || errorCode == 130012) {
            return new Result(ALREADY, "今日已领取", errorCode);
        }
        if (errorCode == 20028) {
            return new Result(ERROR, "账号风控，请在酷狗概念版中手动领取", errorCode);
        }
        if (errorCode == 51002 || errorCode == 20018 || errorCode == 20010) {
            return new Result(ERROR, "登录已失效，请重新登录", errorCode);
        }
        if (errorCode != 0) {
            return new Result(ERROR, message.isEmpty()
                    ? "领取失败（错误码 " + errorCode + "）"
                    : message + "（错误码 " + errorCode + "）", errorCode);
        }
        if (statusOk) return new Result(SUCCESS, "领取成功", errorCode);
        return new Result(ERROR, message.isEmpty() ? "服务端未确认领取成功" : message, errorCode);
    }

    public static Result error(String message) {
        return new Result(ERROR, message, -1);
    }

    private static String cleanMessage(String value) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        return cleaned.length() > 100 ? cleaned.substring(0, 100) + "…" : cleaned;
    }

    public static final class Result {
        public final int kind;
        public final String message;
        public final int errorCode;

        Result(int kind, String message, int errorCode) {
            this.kind = kind;
            this.message = message;
            this.errorCode = errorCode;
        }

        public boolean isDone() {
            return kind == SUCCESS || kind == ALREADY;
        }
    }
}
