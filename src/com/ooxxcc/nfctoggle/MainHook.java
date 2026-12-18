package com.ooxxcc.nfctoggle;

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
import android.os.Looper;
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
import java.util.concurrent.atomic.AtomicLong;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * NFC 门禁多卡场内轮刷模块（v5.0）：
 * 1. 严格仅限门禁卡（MIFARE / 门禁 IC 卡），自动过滤并拒绝切换公交卡、银行卡、车钥匙等非门禁卡。
 * 2. 贴靠读卡器（RF_ON）后按固定间隔（默认 700ms）在已选多张门禁卡间持续轮流激活，无需反复抬起再刷。
 * 3. 兼容脉冲型读卡器：RF_OFF 后保留短宽限（默认 700ms），期间若再次 RF_ON 则无缝续刷；真正移开超时后停止并持久化当前命中的卡片。
 * 4. 控制通道受 signature 权限保护，RF 通道带单调 rf_seq 与冷启动幂等补发，所有状态转换均在串行工作线程执行。
 */
public class MainHook implements IXposedHookLoadPackage {

    public static final String TAG = "HyperNfcCycle";
    public static final String PKG_SELF = "com.ooxxcc.nfctoggle";
    public static final String PKG_NFC = "com.android.nfc";
    public static final String PKG_TSM = "com.miui.tsmclient";
    public static final String PERM_CONTROL = "com.ooxxcc.nfctoggle.permission.CONTROL";

    public static final String ACTION_RF_ON = "com.ooxxcc.nfctoggle.ACTION_RF_ON";
    public static final String ACTION_RF_OFF = "com.ooxxcc.nfctoggle.ACTION_RF_OFF";
    public static final String ACTION_QUERY_CARDS = "com.ooxxcc.nfctoggle.ACTION_QUERY_CARDS";
    public static final String ACTION_CARDS_RESULT = "com.ooxxcc.nfctoggle.ACTION_CARDS_RESULT";
    public static final String ACTION_UPDATE_CONFIG = "com.ooxxcc.nfctoggle.ACTION_UPDATE_CONFIG";
    public static final String ACTION_MANUAL_TOGGLE = "com.ooxxcc.nfctoggle.ACTION_MANUAL_TOGGLE";
    public static final String ACTION_TOGGLE_RESULT = "com.ooxxcc.nfctoggle.ACTION_TOGGLE_RESULT";
    public static final String ACTION_CLEAR_LOGS = "com.ooxxcc.nfctoggle.ACTION_CLEAR_LOGS";

    public static final String EXTRA_QUERY_NONCE = "query_nonce";
    public static final String EXTRA_SAVE_ACK = "save_ack";
    private static final String EXTRA_RF_SEQ = "rf_seq";
    private static final long COLD_START_RETRY_MS = 250L;

    private static final String ACTION_TSM_WAKE_UP = "com.miui.tsmclient.action.WAKE_UP_DAEMON";
    private static final String CLS_TSM_MONITOR = "com.miui.tsmclient.service.NfcEventMonitorService";

    private static final String PREF_NAME = "nfc_card_toggle_cfg";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_RING_AIDS = "ring_aids";
    public static final String KEY_RING_CONFIGURED = "ring_configured";
    private static final String KEY_AID_A = "aid_a";
    private static final String KEY_AID_B = "aid_b";
    public static final String KEY_SCAN_INTERVAL_MS = "scan_interval_ms";
    public static final String KEY_STOP_GRACE_MS = "stop_grace_ms";
    public static final String KEY_SETTLE_MS = "settle_ms";
    public static final String KEY_COOLDOWN_MS = "cooldown_ms";
    public static final String KEY_VIBRATE = "vibrate";

    public static final int DEFAULT_SCAN_INTERVAL_MS = CardRingRouter.DEFAULT_SCAN_INTERVAL_MS;
    public static final int DEFAULT_STOP_GRACE_MS = CardRingRouter.DEFAULT_STOP_GRACE_MS;
    public static final int DEFAULT_SETTLE_MS = 80;
    public static final int DEFAULT_COOLDOWN_MS = 900;
    private static final long MAX_BURST_DURATION_MS = 15000L;
    private static final String LOG_FILE_NAME = "nfctoggle_events.log";
    private static final int MAX_LOG_LINES = 120;

