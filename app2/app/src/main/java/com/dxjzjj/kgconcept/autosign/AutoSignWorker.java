package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Triggers the host's own 3.4.4 daily-reward protocol and parses its native result. */
final class AutoSignWorker {
    private static final int HOST_VERSION = 10860;
    private static final String PREFS = "kg_concept_auto_sign";
    private static final long RETRY_INTERVAL_MS = 60_000;
    private static final AtomicBoolean SCHEDULED = new AtomicBoolean();
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static Context context;
    private static ClassLoader loader;
    private static Handler mainHandler;
    private static long lastAttemptAt;
    private static long lastAttemptUser = -1;
    private static boolean versionWarningShown;

    private AutoSignWorker() {}

    static void onActivityResume(Activity activity) {
        if (context == null) {
            context = activity.getApplicationContext();
            loader = activity.getClassLoader();
            mainHandler = new Handler(Looper.getMainLooper());
        }
        if (!SCHEDULED.compareAndSet(false, true)) return;
        mainHandler.postDelayed(() -> {
            SCHEDULED.set(false);
            try {
                checkAndStart();
            } catch (Throwable error) {
                logError("启动检查", error);
            }
        }, 1200);
    }

    private static void checkAndStart() {
        if (!isSupportedHost()) return;
        long user = currentUser();
        if (user <= 0) {
            XposedBridge.log("KGConceptAutoSign: 当前未登录，等待下次打开");
            return;
        }
        SettingsStore.Values settings = SettingsStore.read(context);
        boolean disabled = settings.signDisabled;
        boolean manual = settings.manualRequested;
        if (disabled && !manual) return;
        if (manual) SettingsStore.clearManual(context);

        String day = SignPolicy.day(System.currentTimeMillis());
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!manual && day.equals(prefs.getString("done." + user, ""))) return;
        long now = SystemClock.elapsedRealtime();
        if (!manual && user == lastAttemptUser && now - lastAttemptAt < RETRY_INTERVAL_MS) return;
        if (!RUNNING.compareAndSet(false, true)) return;
        lastAttemptUser = user;
        lastAttemptAt = now;
        EXECUTOR.execute(() -> {
            SignPolicy.Result result;
            try {
                result = requestNativeReward();
            } catch (Throwable error) {
                logError("领取请求", error);
                result = SignPolicy.error("调用失败，请查看 LSPosed 日志");
            }
            finish(user, day, result);
        });
    }

    private static boolean isSupportedHost() {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(MainHook.TARGET, 0);
            if (info.versionCode == HOST_VERSION) return true;
            if (!versionWarningShown) {
                versionWarningShown = true;
                toast("自动签到模块仅支持酷狗概念版 3.4.4（10860）");
                XposedBridge.log("KGConceptAutoSign: 已阻止在不兼容版本上执行");
            }
        } catch (Throwable error) {
            logError("版本检查", error);
        }
        return false;
    }

    private static long currentUser() {
        Object value = XposedHelpers.callStaticMethod(
                XposedHelpers.findClass("com.kugou.common.environment.a", loader), "bz");
        return ((Number) value).longValue();
    }

    private static SignPolicy.Result requestNativeReward() throws Throwable {
        // This is the host's own no-argument daily-listening reward protocol.
        Object protocol = XposedHelpers.newInstance(XposedHelpers.findClass(
                "com.kugou.android.app.businessactivity.a.b", loader));
        Object observable = XposedHelpers.callMethod(protocol, "a");
        return awaitResult(observable);
    }

    private static SignPolicy.Result awaitResult(Object observable) throws Throwable {
        Class<?> action1 = XposedHelpers.findClass("rx.b.b", loader);
        Class<?> action0 = XposedHelpers.findClass("rx.b.a", loader);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<SignPolicy.Result> result = new AtomicReference<>();

        Object onNext = Proxy.newProxyInstance(loader, new Class<?>[]{action1}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            try {
                Object entity = args[0];
                boolean statusOk = (Boolean) XposedHelpers.callMethod(entity, "a");
                int errorCode = (Integer) XposedHelpers.callMethod(entity, "c");
                String message = (String) XposedHelpers.callMethod(entity, "d");
                result.compareAndSet(null, SignPolicy.evaluate(statusOk, errorCode, message));
            } catch (Throwable error) {
                logError("解析响应", error);
                result.compareAndSet(null, SignPolicy.error("无法识别服务端响应"));
            }
            latch.countDown();
            return null;
        });
        Object onError = Proxy.newProxyInstance(loader, new Class<?>[]{action1}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            if (args != null && args.length > 0 && args[0] instanceof Throwable) {
                logError("网络响应", (Throwable) args[0]);
            }
            result.compareAndSet(null, SignPolicy.error("网络请求失败，请稍后重试"));
            latch.countDown();
            return null;
        });
        Object onComplete = Proxy.newProxyInstance(loader, new Class<?>[]{action0}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            result.compareAndSet(null, SignPolicy.error("服务端未返回结果"));
            latch.countDown();
            return null;
        });

        Object subscription = XposedHelpers.callMethod(observable, "a",
                new Class<?>[]{action1, action1, action0}, onNext, onError, onComplete);
        boolean completed;
        try {
            completed = latch.await(25, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            completed = false;
        }
        if (!completed) {
            result.compareAndSet(null, SignPolicy.error("请求超时，请稍后重试"));
            try {
                XposedHelpers.callMethod(subscription, "unsubscribe");
            } catch (Throwable error) {
                logError("取消超时请求", error);
            }
        }
        SignPolicy.Result value = result.get();
        return value != null ? value : SignPolicy.error("网络请求失败，请稍后重试");
    }

    private static Object objectMethod(Object proxy, String name, Object[] args) {
        if ("hashCode".equals(name)) return System.identityHashCode(proxy);
        if ("equals".equals(name)) return proxy == args[0];
        if ("toString".equals(name)) return "KGConceptAutoSignCallback";
        return null;
    }

    private static void finish(long user, String day, SignPolicy.Result result) {
        try {
            if (result.isDone()) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString("done." + user, day).apply();
            }
            String report = day + "  " + result.message;
            SettingsClient.report(context, report);
            if (result.kind == SignPolicy.SUCCESS) {
                XposedBridge.log("KGConceptAutoSign: 概念 VIP 领取成功");
                toast("自动签到：概念 VIP 领取成功");
            } else if (result.kind == SignPolicy.ALREADY) {
                XposedBridge.log("KGConceptAutoSign: 今日已领取");
            } else {
                XposedBridge.log("KGConceptAutoSign: 领取失败，错误码 " + result.errorCode);
                toast("自动签到失败：" + result.message);
            }
        } catch (Throwable error) {
            logError("保存结果", error);
        } finally {
            RUNNING.set(false);
        }
    }

    private static void toast(String text) {
        mainHandler.post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }

    static void logError(String step, Throwable error) {
        // Never log exception messages: reflected network errors can contain account tokens.
        String type = error == null ? "UnknownError" : error.getClass().getSimpleName();
        XposedBridge.log("KGConceptAutoSign: " + step + "异常（" + type + "）");
    }
}
