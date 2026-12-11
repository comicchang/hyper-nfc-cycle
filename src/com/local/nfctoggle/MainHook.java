package com.local.nfctoggle;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * NFC 门禁多卡自动循环轮询模块（v4）：
 * 1. 严格仅限门禁卡（MIFARE / 门禁 IC 卡），自动过滤并拒绝切换公交卡、银行卡、车钥匙等非门禁卡。
 * 2. 支持 2 张及以上任意数量门禁卡按用户自定义顺序循环轮询（C1 → C2 → ... → Cn → C1）。
 * 3. com.android.nfc 侧持有短 PARTIAL_WAKE_LOCK 并唤醒解冻 com.miui.tsmclient，保障息屏刷卡同样稳定切换。
 */
public class MainHook implements IXposedHookLoadPackage {

    public static final String TAG = "HyperNfcCycle";
    public static final String PKG_SELF = "com.local.nfctoggle";
    public static final String PKG_NFC = "com.android.nfc";
    public static final String PKG_TSM = "com.miui.tsmclient";

    public static final String ACTION_RF_ON = "com.local.nfctoggle.ACTION_RF_ON";
    public static final String ACTION_RF_OFF = "com.local.nfctoggle.ACTION_RF_OFF";
    public static final String ACTION_QUERY_CARDS = "com.local.nfctoggle.ACTION_QUERY_CARDS";
    public static final String ACTION_CARDS_RESULT = "com.local.nfctoggle.ACTION_CARDS_RESULT";
    public static final String ACTION_UPDATE_CONFIG = "com.local.nfctoggle.ACTION_UPDATE_CONFIG";
    public static final String ACTION_MANUAL_TOGGLE = "com.local.nfctoggle.ACTION_MANUAL_TOGGLE";
    public static final String ACTION_TOGGLE_RESULT = "com.local.nfctoggle.ACTION_TOGGLE_RESULT";
    public static final String ACTION_CLEAR_LOGS = "com.local.nfctoggle.ACTION_CLEAR_LOGS";

    private static final String ACTION_TSM_WAKE_UP = "com.miui.tsmclient.action.WAKE_UP_DAEMON";
    private static final String CLS_TSM_MONITOR = "com.miui.tsmclient.service.NfcEventMonitorService";

    private static final String PREF_NAME = "nfc_card_toggle_cfg";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_RING_AIDS = "ring_aids";
    private static final String KEY_AID_A = "aid_a";
    private static final String KEY_AID_B = "aid_b";
    public static final String KEY_SETTLE_MS = "settle_ms";
    public static final String KEY_COOLDOWN_MS = "cooldown_ms";
    public static final String KEY_VIBRATE = "vibrate";

    public static final int DEFAULT_SETTLE_MS = 80;
    public static final int DEFAULT_COOLDOWN_MS = 900;
    private static final String LOG_FILE_NAME = "nfctoggle_events.log";
    private static final int MAX_LOG_LINES = 120;

    // com.android.nfc 侧状态
    private static volatile long sLastFieldOnMs = 0L;
    private static PowerManager.WakeLock sNfcWakeLock;