    // com.android.nfc 侧状态
    private static volatile long sLastFieldOnMs = 0L;
    private static final AtomicLong sRfSeq = new AtomicLong(0L);
    private static PowerManager.WakeLock sNfcWakeLock;
    private static Handler sNfcHandler;
    private static Runnable sPendingRfRetry;

    // com.miui.tsmclient 侧状态（除 sInRfField 供复检外，均仅由 sWorkerHandler 单线程读写）
    private static volatile boolean sTsmInitialized = false;
    private static volatile long sLastSwitchElapsedMs = 0L;
    private static volatile String sLastSourceAid = "";
    private static volatile String sLastTargetAid = "";
    private static volatile boolean sInRfField = false;
    private static long sLastHandledRfSeq = -1L;
    private static Handler sWorkerHandler;
    private static boolean sBurstActive = false;
    private static long sBurstStartMs = 0L;
    private static int sBurstSteps = 0;
    private static int sBurstIntervalMs = DEFAULT_SCAN_INTERVAL_MS;
    private static int sBurstStopGraceMs = DEFAULT_STOP_GRACE_MS;
    private static String sBurstCurrentAid = "";
    private static List<String> sBurstRing = new ArrayList<>();
    private static Map<String, Object> sBurstDoorCards = new HashMap<>();
    private static Runnable sPendingBurstTick;
    private static Runnable sPendingStopBurst;
    private static PowerManager.WakeLock sTsmWakeLock;
    private static final Object sLogLock = new Object();
    private static final SimpleDateFormat sLogDateFmt = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (PKG_NFC.equals(lpparam.packageName)) {
            hookNfcService(lpparam);
        } else if (PKG_TSM.equals(lpparam.packageName) && PKG_TSM.equals(lpparam.processName)) {
            hookTsmClient(lpparam);
        }
    }

    private static Handler getNfcHandler() {
        if (sNfcHandler == null) {
            synchronized (MainHook.class) {
                if (sNfcHandler == null) {
                    sNfcHandler = new Handler(Looper.getMainLooper());
                }
            }
        }
        return sNfcHandler;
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

    private static void sendRfBroadcast(Context ctx, String action, long seq, long duration, long sentMs, boolean isRetry) {
        try {
            Intent intent = new Intent(action);
            intent.setPackage(PKG_TSM);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            intent.putExtra(EXTRA_RF_SEQ, seq);
            intent.putExtra("duration_ms", duration);
            intent.putExtra("nfc_sent_ms", sentMs);
            ctx.sendBroadcast(intent);
            Log.i(TAG, "[NFC] sent " + action + " seq=" + seq + " dur=" + duration + "ms retry=" + isRetry);
        } catch (Throwable t) {
            Log.e(TAG, "[NFC] send " + action + " failed", t);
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
                            try {
                                boolean fieldOn = (Boolean) param.args[0];
                                long now = SystemClock.elapsedRealtime();
                                Context ctx = null;
                                try {
                                    ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                                } catch (Throwable ignored) {
                                }
                                Handler nfcHandler = getNfcHandler();
                                if (fieldOn) {
                                    sLastFieldOnMs = now;
                                    if (ctx != null) {
                                        final Context appCtx = ctx.getApplicationContext();
                                        final long seq = sRfSeq.incrementAndGet();
                                        acquireNfcWakeLock(appCtx, 3000L);
                                        wakeTsmProcess(appCtx);
                                        sendRfBroadcast(appCtx, ACTION_RF_ON, seq, 0L, now, false);

                                        // 冷启动兜底：250ms 后携带同一 rf_seq 幂等补发一次 RF_ON，热进程按 seq 自动去重。
                                        Runnable retry = () -> sendRfBroadcast(
                                                appCtx, ACTION_RF_ON, seq, 0L, SystemClock.elapsedRealtime(), true);
                                        synchronized (MainHook.class) {
                                            if (sPendingRfRetry != null) {
                                                nfcHandler.removeCallbacks(sPendingRfRetry);
                                            }
                                            sPendingRfRetry = retry;
                                        }
                                        nfcHandler.postDelayed(retry, COLD_START_RETRY_MS);
                                    }
                                    return;
                                }
                                final long duration = (sLastFieldOnMs > 0) ? (now - sLastFieldOnMs) : -1L;
                                sLastFieldOnMs = 0L;
                                synchronized (MainHook.class) {
                                    if (sPendingRfRetry != null) {
                                        nfcHandler.removeCallbacks(sPendingRfRetry);
                                        sPendingRfRetry = null;
                                    }
                                }
                                if (ctx != null) {
                                    final Context appCtx = ctx.getApplicationContext();
                                    final long seq = sRfSeq.incrementAndGet();
                                    acquireNfcWakeLock(appCtx, 2000L);
                                    sendRfBroadcast(appCtx, ACTION_RF_OFF, seq, duration, now, false);
                                }
                            } catch (Throwable t) {
                                Log.e(TAG, "[NFC] onFieldChangeDetected hook error", t);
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

        // 1. RF 事件通道（来自系统进程 com.android.nfc，不持有模块自签权限；事件天然受冷却与 rf_seq 去重保护）
        IntentFilter rfFilter = new IntentFilter();
        rfFilter.addAction(ACTION_RF_ON);
        rfFilter.addAction(ACTION_RF_OFF);
        BroadcastReceiver rfReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) {
                    return;
                }
                final String action = intent.getAction();
                final long rfSeq = intent.getLongExtra(EXTRA_RF_SEQ, -1L);
                final long durationMs = intent.getLongExtra("duration_ms", -1L);
                final long nfcSentMs = intent.getLongExtra("nfc_sent_ms", 0L);
                final long ipcDelayMs = nfcSentMs > 0 ? Math.max(0L, SystemClock.elapsedRealtime() - nfcSentMs) : -1L;
                if (ACTION_RF_ON.equals(action)) {
                    acquireTsmWakeLock(appCtx, 4000L);
                    sInRfField = true;
                    sWorkerHandler.post(() -> {
                        if (rfSeq > 0 && rfSeq == sLastHandledRfSeq) {
                            return;
                        }
                        if (rfSeq > 0) {
                            sLastHandledRfSeq = rfSeq;
                        }
                        handleRfOnOnWorker(appCtx, cl, ipcDelayMs);
                    });
                } else if (ACTION_RF_OFF.equals(action)) {
                    acquireTsmWakeLock(appCtx, 2500L);
                    sInRfField = false;
                    sWorkerHandler.post(() -> {
                        if (rfSeq > 0 && rfSeq == sLastHandledRfSeq) {
                            return;
                        }
                        if (rfSeq > 0) {
                            sLastHandledRfSeq = rfSeq;
                        }
                        handleRfOffOnWorker(appCtx, cl, durationMs, ipcDelayMs);
                    });
                }
            }
        };

        // 2. 控制通道（仅放行持有本模块自签 signature 权限 PERM_CONTROL 的发送方，阻断任意第三方应用）
        IntentFilter ctrlFilter = new IntentFilter();
        ctrlFilter.addAction(ACTION_QUERY_CARDS);
        ctrlFilter.addAction(ACTION_UPDATE_CONFIG);
        ctrlFilter.addAction(ACTION_MANUAL_TOGGLE);
        ctrlFilter.addAction(ACTION_CLEAR_LOGS);
        BroadcastReceiver ctrlReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || intent.getAction() == null) {
                    return;
                }
                final String action = intent.getAction();
                final String nonce = intent.getStringExtra(EXTRA_QUERY_NONCE);
                if (ACTION_QUERY_CARDS.equals(action)) {
                    sWorkerHandler.post(() -> handleQueryCards(appCtx, cl, nonce, false));
                } else if (ACTION_UPDATE_CONFIG.equals(action)) {
                    final Bundle extras = intent.getExtras();
                    sWorkerHandler.post(() -> {
                        try {
                            boolean ok = handleUpdateConfig(appCtx, cl, extras);
                            handleQueryCards(appCtx, cl, nonce, ok);
                        } catch (Throwable t) {
                            Log.e(TAG, "[TSM] handleUpdateConfig error", t);
                        }
                    });
                } else if (ACTION_CLEAR_LOGS.equals(action)) {
                    sWorkerHandler.post(() -> {
                        clearEventLogs(appCtx);
                        handleQueryCards(appCtx, cl, nonce, false);
                    });
                } else if (ACTION_MANUAL_TOGGLE.equals(action)) {
                    acquireTsmWakeLock(appCtx, 3000L);
                    sWorkerHandler.post(() -> {
                        String msg = performToggle(appCtx, cl, true, "manual");
                        Intent resp = new Intent(ACTION_TOGGLE_RESULT);
                        resp.setPackage(PKG_SELF);
                        if (!TextUtils.isEmpty(nonce)) {
                            resp.putExtra(EXTRA_QUERY_NONCE, nonce);
                        }
                        resp.putExtra("message", msg);
                        appCtx.sendBroadcast(resp);
                        sWorkerHandler.postDelayed(() -> handleQueryCards(appCtx, cl, nonce, false), 800);
                    });
                }
            }
        };

        // 1. RF 事件通道：要求发送方持有系统特权签名权限 WRITE_SECURE_SETTINGS（com.android.nfc 必然持有，第三方应用无法伪造）
        final String permNfcSender = "android.permission.WRITE_SECURE_SETTINGS";
        if (Build.VERSION.SDK_INT >= 33) {
            appCtx.registerReceiver(rfReceiver, rfFilter, permNfcSender, null, Context.RECEIVER_EXPORTED);
            appCtx.registerReceiver(ctrlReceiver, ctrlFilter, PERM_CONTROL, null, Context.RECEIVER_EXPORTED);
        } else {
            appCtx.registerReceiver(rfReceiver, rfFilter, permNfcSender, null);
            appCtx.registerReceiver(ctrlReceiver, ctrlFilter, PERM_CONTROL, null);
        }
        sWorkerHandler.post(() -> appendEventLog(appCtx, "INIT", "receiver_registered v5.1 (700ms-burst)"));
        Log.i(TAG, "[TSM] BroadcastReceivers registered in main process (v5.0)");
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

    private static boolean handleUpdateConfig(Context ctx, ClassLoader cl, Bundle extras) {
        if (extras == null) {
            return false;
        }
        SharedPreferences.Editor ed = getPrefs(ctx).edit();
        if (extras.containsKey(KEY_ENABLED)) ed.putBoolean(KEY_ENABLED, extras.getBoolean(KEY_ENABLED, true));
        if (extras.containsKey(KEY_RING_AIDS)) {
            ArrayList<String> list = extras.getStringArrayList(KEY_RING_AIDS);
            String csv = list != null
                    ? CardRingRouter.serializeRing(list)
                    : CardRingRouter.serializeRing(CardRingRouter.parseRing(extras.getString(KEY_RING_AIDS, ""), "", ""));
            ed.putString(KEY_RING_AIDS, csv);
            ed.putBoolean(KEY_RING_CONFIGURED, !csv.isEmpty());
        } else if (extras.containsKey(KEY_AID_A) || extras.containsKey(KEY_AID_B)) {
            List<String> legacy = CardRingRouter.parseRing("", extras.getString(KEY_AID_A, ""), extras.getString(KEY_AID_B, ""));
            String csv = CardRingRouter.serializeRing(legacy);
            ed.putString(KEY_RING_AIDS, csv);
            ed.putBoolean(KEY_RING_CONFIGURED, !csv.isEmpty());
        }
        if (extras.containsKey(KEY_SCAN_INTERVAL_MS)) {
            ed.putInt(KEY_SCAN_INTERVAL_MS,
                    CardRingRouter.clampScanIntervalMs(extras.getInt(KEY_SCAN_INTERVAL_MS, DEFAULT_SCAN_INTERVAL_MS)));
        }
        if (extras.containsKey(KEY_STOP_GRACE_MS)) {
            ed.putInt(KEY_STOP_GRACE_MS,
                    CardRingRouter.clampStopGraceMs(extras.getInt(KEY_STOP_GRACE_MS, DEFAULT_STOP_GRACE_MS)));
        }
        if (extras.containsKey(KEY_SETTLE_MS)) ed.putInt(KEY_SETTLE_MS, extras.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS));
        if (extras.containsKey(KEY_COOLDOWN_MS)) ed.putInt(KEY_COOLDOWN_MS, extras.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS));
        if (extras.containsKey(KEY_VIBRATE)) ed.putBoolean(KEY_VIBRATE, extras.getBoolean(KEY_VIBRATE, true));
        boolean ok = ed.commit();

        SharedPreferences p = getPrefs(ctx);
        boolean enabledNow = p.getBoolean(KEY_ENABLED, true);
        if (!enabledNow && sBurstActive) {
            stopBurstOnWorker(ctx, cl, "disabled");
        }
        List<String> ring = loadConfiguredRing(p);
        String detail = "enabled=" + enabledNow
                + " ring=" + ring.size()
                + " interval=" + p.getInt(KEY_SCAN_INTERVAL_MS, DEFAULT_SCAN_INTERVAL_MS)
                + "ms grace=" + p.getInt(KEY_STOP_GRACE_MS, DEFAULT_STOP_GRACE_MS) + "ms";
        appendEventLog(ctx, "CFG", detail);
        Log.i(TAG, "[TSM] config updated: " + detail);
        return ok;
    }

    /** RF_ON（贴靠读卡器）：取消离场停刷宽限，若尚未进入轮刷态则按 700ms 周期启动多卡轮流刷卡。 */
    private static void handleRfOnOnWorker(final Context ctx, final ClassLoader cl, final long ipcDelayMs) {
        SharedPreferences prefs = getPrefs(ctx);
        if (!prefs.getBoolean(KEY_ENABLED, true)) {
            if (sBurstActive) {
                stopBurstOnWorker(ctx, cl, "disabled");
            } else {
                appendEventLog(ctx, "SKIP", "disabled");
            }
            return;
        }
        boolean resumedFromGrace = false;
        if (sPendingStopBurst != null) {
            sWorkerHandler.removeCallbacks(sPendingStopBurst);
            sPendingStopBurst = null;
            resumedFromGrace = true;
        }
        if (sBurstActive) {
            acquireTsmWakeLock(ctx, sBurstIntervalMs + sBurstStopGraceMs + 1500L);
            if (resumedFromGrace) {
                appendEventLog(ctx, "RF_ON", "continue_burst steps=" + sBurstSteps + " ipc=" + ipcDelayMs + "ms");
            }
            return;
        }
        List<String> configuredRing = loadConfiguredRing(prefs);
        if (configuredRing.size() < 2) {
            appendEventLog(ctx, "SKIP", "ring_lt_2");
            return;
        }
        try {
            Map<String, Object> doorCards = getDoorAccessCardMap(ctx, cl);
            List<String> validRing = CardRingRouter.retainValidDoorCards(configuredRing, doorCards.keySet());
            if (validRing.size() < 2) {
                appendEventLog(ctx, "SKIP", "valid_ring_lt_2");
                return;
            }
            String activeAid = getCurrentActiveAid(ctx, cl);
            String defaultAid = getCurrentDefaultAid(ctx, cl);
            String curAid = !TextUtils.isEmpty(activeAid) ? activeAid : defaultAid;
            if (CardRingRouter.resolveNext(validRing, curAid, false) == null) {
                appendEventLog(ctx, "SKIP", "not_in_door_ring cur=" + shortAid(curAid));
                return;
            }
            int intervalMs = CardRingRouter.clampScanIntervalMs(
                    prefs.getInt(KEY_SCAN_INTERVAL_MS, DEFAULT_SCAN_INTERVAL_MS));
            int stopGraceMs = CardRingRouter.clampStopGraceMs(
                    prefs.getInt(KEY_STOP_GRACE_MS, DEFAULT_STOP_GRACE_MS));

            sBurstActive = true;
            sBurstStartMs = SystemClock.elapsedRealtime();
            sBurstSteps = 0;
            sBurstIntervalMs = intervalMs;
            sBurstStopGraceMs = stopGraceMs;
            sBurstCurrentAid = curAid;
            sBurstRing = validRing;
            sBurstDoorCards = doorCards;

            acquireTsmWakeLock(ctx, intervalMs + stopGraceMs + 1500L);
            appendEventLog(ctx, "BURST_START", "cur=" + shortAid(curAid)
                    + " ring=" + validRing.size() + " interval=" + intervalMs + "ms grace=" + stopGraceMs
                    + "ms screen=" + isInteractive(ctx) + " ipc=" + ipcDelayMs + "ms");
            scheduleNextBurstTickOnWorker(ctx, cl);
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] handleRfOnOnWorker error", t);
            appendEventLog(ctx, "ERR", "burst_start: " + t.getMessage());
        }
    }

    private static void scheduleNextBurstTickOnWorker(final Context ctx, final ClassLoader cl) {
        if (sPendingBurstTick != null) {
            sWorkerHandler.removeCallbacks(sPendingBurstTick);
            sPendingBurstTick = null;
        }
        if (!sBurstActive) return;
        Runnable tick = () -> {
            sPendingBurstTick = null;
            runBurstTickOnWorker(ctx, cl);
        };
        sPendingBurstTick = tick;
        sWorkerHandler.postDelayed(tick, sBurstIntervalMs);
    }

    private static void runBurstTickOnWorker(final Context ctx, final ClassLoader cl) {
        if (!sBurstActive) return;
        if (!getPrefs(ctx).getBoolean(KEY_ENABLED, true)) {
            stopBurstOnWorker(ctx, cl, "disabled");
            return;
        }
        long elapsed = SystemClock.elapsedRealtime() - sBurstStartMs;
        if (CardRingRouter.isBurstLimitReached(sBurstSteps) || elapsed >= MAX_BURST_DURATION_MS) {
            stopBurstOnWorker(ctx, cl, "limit_reached");
            return;
        }
        String nextAid = CardRingRouter.resolveNext(sBurstRing, sBurstCurrentAid, false);
        if (nextAid == null) {
            stopBurstOnWorker(ctx, cl, "ring_invalid");
            return;
        }
        Object targetCard = sBurstDoorCards.get(nextAid);
        if (targetCard == null) {
            stopBurstOnWorker(ctx, cl, "card_missing");
            return;
        }
        try {
            acquireTsmWakeLock(ctx, sBurstIntervalMs + sBurstStopGraceMs + 1500L);
            String targetName = safeCardName(targetCard, nextAid);
            activateCardViaDaemon(ctx, cl, targetCard);
            String prevAid = sBurstCurrentAid;
            sBurstCurrentAid = nextAid;
            sLastSourceAid = prevAid;
            sLastTargetAid = nextAid;
            sLastSwitchElapsedMs = SystemClock.elapsedRealtime();
            sBurstSteps++;
            if (getPrefs(ctx).getBoolean(KEY_VIBRATE, true)) {
                vibrateTick(ctx, 22);
            }
            int pos = sBurstRing.indexOf(nextAid) + 1;
            appendEventLog(ctx, "BURST_STEP", "#" + sBurstSteps + " " + shortAid(prevAid)
                    + "->" + shortAid(nextAid) + "(" + targetName + " " + pos + "/" + sBurstRing.size()
                    + ") inField=" + sInRfField);
            Log.i(TAG, "[TSM] burst step #" + sBurstSteps + " -> " + targetName);
            scheduleNextBurstTickOnWorker(ctx, cl);
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] runBurstTickOnWorker error", t);
            appendEventLog(ctx, "ERR", "burst_step: " + t.getMessage());
            stopBurstOnWorker(ctx, cl, "activate_error");
        }
    }

    /** RF_OFF（移开或脉冲掉场）：延迟 stopGraceMs 停刷，避免脉冲读卡器瞬断打断 700ms 轮刷。 */
    private static void handleRfOffOnWorker(final Context ctx, final ClassLoader cl, final long durationMs, final long ipcDelayMs) {
        if (!sBurstActive) {
            return;
        }
        if (sPendingStopBurst != null) {
            sWorkerHandler.removeCallbacks(sPendingStopBurst);
            sPendingStopBurst = null;
        }
        Runnable stopTask = () -> {
            sPendingStopBurst = null;
            if (!sInRfField && sBurstActive) {
                stopBurstOnWorker(ctx, cl, "rf_off dur=" + durationMs + "ms ipc=" + ipcDelayMs + "ms");
            }
        };
        sPendingStopBurst = stopTask;
        sWorkerHandler.postDelayed(stopTask, sBurstStopGraceMs);
    }

    private static void stopBurstOnWorker(final Context ctx, final ClassLoader cl, final String reason) {
        if (sPendingBurstTick != null) {
            sWorkerHandler.removeCallbacks(sPendingBurstTick);
            sPendingBurstTick = null;
        }
        if (sPendingStopBurst != null) {
            sWorkerHandler.removeCallbacks(sPendingStopBurst);
            sPendingStopBurst = null;
        }
        if (!sBurstActive) return;
        sBurstActive = false;
        String finalAid = sBurstCurrentAid;
        int steps = sBurstSteps;
        Object finalCard = sBurstDoorCards.get(finalAid);
        if (steps > 0 && finalCard != null) {
            try {
                String defaultAid = getCurrentDefaultAid(ctx, cl);
                if (!TextUtils.isEmpty(defaultAid) && !defaultAid.contains("none")) {
                    saveDefaultRfCard(ctx, cl, finalCard);
                }
            } catch (Throwable saveErr) {
                Log.w(TAG, "[TSM] saveDefaultRfCard on burst stop failed: " + saveErr.getMessage());
            }
        }
        sBurstDoorCards = new HashMap<>();
        sBurstRing = new ArrayList<>();
        appendEventLog(ctx, "BURST_STOP", "steps=" + steps + " final=" + shortAid(finalAid) + " " + reason);
        Log.i(TAG, "[TSM] burst stopped: steps=" + steps + " final=" + shortAid(finalAid) + " " + reason);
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

            // 激活前最后一次复检 RF 场，避免在读取卡表期间重新靠近读卡器仍被切卡
            if (!forceManual && sInRfField) {
                appendEventLog(ctx, "SKIP", "rf_reentered_before_activate " + reason);
                return "读卡器仍在场，跳过切换";
            }

            String targetName = safeCardName(targetCard, targetAid);
            // 先调用 DaemonService 激活，成功后再持久化默认卡，避免激活异常留下不一致默认卡状态
            activateCardViaDaemon(ctx, cl, targetCard);
            if (!TextUtils.isEmpty(defaultAid) && !defaultAid.contains("none")) {
                try {
                    saveDefaultRfCard(ctx, cl, targetCard);
                } catch (Throwable saveErr) {
                    Log.w(TAG, "[TSM] saveDefaultRfCard failed after activate: " + saveErr.getMessage());
                }
            }

            sLastSourceAid = curAid;
            sLastTargetAid = targetAid;
            sLastSwitchElapsedMs = SystemClock.elapsedRealtime();
            if (prefs.getBoolean(KEY_VIBRATE, true)) {
                vibrateTick(ctx, 40);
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

    private static void handleQueryCards(Context ctx, ClassLoader cl, String nonce, boolean saveAck) {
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
            if (!TextUtils.isEmpty(nonce)) {
                resp.putExtra(EXTRA_QUERY_NONCE, nonce);
            }
            resp.putExtra(EXTRA_SAVE_ACK, saveAck);
            resp.putExtra(KEY_RING_CONFIGURED, prefs.getBoolean(KEY_RING_CONFIGURED, !ring.isEmpty()));
            resp.putStringArrayListExtra("aids", aids);
            resp.putStringArrayListExtra("names", names);
            resp.putStringArrayListExtra(KEY_RING_AIDS, ring);
            resp.putExtra("active_aid", getCurrentActiveAid(ctx, cl));
            resp.putExtra("default_aid", getCurrentDefaultAid(ctx, cl));
            resp.putExtra(KEY_ENABLED, prefs.getBoolean(KEY_ENABLED, true));
            resp.putExtra(KEY_SCAN_INTERVAL_MS,
                    CardRingRouter.clampScanIntervalMs(prefs.getInt(KEY_SCAN_INTERVAL_MS, DEFAULT_SCAN_INTERVAL_MS)));
            resp.putExtra(KEY_STOP_GRACE_MS,
                    CardRingRouter.clampStopGraceMs(prefs.getInt(KEY_STOP_GRACE_MS, DEFAULT_STOP_GRACE_MS)));
            resp.putExtra(KEY_SETTLE_MS, prefs.getInt(KEY_SETTLE_MS, DEFAULT_SETTLE_MS));
            resp.putExtra(KEY_COOLDOWN_MS, prefs.getInt(KEY_COOLDOWN_MS, DEFAULT_COOLDOWN_MS));
            resp.putExtra(KEY_VIBRATE, prefs.getBoolean(KEY_VIBRATE, true));
            resp.putExtra("recent_logs", readRecentEventLogs(ctx, 18));
            ctx.sendBroadcast(resp);
        } catch (Throwable t) {
            Log.e(TAG, "[TSM] handleQueryCards error", t);
        }
    }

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
                String ts = sLogDateFmt.format(new Date());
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

    private static void vibrateTick(Context ctx, long durationMs) {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Throwable ignored) {
        }
    }

    private static String shortAid(String aid) {
        if (aid == null) return "";
        return aid.length() > 8 ? (".." + aid.substring(aid.length() - 8)) : aid;
    }
}
