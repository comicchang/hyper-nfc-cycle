package com.ooxxcc.nfctoggle;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.ooxxcc.evaui.EvaTelemetryViews.AlertPlateView;
import com.ooxxcc.evaui.EvaTelemetryViews.HexFieldView;
import com.ooxxcc.evaui.EvaTelemetryViews.SectorTableView;
import com.ooxxcc.evaui.EvaTelemetryViews.SegmentedMeterView;
import com.ooxxcc.evaui.EvaTelemetryViews.SevenSegmentView;
import com.ooxxcc.evaui.EvaUi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 门禁多卡循环轮询配置界面（支持 2 张及以上任意数量门禁卡，严格排除非门禁卡）。
 */
public class ConfigActivity extends Activity {

    private EvaUi ui;
    private TextView mConnBadge;
    private TextView mActiveCardView;
    private TextView mStatusSubView;
    private TextView mRingPreview;
    private Switch mEnableSwitch;
    private Switch mVibrateSwitch;
    private LinearLayout mCardListBox;
    private EditText mSettleInput;
    private EditText mCooldownInput;
    private TextView mLogView;

    private final Map<String, String> mAllDoorCards = new LinkedHashMap<>();
    private final List<String> mSelectedRing = new ArrayList<>();
    private LinearLayout mTeleBox;
    private String mActiveAidLatest = "";
    private int mSettleMsLatest = MainHook.DEFAULT_SETTLE_MS;
    private int mCooldownMsLatest = MainHook.DEFAULT_COOLDOWN_MS;
    private boolean mReceiverRegistered = false;
    private boolean mFormHydrated = false;
    private String mExpectedNonce = "";
    private String mPendingSaveNonce = "";

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String nonce = intent.getStringExtra(MainHook.EXTRA_QUERY_NONCE);
            if (mExpectedNonce.isEmpty() || !mExpectedNonce.equals(nonce)) {
                return;
            }
            String action = intent.getAction();
            if (MainHook.ACTION_CARDS_RESULT.equals(action)) {
                updateFromResult(intent, nonce);
            } else if (MainHook.ACTION_TOGGLE_RESULT.equals(action)) {
                String msg = intent.getStringExtra("message");
                Toast.makeText(ConfigActivity.this, msg != null ? msg : "切换完成", Toast.LENGTH_SHORT).show();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ui = EvaUi.of(this);
        ui.applyWindow(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!mReceiverRegistered) {
            IntentFilter f = new IntentFilter();
            f.addAction(MainHook.ACTION_CARDS_RESULT);
            f.addAction(MainHook.ACTION_TOGGLE_RESULT);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(mReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(mReceiver, f);
            }
            mReceiverRegistered = true;
        }
        queryCards();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mReceiverRegistered) {
            unregisterReceiver(mReceiver);
            mReceiverRegistered = false;
        }
    }

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(ui.bg);
        outer.setFitsSystemWindows(true);
        outer.addView(ui.hazardBar(5));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(ui.bg);
        page.setPadding(dp(14), dp(12), dp(14), dp(28));
        ui.resetSectionCounter();

        // MAGI 顶部遥测行
        LinearLayout telemetryRow = new LinearLayout(this);
        telemetryRow.setOrientation(LinearLayout.HORIZONTAL);
        telemetryRow.setGravity(Gravity.CENTER_VERTICAL);
        telemetryRow.addView(ui.mono("MAGI-03 // NFC.CYCLE", 10f, ui.accent, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView themeBtn = ui.chip(EvaUi.themeModeLabel(this), ui.surface, ui.text, ui.borderBright);
        themeBtn.setOnClickListener(v -> {
            EvaUi.cycleThemeMode(this);
            recreate();
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.rightMargin = dp(6);
        telemetryRow.addView(themeBtn, tlp);

        TextView restartPill = ui.chip("REBOOT", ui.accentSoft, ui.accent, ui.accent);
        restartPill.setOnClickListener(v -> HyperUi.restartScopedApps(this, restartPill, null, () -> {
            if (mConnBadge != null) {
                mConnBadge.postDelayed(this::queryCards, 1500L);
            }
        }));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.rightMargin = dp(6);
        telemetryRow.addView(restartPill, rlp);

        mConnBadge = ui.chip("○ SYNCING", ui.surface, ui.muted, ui.border);
        telemetryRow.addView(mConnBadge);
        page.addView(telemetryRow, lpMatchWrap(0, dp(10)));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        View rail = new View(this);
        rail.setBackgroundColor(ui.accent);
        LinearLayout.LayoutParams railLp = new LinearLayout.LayoutParams(dp(3), dp(36));
        railLp.rightMargin = dp(10);
        header.addView(rail, railLp);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = makeText("NFC.CYCLE", 23, ui.text, true);
        if (Build.VERSION.SDK_INT >= 21) titleTv.setLetterSpacing(0.08f);
        titleBox.addView(titleTv);
        TextView sub = ui.mono("NERV ACCESS RING // 仅限门禁卡 · 支持多卡按序自动循环", 10f, ui.muted, false);
        sub.setPadding(0, dp(2), 0, 0);
        titleBox.addView(sub);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(header, lpMatchWrap(0, dp(10)));

        LinearLayout ruleBar = new LinearLayout(this);
        ruleBar.setOrientation(LinearLayout.HORIZONTAL);
        View ruleA = new View(this);
        ruleA.setBackgroundColor(ui.accent);
        ruleBar.addView(ruleA, new LinearLayout.LayoutParams(dp(56), dp(2)));
        View ruleB = new View(this);
        ruleB.setBackgroundColor(ui.border);
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(0, Math.max(1, dp(1)), 1f);
        rblp.gravity = Gravity.BOTTOM;
        ruleBar.addView(ruleB, rblp);
        page.addView(ruleBar, lpMatchWrap(0, dp(10)));

        // 当前状态 + 3 步引导
        LinearLayout statusCard = ui.card(ui.accent);
        statusCard.setPadding(dp(14), dp(12), dp(12), dp(12));
        statusCard.addView(ui.mono("ACTIVE CARD // CURRENT SLOT", 9.5f, ui.accent, true));
        mActiveCardView = makeText("正在读取小米智能卡门禁列表…", 16, ui.text, true);
        mActiveCardView.setPadding(0, dp(4), 0, dp(4));
        statusCard.addView(mActiveCardView);
        mStatusSubView = makeText("请确认已在 Vector 勾选「NFC 服务」和「小米智能卡」作用域", 11.5f, ui.muted, false);
        statusCard.addView(mStatusSubView, lpMatchWrap(0, dp(8)));
        TextView guide = makeText(
                "3 步上手：1. Vector 勾选 NFC 服务 + 小米智能卡并重启  2. 点选 2 张以上门禁卡并用 ↑/↓ 排顺序  3. 保存后刷卡离场自动切下一张。",
                11, ui.muted, false);
        guide.setPadding(dp(10), dp(8), dp(10), dp(8));
        guide.setBackground(ui.chamfer(ui.surface, ui.border, 4));
        statusCard.addView(guide);
        page.addView(statusCard, lpMatchWrap(0, dp(4)));

        // MAGI-03 卡槽矩阵与遥测面板
        page.addView(ui.sectionHeader("卡槽矩阵与遥测", "MAGI-03.SLOT"));
        LinearLayout teleCard = makeCard();
        mTeleBox = new LinearLayout(this);
        mTeleBox.setOrientation(LinearLayout.VERTICAL);
        teleCard.addView(mTeleBox);
        page.addView(teleCard, lpMatchWrap(0, dp(4)));

        // 分组：轮询开关
        page.addView(ui.sectionHeader("基础开关", "SWITCH"));
        LinearLayout swCard = ui.card();
        mEnableSwitch = new Switch(this);
        mEnableSwitch.setChecked(true);
        swCard.addView(ui.switchRow("CYC", ui.accent,
                "启用刷卡后自动轮询",
                "仅当当前激活卡在下方门禁队列中时才切向下一张", mEnableSwitch));
        swCard.addView(ui.divider());

        mVibrateSwitch = new Switch(this);
        mVibrateSwitch.setChecked(true);
        swCard.addView(ui.switchRow("VIB", ui.green,
                "切换完成轻震提示",
                "息屏刷完也能靠手感确认已经切好", mVibrateSwitch));
        page.addView(swCard, lpMatchWrap(0, dp(4)));

        // 分组：门禁轮询队列
        page.addView(ui.sectionHeader("门禁轮询队列", "DOOR.RING"));
        LinearLayout cfgCard = makeCard();
        mRingPreview = ui.mono("RING // 请至少点选 2 张门禁卡", 11.5f, ui.accent, true);
        mRingPreview.setPadding(dp(10), dp(8), dp(10), dp(8));
        mRingPreview.setBackground(ui.chamfer(ui.accentSoft, ui.accent, 4));
        cfgCard.addView(mRingPreview, lpMatchWrap(0, dp(10)));

        mCardListBox = new LinearLayout(this);
        mCardListBox.setOrientation(LinearLayout.VERTICAL);
        cfgCard.addView(mCardListBox, lpMatchWrap(0, dp(12)));

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        mSettleInput = addNumField(timeRow, "离场延迟 (ms，默认 80)", String.valueOf(MainHook.DEFAULT_SETTLE_MS), true);
        mCooldownInput = addNumField(timeRow, "防抖冷却 (ms，默认 900)", String.valueOf(MainHook.DEFAULT_COOLDOWN_MS), false);
        cfgCard.addView(timeRow, lpMatchWrap(0, dp(14)));

        TextView saveBtn = ui.primaryButton("COMMIT // 保存并立即生效");
        saveBtn.setOnClickListener(v -> saveConfig());
        cfgCard.addView(saveBtn, lpMatchWrap(0, dp(8)));

        LinearLayout opRow = new LinearLayout(this);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView testBtn = ui.secondaryButton("STEP NEXT // 测试");
        testBtn.setOnClickListener(v -> sendTsmControl(MainHook.ACTION_MANUAL_TOGGLE, null));
        LinearLayout.LayoutParams op1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        op1.rightMargin = dp(6);
        opRow.addView(testBtn, op1);

        TextView refreshBtn = ui.secondaryButton("SYNC // 刷新列表");
        refreshBtn.setOnClickListener(v -> {
            mFormHydrated = false;
            queryCards();
        });
        LinearLayout.LayoutParams op2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        op2.leftMargin = dp(6);
        opRow.addView(refreshBtn, op2);
        cfgCard.addView(opRow, lpMatchWrap(0, dp(8)));

        TextView restartScopeBtn = ui.secondaryButton("REBOOT // 重启 NFC + 小米智能卡");
        restartScopeBtn.setOnClickListener(v -> HyperUi.restartScopedApps(this, restartScopeBtn, null, () -> {
            if (mConnBadge != null) {
                mConnBadge.postDelayed(this::queryCards, 1500L);
            }
        }));
        cfgCard.addView(restartScopeBtn);
        page.addView(cfgCard, lpMatchWrap(0, dp(4)));

        // 分组：事件日志
        LinearLayout logSecRow = new LinearLayout(this);
        logSecRow.setOrientation(LinearLayout.HORIZONTAL);
        logSecRow.setGravity(Gravity.CENTER_VERTICAL);
        logSecRow.addView(ui.sectionHeader("刷卡与轮询日志", "TRACE.LOG"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clearBtn = ui.chip("CLEAR", ui.redSoft, ui.red, ui.red);
        clearBtn.setOnClickListener(v -> sendTsmControl(MainHook.ACTION_CLEAR_LOGS, null));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        clp.topMargin = dp(8);
        logSecRow.addView(clearBtn, clp);
        page.addView(logSecRow);

        LinearLayout logCard = makeCard();
        mLogView = ui.mono("// 等待读取…", 10.5f, ui.muted, false);
        mLogView.setPadding(dp(10), dp(10), dp(10), dp(10));
        mLogView.setBackground(ui.chamfer(ui.surface, ui.border, 4));
        logCard.addView(mLogView);
        page.addView(logCard);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(outer);
    }

    private String sendTsmControl(String action, Bundle extras) {
        String nonce = UUID.randomUUID().toString();
        mExpectedNonce = nonce;
        Intent i = new Intent(action);
        i.setPackage(MainHook.PKG_TSM);
        i.putExtra(MainHook.EXTRA_QUERY_NONCE, nonce);
        if (extras != null) {
            i.putExtras(extras);
        }
        sendBroadcast(i);
        return nonce;
    }

    private void queryCards() {
        sendTsmControl(MainHook.ACTION_QUERY_CARDS, null);
    }

    private void updateFromResult(Intent intent, String nonce) {
        ArrayList<String> aids = intent.getStringArrayListExtra("aids");
        ArrayList<String> names = intent.getStringArrayListExtra("names");
        ArrayList<String> savedRing = intent.getStringArrayListExtra(MainHook.KEY_RING_AIDS);
        boolean ringConfigured = intent.getBooleanExtra(MainHook.KEY_RING_CONFIGURED, false);
        String activeAid = intent.getStringExtra("active_aid");
        String defaultAid = intent.getStringExtra("default_aid");
        boolean enabled = intent.getBooleanExtra(MainHook.KEY_ENABLED, true);
        int settleMs = intent.getIntExtra(MainHook.KEY_SETTLE_MS, MainHook.DEFAULT_SETTLE_MS);
        int cooldownMs = intent.getIntExtra(MainHook.KEY_COOLDOWN_MS, MainHook.DEFAULT_COOLDOWN_MS);
        boolean vibrate = intent.getBooleanExtra(MainHook.KEY_VIBRATE, true);
        String recentLogs = intent.getStringExtra("recent_logs");

        mAllDoorCards.clear();
        if (aids != null && names != null) {
            for (int i = 0; i < aids.size() && i < names.size(); i++) {
                mAllDoorCards.put(aids.get(i), names.get(i));
            }
        }

        boolean isSaveAck = intent.getBooleanExtra(MainHook.EXTRA_SAVE_ACK, false)
                && !mPendingSaveNonce.isEmpty() && mPendingSaveNonce.equals(nonce);
        if (isSaveAck) {
            mPendingSaveNonce = "";
            Toast.makeText(this, "小米智能卡已确认保存生效", Toast.LENGTH_SHORT).show();
        }

        if (!mFormHydrated || isSaveAck) {
            mSelectedRing.clear();
            if (savedRing != null) {
                for (String aid : savedRing) {
                    if (mAllDoorCards.containsKey(aid) && !mSelectedRing.contains(aid)) {
                        mSelectedRing.add(aid);
                    }
                }
            }
            // 仅在从未保存过配置的首次接入时预选前 2 张作为建议，不覆盖用户主动清空的意图
            if (!ringConfigured && mSelectedRing.isEmpty() && mAllDoorCards.size() >= 2) {
                int added = 0;
                for (String aid : mAllDoorCards.keySet()) {
                    mSelectedRing.add(aid);
                    if (++added >= 2) break;
                }
            }
            mEnableSwitch.setChecked(enabled);
            mVibrateSwitch.setChecked(vibrate);
            mSettleInput.setText(String.valueOf(settleMs));
            mCooldownInput.setText(String.valueOf(cooldownMs));
            mFormHydrated = true;
        }
        if (recentLogs != null) {
            mLogView.setText(recentLogs);
        }

        renderDoorCardList();

        String curAid = !TextUtils.isEmpty(activeAid) ? activeAid : defaultAid;
        String curName = formatCardTitle(curAid);
        mConnBadge.setText(enabled ? "● ONLINE" : "○ PAUSED");
        mConnBadge.setTextColor(enabled ? ui.green : ui.muted);
        mConnBadge.setBackground(ui.chamfer(enabled ? ui.greenSoft : ui.surface, enabled ? ui.green : ui.border, 4));
        mActiveCardView.setText(TextUtils.isEmpty(curName) ? "当前非门禁卡（不触发轮询）" : curName);
        mStatusSubView.setText("已读取 " + mAllDoorCards.size() + " 张门禁卡 · 已加入轮询 "
                + mSelectedRing.size() + " 张 · " + (enabled ? "刷卡离场后按序循环" : "自动轮询已暂停"));

        mActiveAidLatest = !TextUtils.isEmpty(curAid) ? curAid : "";
        mSettleMsLatest = settleMs;
        mCooldownMsLatest = cooldownMs;
        refreshTelemetry();
    }

    private void renderDoorCardList() {
        mCardListBox.removeAllViews();
        if (mSelectedRing.size() >= 2) {
            StringBuilder sb = new StringBuilder("循环顺序：");
            for (int i = 0; i < mSelectedRing.size(); i++) {
                if (i > 0) sb.append(" → ");
                sb.append("#").append(i + 1).append(" ").append(mAllDoorCards.get(mSelectedRing.get(i)));
            }
            sb.append(" → #1");
            mRingPreview.setText(sb.toString());
            mRingPreview.setTextColor(ui.accent);
        } else {
            mRingPreview.setText("轮询队列至少需要 2 张门禁卡（当前已选 " + mSelectedRing.size() + " 张）");
            mRingPreview.setTextColor(ui.amber);
        }

        if (mAllDoorCards.isEmpty()) {
            mCardListBox.addView(makeText("暂未读取到门禁卡，请先打开一次小米钱包或点下方刷新", 12, ui.muted, false));
            return;
        }

        // 先显示已加入轮询的卡片（按顺序），再显示未加入的门禁卡
        List<String> displayOrder = new ArrayList<>(mSelectedRing);
        for (String aid : mAllDoorCards.keySet()) {
            if (!displayOrder.contains(aid)) displayOrder.add(aid);
        }

        for (final String aid : displayOrder) {
            final int selIdx = mSelectedRing.indexOf(aid);
            final boolean selected = selIdx >= 0;
            String name = mAllDoorCards.get(aid);
            String tail = aid.length() > 8 ? aid.substring(aid.length() - 8) : aid;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(10), dp(10));
            row.setBackground(rounded(selected ? ui.accentSoft : ui.surface, selected ? ui.accent : 0, 12));

            TextView badge = ui.mono(selected ? ("#" + (selIdx + 1)) : "+", 11.5f,
                    selected ? ui.textOnAccent : ui.muted, true);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(dp(30));
            badge.setPadding(dp(6), dp(4), dp(6), dp(4));
            badge.setBackground(ui.chamfer(selected ? ui.accent : ui.card, selected ? ui.accent : ui.border, 3));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = dp(10);
            row.addView(badge, blp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(makeText(name, 14, ui.text, true));
            info.addView(makeText("门禁卡 · .." + tail + (selected ? " · 已加入轮询" : " · 点击加入轮询"),
                    11, ui.muted, false));
            row.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(v -> {
                if (mSelectedRing.contains(aid)) {
                    mSelectedRing.remove(aid);
                } else {
                    mSelectedRing.add(aid);
                }
                renderDoorCardList();
            });

            if (selected) {
                if (selIdx > 0) {
                    row.addView(makeOrderBtn("↑", v -> {
                        mSelectedRing.remove(selIdx);
                        mSelectedRing.add(selIdx - 1, aid);
                        renderDoorCardList();
                    }));
                }
                if (selIdx < mSelectedRing.size() - 1) {
                    row.addView(makeOrderBtn("↓", v -> {
                        mSelectedRing.remove(selIdx);
                        mSelectedRing.add(selIdx + 1, aid);
                        renderDoorCardList();
                    }));
                }
            }
            mCardListBox.addView(row, lpMatchWrap(0, dp(8)));
        }
    }

    private TextView makeOrderBtn(String label, View.OnClickListener l) {
        TextView btn = makeText(label, 13, ui.text, true);
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        btn.setBackground(rounded(ui.card, 0, 8));
        btn.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        btn.setLayoutParams(lp);
        return btn;
    }

    private String formatCardTitle(String aid) {
        if (TextUtils.isEmpty(aid)) return "";
        String name = mAllDoorCards.get(aid);
        if (name == null) return "";
        String tail = aid.length() > 8 ? aid.substring(aid.length() - 8) : aid;
        return name + " (.." + tail + ")";
    }

    private void refreshTelemetry() {
        if (mTeleBox == null) return;
        mTeleBox.removeAllViews();
        int total = mAllDoorCards.size();
        int ringSize = mSelectedRing.size();
        int activeIdx = 0;
        if (mActiveAidLatest != null && !mActiveAidLatest.isEmpty()) {
            int i = mSelectedRing.indexOf(mActiveAidLatest);
            if (i >= 0) activeIdx = i + 1;
        }

        LinearLayout slotRow = new LinearLayout(this);
        slotRow.setOrientation(LinearLayout.HORIZONTAL);
        slotRow.setGravity(Gravity.CENTER_VERTICAL);
        slotRow.setPadding(0, dp(8), 0, dp(4));
        slotRow.addView(ui.mono("ACTIVE SLOT // 当前槽位", 9.5f, ui.muted, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        SevenSegmentView segCur = ui.sevenSegment(2, activeIdx < 10 ? String.valueOf(activeIdx) : "99");
        segCur.setColor(ui.green);
        slotRow.addView(segCur, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mTeleBox.addView(slotRow);
        mTeleBox.addView(ui.mono("SLOTS " + ringSize + "/" + total + " IN RING // 轮询队列", 9.5f, ui.accent, true),
                lpMatchWrap(0, dp(6)));

        if (total > 0) {
            int cols = 2;
            int rows = (total + 1) / 2;
            final HexFieldView hex = ui.hexField(cols, rows);
            final List<String> display = new ArrayList<>(mSelectedRing);
            for (String aid : mAllDoorCards.keySet()) {
                if (!display.contains(aid)) display.add(aid);
            }
            for (int i = 0; i < display.size(); i++) {
                String aid = display.get(i);
                String name = mAllDoorCards.get(aid);
                String label = (name != null && !name.isEmpty()) ? name : aid;
                if (label.length() > 5) label = label.substring(0, 5);
                int st = HexFieldView.STATE_OFF;
                if (aid.equals(mActiveAidLatest)) {
                    st = HexFieldView.STATE_NOMINAL;
                    hex.setSelected(i);
                } else if (mSelectedRing.contains(aid)) {
                    st = HexFieldView.STATE_DIM;
                }
                hex.setCellLabel(i, label);
                hex.setCellState(i, st);
            }
            hex.setOnCellTap(idx -> {
                if (idx < 0 || idx >= display.size()) return;
                String aid = display.get(idx);
                if (aid.equals(mActiveAidLatest)) {
                    sendTsmControl(MainHook.ACTION_MANUAL_TOGGLE, null);
                    Toast.makeText(this, "已请求切换下一张卡", Toast.LENGTH_SHORT).show();
                } else {
                    if (mSelectedRing.contains(aid)) {
                        mSelectedRing.remove(aid);
                    } else {
                        mSelectedRing.add(aid);
                    }
                    renderDoorCardList();
                    refreshTelemetry();
                }
            });
            mTeleBox.addView(hex, lpMatchWrap(0, dp(8)));
        } else {
            mTeleBox.addView(makeText("未读取到门禁卡，六角矩阵待命", 11, ui.muted, false), lpMatchWrap(0, dp(8)));
        }

        mTeleBox.addView(ui.mono("POLL COOLDOWN // 冷却刻度", 9.5f, ui.muted, true), lpMatchWrap(0, dp(4)));
        SegmentedMeterView coolMeter = ui.segmentedMeter(
                10, Math.min(1f, mCooldownMsLatest / 2000f), "COOLDOWN " + mCooldownMsLatest + "ms");
        mTeleBox.addView(coolMeter, lpMatchWrap(0, dp(8)));
        SegmentedMeterView settleMeter = ui.segmentedMeter(
                8, Math.min(1f, mSettleMsLatest / 400f), "SETTLE " + mSettleMsLatest + "ms");
        mTeleBox.addView(settleMeter, lpMatchWrap(0, dp(8)));

        SectorTableView table = ui.sectorTable("CARD", "AID", "STATE");
        List<String> order = new ArrayList<>(mSelectedRing);
        for (String aid : mAllDoorCards.keySet()) {
            if (!order.contains(aid)) order.add(aid);
        }
        for (String aid : order) {
            String name = mAllDoorCards.get(aid);
            String tail = aid.length() > 6 ? aid.substring(aid.length() - 6) : aid;
            int color = aid.equals(mActiveAidLatest)
                    ? ui.green : mSelectedRing.contains(aid) ? ui.yellow : ui.muted;
            String state = aid.equals(mActiveAidLatest)
                    ? "ACTIVE" : mSelectedRing.contains(aid) ? "RING" : "IDLE";
            table.addRow(color, (name != null) ? name : aid, ".." + tail, state);
        }
        mTeleBox.addView(table, lpMatchWrap(0, dp(8)));
    }

    private void saveConfig() {
        if (mSelectedRing.size() < 2) {
            Toast.makeText(this, "请至少选择 2 张门禁卡加入轮询队列", Toast.LENGTH_LONG).show();
            return;
        }
        int settleMs = parseInt(mSettleInput.getText().toString(), MainHook.DEFAULT_SETTLE_MS);
        int cooldownMs = parseInt(mCooldownInput.getText().toString(), MainHook.DEFAULT_COOLDOWN_MS);

        Bundle extras = new Bundle();
        extras.putBoolean(MainHook.KEY_ENABLED, mEnableSwitch.isChecked());
        extras.putStringArrayList(MainHook.KEY_RING_AIDS, new ArrayList<>(mSelectedRing));
        extras.putInt(MainHook.KEY_SETTLE_MS, settleMs);
        extras.putInt(MainHook.KEY_COOLDOWN_MS, cooldownMs);
        extras.putBoolean(MainHook.KEY_VIBRATE, mVibrateSwitch.isChecked());
        final String nonce = sendTsmControl(MainHook.ACTION_UPDATE_CONFIG, extras);
        mPendingSaveNonce = nonce;
        Toast.makeText(this, "已发送配置，等待小米智能卡确认…", Toast.LENGTH_SHORT).show();
        if (mConnBadge != null) {
            mConnBadge.postDelayed(() -> {
                if (nonce.equals(mPendingSaveNonce)) {
                    mPendingSaveNonce = "";
                    Toast.makeText(ConfigActivity.this,
                            "小米智能卡暂未响应（请确认已在 Vector 勾选作用域并点重启作用域应用）",
                            Toast.LENGTH_LONG).show();
                }
            }, 2500L);
        }
    }

    private EditText addNumField(LinearLayout parent, String label, String def, boolean rightGap) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(makeText(label, 11, ui.muted, false), lpMatchWrap(0, dp(4)));
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(def);
        et.setTextColor(ui.text);
        et.setTextSize(14);
        et.setSingleLine(true);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        et.setBackground(rounded(ui.surface, 0, 10));
        col.addView(et);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) lp.rightMargin = dp(8);
        parent.addView(col, lp);
        return et;
    }

    private LinearLayout makeCard() {
        LinearLayout card = ui.card();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        return card;
    }

    private TextView makeText(String text, float sp, int color, boolean bold) {
        return ui.text(text, sp, color, bold);
    }

    private Drawable rounded(int fill, int stroke, int radiusDp) {
        return ui.rounded(fill, stroke, radiusDp);
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private LinearLayout.LayoutParams lpMatchWrap(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