    // com.miui.tsmclient 侧状态
    private static volatile boolean sTsmInitialized = false;
    private static volatile long sLastSwitchElapsedMs = 0L;
    private static volatile String sLastSourceAid = "";
    private static volatile String sLastTargetAid = "";
    private static volatile boolean sInRfField = false;
    private static Handler sWorkerHandler;
    private static Runnable sPendingToggle;
    private static PowerManager.WakeLock sTsmWakeLock;
    private static final Object sLogLock = new Object();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (PKG_NFC.equals(lpparam.packageName)) {
            hookNfcService(lpparam);
        } else if (PKG_TSM.equals(lpparam.packageName) && PKG_TSM.equals(lpparam.processName)) {
            hookTsmClient(lpparam);
        }
    }

    private static void acquireNfcWakeLock(Context ctx, long timeoutMs) {
        try {
            if (ctx == null) return;
            synchronized (MainHook.class) {
                if (sNfcWakeLock == null) {
                    PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        sNfcWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HyperNfcCycle:NfcSide");
                        sNfcWakeLock.setReferenceCounted(false);
                    }
                }
                if (sNfcWakeLock != null) {
                    sNfcWakeLock.acquire(timeoutMs);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void acquireTsmWakeLock(Context ctx, long timeoutMs) {
        try {
            if (ctx == null) return;
            synchronized (MainHook.class) {
                if (sTsmWakeLock == null) {
                    PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        sTsmWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HyperNfcCycle:TsmSide");
                        sTsmWakeLock.setReferenceCounted(false);
                    }
                }
                if (sTsmWakeLock != null) {
                    sTsmWakeLock.acquire(timeoutMs);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void wakeTsmProcess(Context ctx) {
        try {
            Intent wake = new Intent(ACTION_TSM_WAKE_UP);
            wake.setComponent(new ComponentName(PKG_TSM, CLS_TSM_MONITOR));
            ctx.startService(wake);
        } catch (Throwable t) {
            Log.w(TAG, "[NFC] wakeTsmProcess failed: " + t.getMessage());
        }
    }

    private void hookNfcService(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.nfc.NfcService",
                    lpparam.classLoader,
                    "onRemoteFieldDeactivated",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Context ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                                acquireNfcWakeLock(ctx, 2500L);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            Log.i(TAG, "[NFC] hook installed: NfcService.onRemoteFieldDeactivated");
        } catch (Throwable t) {
            Log.w(TAG, "[NFC] hook onRemoteFieldDeactivated failed", t);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.nfc.cardemulation.CardEmulationManager",
                    lpparam.classLoader,
                    "onFieldChangeDetected",
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            boolean fieldOn = (Boolean) param.args[0];
                            long now = SystemClock.elapsedRealtime();
                            Context ctx = null;
                            try {
                                ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                            } catch (Throwable ignored) {
                            }
                            if (fieldOn) {
                                sLastFieldOnMs = now;
                                if (ctx != null) {
                                    acquireNfcWakeLock(ctx, 2000L);
                                    try {
                                        Intent intent = new Intent(ACTION_RF_ON);
                                        intent.setPackage(PKG_TSM);
                                        intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                                        ctx.sendBroadcast(intent);
                                    } catch (Throwable ignored) {
                                    }
                                }
                                return;
                            }
                            long duration = (sLastFieldOnMs > 0) ? (now - sLastFieldOnMs) : -1L;
                            sLastFieldOnMs = 0L;
                            if (ctx != null) {
                                acquireNfcWakeLock(ctx, 2500L);
                                wakeTsmProcess(ctx);
                                try {
                                    Intent intent = new Intent(ACTION_RF_OFF);
                                    intent.setPackage(PKG_TSM);
                                    intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                                    intent.putExtra("duration_ms", duration);
                                    intent.putExtra("nfc_sent_ms", now);
                                    ctx.sendBroadcast(intent);
                                    Log.i(TAG, "[NFC] sent ACTION_RF_OFF duration=" + duration + "ms");
                                } catch (Throwable t) {
                                    Log.e(TAG, "[NFC] send ACTION_RF_OFF failed", t);
                                }
                            }
                        }
                    });
            Log.i(TAG, "[NFC] hook installed: CardEmulationManager.onFieldChangeDetected");
            XposedBridge.log(TAG + ": [NFC] hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "[NFC] hook failed", t);
            XposedBridge.log(t);
        }
    }

    private void hookTsmClient(final XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.miui.tsmclient.App",
                    lpparam.classLoader,
                    "onCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Context app = (Context) param.thisObject;
                            initTsmSide(app, lpparam.classLoader);
                        }
                    });
            Log.i(TAG, "[TSM] hook installed: com.miui.tsmclient.App.onCreate");
            XposedBridge.log(TAG + ": [TSM] hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] hook failed", t);
            XposedBridge.log(t);
        }
    }

    private static synchronized void initTsmSide(final Context appCtx, final ClassLoader cl) {
        if (sTsmInitialized) {
            return;
        }
        sTsmInitialized = true;

        HandlerThread ht = new HandlerThread("HyperNfcCycleWorker");
        ht.start();
        sWorkerHandler = new Handler(ht.getLooper());

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_RF_ON);
        filter.addAction(ACTION_RF_OFF);
        filter.addAction(ACTION_QUERY_CARDS);
        filter.addAction(ACTION_UPDATE_CONFIG);
        filter.addAction(ACTION_MANUAL_TOGGLE);
        filter.addAction(ACTION_CLEAR_LOGS);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) {
                    return;
                }
                final String action = intent.getAction();
                if (ACTION_RF_ON.equals(action)) {
                    sInRfField = true;
                    boolean cancelled = false;
                    if (sPendingToggle != null && sWorkerHandler != null) {
                        sWorkerHandler.removeCallbacks(sPendingToggle);
                        sPendingToggle = null;
                        cancelled = true;
                    }
                    final boolean wasCancelled = cancelled;
                    sWorkerHandler.post(() -> appendEventLog(appCtx, "RF_ON",
                            "screen=" + isInteractive(appCtx) + (wasCancelled ? " cancelled_pending=true" : "")));
                } else if (ACTION_RF_OFF.equals(action)) {
                    acquireTsmWakeLock(appCtx, 3500L);
                    sInRfField = false;
                    final long durationMs = intent.getLongExtra("duration_ms", -1L);
                    final long nfcSentMs = intent.getLongExtra("nfc_sent_ms", 0L);
                    final long ipcDelayMs = nfcSentMs > 0 ? Math.max(0L, SystemClock.elapsedRealtime() - nfcSentMs) : -1L;
                    scheduleAutoToggle(appCtx, cl, durationMs, ipcDelayMs);
                } else if (ACTION_QUERY_CARDS.equals(action)) {
                    sWorkerHandler.post(() -> handleQueryCards(appCtx, cl));
                } else if (ACTION_UPDATE_CONFIG.equals(action)) {
                    final Bundle extras = intent.getExtras();
                    sWorkerHandler.post(() -> {
                        handleUpdateConfig(appCtx, extras);
                        handleQueryCards(appCtx, cl);
                    });
                } else if (ACTION_CLEAR_LOGS.equals(action)) {
                    sWorkerHandler.post(() -> {
                        clearEventLogs(appCtx);
                        handleQueryCards(appCtx, cl);
                    });
                } else if (ACTION_MANUAL_TOGGLE.equals(action)) {
                    acquireTsmWakeLock(appCtx, 3000L);
                    sWorkerHandler.post(() -> {
                        String msg = performToggle(appCtx, cl, true, "manual");
                        Intent resp = new Intent(ACTION_TOGGLE_RESULT);
                        resp.setPackage(PKG_SELF);
                        resp.putExtra("message", msg);
                        appCtx.sendBroadcast(resp);
                        sWorkerHandler.postDelayed(() -> handleQueryCards(appCtx, cl), 800);
                    });
                }
            }
        };

        if (Build.VERSION.SDK_INT >= 33) {
            appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            appCtx.registerReceiver(receiver, filter);
        }
        appendEventLog(appCtx, "INIT", "receiver_registered v4 (multi-door-ring)");
        Log.i(TAG, "[TSM] BroadcastReceiver registered in main process (v4)");
    }

    private static SharedPreferences getPrefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    private static List<String> loadConfiguredRing(SharedPreferences prefs) {
        return CardRingRouter.parseRing(
                prefs.getString(KEY_RING_AIDS, ""),
                prefs.getString(KEY_AID_A, ""),
                prefs.getString(KEY_AID_B, ""));
    }

    private static void handleUpdateConfig(Context ctx, Bundle extras) {
        if (extras == null) {
            return;
        }
        SharedPreferences.Editor ed = getPrefs(ctx).edit();
        if (extras.containsKey(KEY_ENABLED)) ed.putBoolean(KEY_ENABLED, extras.getBoolean(KEY_ENABLED, true));
        if (extras.containsKey(KEY_RING_AIDS)) {
            ArrayList<String> list = extras.getStringArrayList(KEY_RING_AIDS);
            String csv = list != null
                    ? CardRingRouter.serializeRing(list)
                    : CardRingRouter.serializeRing(CardRingRouter.parseRing(extras.getString(KEY_RING_AIDS, ""), "", ""));
            ed.putString(KEY_RING_AIDS, csv);
        } else if (extras.containsKey(KEY_AID_A) || extras.containsKey(KEY_AID_B)) {
            List<String> legacy = CardRingRouter.parseRing("", extras.getString(KEY_AID_A, ""), extras.getString(KEY_AID_B, ""));
            ed.putString(KEY_RING_AIDS, CardRingRouter.serializeRing(legacy));
        }
        if (extras.containsKey(KEY_SETTLE_MS)) ed.putInt(KEY_SETTLE_MS, extras.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS));
        if (extras.containsKey(KEY_COOLDOWN_MS)) ed.putInt(KEY_COOLDOWN_MS, extras.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS));
        if (extras.containsKey(KEY_VIBRATE)) ed.putBoolean(KEY_VIBRATE, extras.getBoolean(KEY_VIBRATE, true));
        ed.commit();

        SharedPreferences p = getPrefs(ctx);
        List<String> ring = loadConfiguredRing(p);
        String detail = "enabled=" + p.getBoolean(KEY_ENABLED, true)
                + " ring=" + ring.size()
                + " settle=" + p.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS)
                + " cooldown=" + p.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS);
        appendEventLog(ctx, "CFG", detail);
        Log.i(TAG, "[TSM] config updated: " + detail);
    }

    private static void scheduleAutoToggle(final Context ctx, final ClassLoader cl, final long durationMs, final long ipcDelayMs) {
        SharedPreferences prefs = getPrefs(ctx);
        if (!prefs.getBoolean(KEY_ENABLED, true)) {
            appendEventLog(ctx, "SKIP", "disabled");
            return;
        }
        List<String> ring = loadConfiguredRing(prefs);
        if (ring.size() < 2) {
            appendEventLog(ctx, "SKIP", "ring_lt_2");
            return;
        }
        final int settleMs = Math.max(0, Math.min(3000, prefs.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS)));
        final int cooldownMs = Math.max(300, Math.min(15000, prefs.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS)));
        long now = SystemClock.elapsedRealtime();
        long sinceLast = sLastSwitchElapsedMs > 0 ? (now - sLastSwitchElapsedMs) : -1L;
        if (sinceLast >= 0 && sinceLast < cooldownMs) {
            String msg = "cooldown " + sinceLast + "ms<" + cooldownMs + "ms dur=" + durationMs + "ms ipc=" + ipcDelayMs + "ms";
            appendEventLog(ctx, "SKIP", msg);
            return;
        }

        if (sPendingToggle != null) {
            sWorkerHandler.removeCallbacks(sPendingToggle);
        }
        final String rfMeta = "dur=" + durationMs + "ms ipc=" + ipcDelayMs + "ms screen=" + isInteractive(ctx) + " settle=" + settleMs + "ms";
        sPendingToggle = () -> {
            sPendingToggle = null;
            if (sInRfField) {
                appendEventLog(ctx, "SKIP", "rf_active_again " + rfMeta);
                return;
            }
            performToggle(ctx, cl, false, rfMeta);
        };
        if (settleMs == 0) {
            sWorkerHandler.post(sPendingToggle);
        } else {
            sWorkerHandler.postDelayed(sPendingToggle, settleMs);
        }
    }

    private static String performToggle(Context ctx, ClassLoader cl, boolean forceManual, String reason) {
        try {
            acquireTsmWakeLock(ctx, 2500L);
            SharedPreferences prefs = getPrefs(ctx);
            List<String> configuredRing = loadConfiguredRing(prefs);
            Map<String, Object> doorCards = getDoorAccessCardMap(ctx, cl);
            List<String> validRing = CardRingRouter.retainValidDoorCards(configuredRing, doorCards.keySet());
            if (validRing.size() < 2) {
                return "请至少选择 2 张有效门禁卡加入轮询队列";
            }

            int cooldownMs = Math.max(300, Math.min(15000, prefs.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS)));
            long now = SystemClock.elapsedRealtime();
            long sinceLast = sLastSwitchElapsedMs > 0 ? (now - sLastSwitchElapsedMs) : -1L;
            if (!forceManual && sinceLast >= 0 && sinceLast < cooldownMs) {
                appendEventLog(ctx, "SKIP", "cooldown_run " + sinceLast + "ms<" + cooldownMs + "ms");
                return "冷却中，跳过";
            }

            String activeAid = getCurrentActiveAid(ctx, cl);
            String defaultAid = getCurrentDefaultAid(ctx, cl);
            String curAid = !TextUtils.isEmpty(activeAid) ? activeAid : defaultAid;
            boolean usedPendingFallback = false;
            if (!forceManual && sinceLast >= 0 && sinceLast < 1500L
                    && !TextUtils.isEmpty(sLastTargetAid)
                    && TextUtils.equals(curAid, sLastSourceAid)) {
                curAid = sLastTargetAid;
                usedPendingFallback = true;
            }

            String targetAid = CardRingRouter.resolveNext(validRing, curAid, forceManual);
            if (targetAid == null) {
                appendEventLog(ctx, "SKIP", "not_in_door_ring cur=" + shortAid(curAid) + " " + reason);
                return "当前非已选门禁卡，不切换";
            }

            Object targetCard = doorCards.get(targetAid);
            if (targetCard == null) {
                appendEventLog(ctx, "ERR", "door_card_missing target=" + shortAid(targetAid));
                return "目标门禁卡不可用: " + shortAid(targetAid);
            }

            String targetName = safeCardName(targetCard, targetAid);
            if (!TextUtils.isEmpty(defaultAid) && !defaultAid.contains("none")) {
                saveDefaultRfCard(ctx, cl, targetCard);
            }
            activateCardViaDaemon(ctx, cl, targetCard);

            sLastSourceAid = curAid;
            sLastTargetAid = targetAid;
            sLastSwitchElapsedMs = SystemClock.elapsedRealtime();
            if (prefs.getBoolean(KEY_VIBRATE, true)) {
                vibrateTick(ctx);
            }
            int nextPos = validRing.indexOf(targetAid) + 1;
            String msg = "已切换至 #" + nextPos + "/" + validRing.size() + " " + targetName;
            appendEventLog(ctx, "CYCLE", shortAid(curAid) + "->" + shortAid(targetAid) + "(" + targetName + " #"
                    + nextPos + "/" + validRing.size() + ")" + (usedPendingFallback ? " [pending]" : "") + " " + reason);
            Log.i(TAG, "[TSM] " + msg);
            return msg;
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] performToggle error", t);
            appendEventLog(ctx, "ERR", String.valueOf(t.getMessage()));
            return "切换异常: " + t.getMessage();
        }
    }

    private static void handleQueryCards(Context ctx, ClassLoader cl) {
        try {
            Map<String, Object> doorCards = getDoorAccessCardMap(ctx, cl);
            ArrayList<String> aids = new ArrayList<>();
            ArrayList<String> names = new ArrayList<>();
            for (Map.Entry<String, Object> entry : doorCards.entrySet()) {
                aids.add(entry.getKey());
                names.add(safeCardName(entry.getValue(), entry.getKey()));
            }
            SharedPreferences prefs = getPrefs(ctx);
            ArrayList<String> ring = new ArrayList<>(CardRingRouter.retainValidDoorCards(
                    loadConfiguredRing(prefs), doorCards.keySet()));
            Intent resp = new Intent(ACTION_CARDS_RESULT);
            resp.setPackage(PKG_SELF);
            resp.putStringArrayListExtra("aids", aids);
            resp.putStringArrayListExtra("names", names);
            resp.putStringArrayListExtra(KEY_RING_AIDS, ring);
            resp.putExtra("active_aid", getCurrentActiveAid(ctx, cl));
            resp.putExtra("default_aid", getCurrentDefaultAid(ctx, cl));
            resp.putExtra(KEY_ENABLED, prefs.getBoolean(KEY_ENABLED, true));
            resp.putExtra(KEY_SETTLE_MS, prefs.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS));
            resp.putExtra(KEY_COOLDOWN_MS, prefs.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS));
            resp.putExtra(KEY_VIBRATE, prefs.getBoolean(KEY_VIBRATE, true));
            resp.putExtra("recent_logs", readRecentEventLogs(ctx, 18));
            ctx.sendBroadcast(resp);
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] handleQueryCards error", t);
        }
    }

    /** 严格仅读取门禁卡（MIFARE），并在字段级别再次排除任何非门禁卡类型。 */
    private static Map<String, Object> getDoorAccessCardMap(Context ctx, ClassLoader cl) throws Exception {
        Map<String, Object> map = new HashMap<>();
        List<?> cards = getMifareCards(ctx, cl);
        if (cards == null) return map;
        for (Object c : cards) {
            if (c == null) continue;
            String aid = safeStringField(c, "mAid");
            String cardType = safeStringField(c, "mCardType");
            if (CardRingRouter.isDoorAccessCard(cardType, aid)) {
                map.put(aid, c);
            }
        }
        return map;
    }

    private static String safeStringField(Object obj, String field) {
        try {
            Object v = XposedHelpers.getObjectField(obj, field);
            return v == null ? "" : String.valueOf(v).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String safeCardName(Object card, String aid) {
        String name = safeStringField(card, "mCardName");
        return TextUtils.isEmpty(name) ? ("未命名门禁卡 " + shortAid(aid)) : name;
    }

    private static boolean isInteractive(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void appendEventLog(Context ctx, String event, String detail) {
        synchronized (sLogLock) {
            try {
                File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
                ArrayDeque<String> lines = new ArrayDeque<>();
                if (f.exists()) {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                        String l;
                        while ((l = br.readLine()) != null) {
                            lines.addLast(l);
                            if (lines.size() >= MAX_LOG_LINES) lines.removeFirst();
                        }
                    }
                }
                String ts = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
                lines.addLast(ts + " [" + event + "] " + detail);
                StringBuilder sb = new StringBuilder();
                for (String l : lines) sb.append(l).append('\n');
                try (FileOutputStream fos = new FileOutputStream(f, false)) {
                    fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static String readRecentEventLogs(Context ctx, int limit) {
        synchronized (sLogLock) {
            try {
                File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
                if (!f.exists()) return "(暂无刷卡事件日志)";
                ArrayDeque<String> lines = new ArrayDeque<>();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                    String l;
                    while ((l = br.readLine()) != null) {
                        lines.addLast(l);
                        if (lines.size() > limit) lines.removeFirst();
                    }
                }
                if (lines.isEmpty()) return "(暂无刷卡事件日志)";
                StringBuilder sb = new StringBuilder();
                for (String l : lines) sb.append(l).append('\n');
                return sb.toString().trim();
            } catch (Throwable t) {
                return "(读取日志失败: " + t.getMessage() + ")";
            }
        }
    }

    private static void clearEventLogs(Context ctx) {
        synchronized (sLogLock) {
            try {
                File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static Object getCardInfoManager(Context ctx, ClassLoader cl) throws Exception {
        Class<?> cimCls = XposedHelpers.findClass("com.miui.tsmclient.entity.CardInfoManager", cl);
        Method getInst = cimCls.getMethod("getInstance", Context.class);
        return getInst.invoke(null, ctx);
    }

    private static List<?> getMifareCards(Context ctx, ClassLoader cl) throws Exception {
        Object cim = getCardInfoManager(ctx, cl);
        Class<?> clCls = XposedHelpers.findClass("com.miui.tsmclient.entity.CardInfoManager$CacheLauncher", cl);
        Method m = cim.getClass().getMethod("getMifareCards", clCls);
        return (List<?>) m.invoke(cim, new Object[]{null});
    }

    private static String getCurrentActiveAid(Context ctx, ClassLoader cl) {
        try {
            Class<?> recCls = XposedHelpers.findClass("com.miui.tsmclient.service.InternalDaemonService$a", cl);
            Method f = recCls.getMethod("f", Context.class);
            Object rec = f.invoke(null, ctx);
            if (rec != null) {
                String aid = (String) recCls.getMethod("d").invoke(rec);
                if (!TextUtils.isEmpty(aid)) return aid;
            }
        } catch (Throwable t) {
            Log.w(TAG, "[TSM] getCurrentActiveAid fallback", t);
        }
        return "";
    }

    private static String getCurrentDefaultAid(Context ctx, ClassLoader cl) {
        try {
            Class<?> w2Cls = XposedHelpers.findClass("com.miui.tsmclient.util.w2", cl);
            Method h = w2Cls.getMethod("h", Context.class, boolean.class);
            Object rfData = h.invoke(null, ctx, Boolean.FALSE);
            if (rfData != null) {
                String aid = (String) rfData.getClass().getMethod("getAid").invoke(rfData);
                if (!TextUtils.isEmpty(aid)) return aid;
            }
        } catch (Throwable t) {
            Log.w(TAG, "[TSM] getCurrentDefaultAid failed", t);
        }
        return "";
    }

    private static void saveDefaultRfCard(Context ctx, ClassLoader cl, Object cardInfo) throws Exception {
        Class<?> w2Cls = XposedHelpers.findClass("com.miui.tsmclient.util.w2", cl);
        Class<?> cardCls = XposedHelpers.findClass("com.miui.tsmclient.entity.CardInfo", cl);
        Method w = w2Cls.getMethod("w", Context.class, cardCls, boolean.class, Bundle.class);
        w.invoke(null, ctx, cardInfo, Boolean.FALSE, new Bundle());
    }

    private static void activateCardViaDaemon(Context ctx, ClassLoader cl, Object cardInfo) throws Exception {
        Class<?> daemonCls = XposedHelpers.findClass("com.miui.tsmclient.service.DaemonService", cl);
        Class<?> cardCls = XposedHelpers.findClass("com.miui.tsmclient.entity.CardInfo", cl);
        Method d = daemonCls.getMethod("d", Context.class, cardCls);
        d.invoke(null, ctx, cardInfo);
    }

    private static void vibrateTick(Context ctx) {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Throwable ignored) {
        }
    }

    private static String shortAid(String aid) {
        if (aid == null) return "";
        return aid.length() > 8 ? (".." + aid.substring(aid.length() - 8)) : aid;
    }
}
