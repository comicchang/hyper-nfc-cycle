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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ooxxcc.evaui.EvaUi;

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
    private EditText mRemoveConfirmInput;
    private EditText mCooldownInput;
    private TextView mLogView;

    private final Map<String, String> mAllDoorCards = new LinkedHashMap<>();
    private final List<String> mSelectedRing = new ArrayList<>();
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
        outer.addView(ui.hazardBar(5));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(ui.bg);
        page.setPadding(dp(14), dp(12), dp(14), dp(28));
        ui.resetSectionCounter();

        if (ui.isEva()) {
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
            TextView sub = ui.mono("NERV ACCESS RING // 仅限门禁卡 · 贴靠锁定 · 拿开换卡", 10f, ui.muted, false);
            sub.setPadding(0, dp(2), 0, 0);
            titleBox.addView(sub);
            header.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            page.addView(header, lpMatchWrap(0, dp(10)));
            page.addView(ui.headerRule(), lpMatchWrap(0, dp(10)));
        } else {
            LinearLayout topBar = new LinearLayout(this);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.addView(makeText("NFC 门禁卡轮询", 22, ui.text, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView restartPill = ui.chip("重启生效", ui.accentSoft, ui.accent, ui.accent);
            restartPill.setOnClickListener(v -> HyperUi.restartScopedApps(this, restartPill, null, () -> {
                if (mConnBadge != null) {
                    mConnBadge.postDelayed(this::queryCards, 1500L);
                }
            }));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.rightMargin = dp(6);
            topBar.addView(restartPill, rlp);

            mConnBadge = ui.chip("同步中", ui.surface, ui.muted, ui.border);
            topBar.addView(mConnBadge);
            page.addView(topBar, lpMatchWrap(dp(4), dp(4)));

            page.addView(makeText("仅限门禁卡，接触读卡器时持续锁定当前卡，显式拿开确认离场后再切下一张", 12.5f, ui.muted, false),
                    lpMatchWrap(0, dp(12)));
        }

        // 当前状态 + 3 步引导
        LinearLayout statusCard = ui.card(ui.accent);
        statusCard.setPadding(dp(14), dp(12), dp(12), dp(12));
        statusCard.addView(ui.mono(ui.pick("ACTIVE CARD // CURRENT SLOT", "当前激活门禁卡"), ui.isEva() ? 9.5f : 12f, ui.accent, true));
        mActiveCardView = makeText("正在读取小米智能卡门禁列表…", 16, ui.text, true);
        mActiveCardView.setPadding(0, dp(4), 0, dp(4));
        statusCard.addView(mActiveCardView);
        mStatusSubView = makeText("请确认已在 Vector 勾选「NFC 服务」和「小米智能卡」作用域", 11.5f, ui.muted, false);
        statusCard.addView(mStatusSubView, lpMatchWrap(0, dp(8)));
        TextView guide = makeText(
                "3 步上手：1. Vector 勾选 NFC 服务 + 小米智能卡并重启  2. 点选 2 张以上门禁卡并用 ↑/↓ 排顺序  3. 贴着读卡器始终稳读当前卡，显式拿开约 0.8 秒轻震切卡后再放回刷下一张。",
                11, ui.muted, false);
        guide.setPadding(dp(10), dp(8), dp(10), dp(8));
        guide.setBackground(ui.chamfer(ui.surface, ui.border, 4));
        statusCard.addView(guide);
        page.addView(statusCard, lpMatchWrap(0, dp(4)));

        // 分组：轮询开关
        page.addView(ui.sectionHeader("基础开关", "SWITCH"));
        LinearLayout swCard = ui.card();
        mEnableSwitch = new Switch(this);
        mEnableSwitch.setChecked(true);
        swCard.addView(ui.switchRow("CYC", ui.accent,
                "启用显式离场自动切卡",
                "接触读卡器期间始终锁定当前卡，显式拿开确认离场后切到下一张门禁卡", mEnableSwitch));
        swCard.addView(ui.divider());

        mVibrateSwitch = new Switch(this);
        mVibrateSwitch.setChecked(true);
        swCard.addView(ui.switchRow("VIB", ui.green,
                "离场切卡轻震提示",
                "拿开确认切到下一张卡时轻震一下，提示已备好可再次放回刷卡", mVibrateSwitch));
        page.addView(swCard, lpMatchWrap(0, dp(4)));

        // 分组：门禁轮询队列
        page.addView(ui.sectionHeader("门禁轮询队列", "DOOR.RING"));
        LinearLayout cfgCard = makeCard();
        mRingPreview = ui.mono(ui.pick("RING // 请至少点选 2 张门禁卡", "请至少点选 2 张门禁卡加入轮询"), 12f, ui.accent, true);
        mRingPreview.setPadding(dp(10), dp(8), dp(10), dp(8));
        mRingPreview.setBackground(ui.chamfer(ui.accentSoft, ui.accent, 4));
        cfgCard.addView(mRingPreview, lpMatchWrap(0, dp(10)));

        mCardListBox = new LinearLayout(this);
        mCardListBox.setOrientation(LinearLayout.VERTICAL);
        cfgCard.addView(mCardListBox, lpMatchWrap(0, dp(12)));

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        mRemoveConfirmInput = addNumField(timeRow, "离场确认 (ms，默认 650)", String.valueOf(MainHook.DEFAULT_REMOVE_CONFIRM_MS), true);
        mCooldownInput = addNumField(timeRow, "切卡冷却 (ms，默认 900)", String.valueOf(MainHook.DEFAULT_COOLDOWN_MS), false);
        cfgCard.addView(timeRow, lpMatchWrap(0, dp(14)));

        TextView saveBtn = ui.primaryButton(ui.pick("COMMIT // 保存并立即生效", "保存并立即生效"));
        saveBtn.setOnClickListener(v -> saveConfig());
        cfgCard.addView(saveBtn, lpMatchWrap(0, dp(8)));

        LinearLayout opRow = new LinearLayout(this);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView testBtn = ui.secondaryButton(ui.pick("STEP NEXT // 测试", "测试切下一张"));
        testBtn.setOnClickListener(v -> sendTsmControl(MainHook.ACTION_MANUAL_TOGGLE, null));
        LinearLayout.LayoutParams op1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        op1.rightMargin = dp(6);
        opRow.addView(testBtn, op1);

        TextView refreshBtn = ui.secondaryButton(ui.pick("SYNC // 刷新列表", "刷新门禁卡列表"));
        refreshBtn.setOnClickListener(v -> {
            mFormHydrated = false;
            queryCards();
        });
        LinearLayout.LayoutParams op2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        op2.leftMargin = dp(6);
        opRow.addView(refreshBtn, op2);
        cfgCard.addView(opRow, lpMatchWrap(0, dp(8)));

        TextView restartScopeBtn = ui.secondaryButton(ui.pick("REBOOT // 重启 NFC + 小米智能卡", "重启 NFC 与小米智能卡"));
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
        TextView clearBtn = ui.chip(ui.pick("CLEAR", "清空"), ui.redSoft, ui.red, ui.red);
        clearBtn.setOnClickListener(v -> sendTsmControl(MainHook.ACTION_CLEAR_LOGS, null));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        clp.topMargin = dp(8);
        logSecRow.addView(clearBtn, clp);
        page.addView(logSecRow);

        LinearLayout logCard = makeCard();
        mLogView = ui.mono(ui.pick("// 等待读取…", "等待读取日志…"), 11f, ui.muted, false);
        mLogView.setPadding(dp(10), dp(10), dp(10), dp(10));
        mLogView.setBackground(ui.chamfer(ui.surface, ui.border, 4));
        logCard.addView(mLogView);
        page.addView(logCard);

        // 界面风格（标准界面 ↔ EVA 主题切换）
        ui.addAppearanceSection(this, page);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        ui.applyEdgeToEdge(outer, scroll, false);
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
        int removeConfirmMs = intent.getIntExtra(MainHook.KEY_REMOVE_CONFIRM_MS, MainHook.DEFAULT_REMOVE_CONFIRM_MS);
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
            mRemoveConfirmInput.setText(String.valueOf(removeConfirmMs));
            mCooldownInput.setText(String.valueOf(cooldownMs));
            mFormHydrated = true;
        }
        if (recentLogs != null) {
            mLogView.setText(recentLogs);
        }

        renderDoorCardList();

        String curAid = !TextUtils.isEmpty(activeAid) ? activeAid : defaultAid;
        String curName = formatCardTitle(curAid);
        mConnBadge.setText(enabled ? ui.pick("● ONLINE", "已连接") : ui.pick("○ PAUSED", "已暂停"));
        mConnBadge.setTextColor(enabled ? ui.green : ui.muted);
        mConnBadge.setBackground(ui.rounded(enabled ? ui.greenSoft : ui.surface, enabled ? ui.green : ui.border, 999));
        mActiveCardView.setText(TextUtils.isEmpty(curName) ? "当前非门禁卡（不触发轮询）" : curName);
        mStatusSubView.setText("已读取 " + mAllDoorCards.size() + " 张门禁卡 · 已加入队列 "
                + mSelectedRing.size() + " 张 · " + (enabled ? ("离场 " + (removeConfirmMs + 150) + "ms 后切卡") : "自动切卡已暂停"));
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

    private void saveConfig() {
        if (mSelectedRing.size() < 2) {
            Toast.makeText(this, "请至少选择 2 张门禁卡加入轮询队列", Toast.LENGTH_LONG).show();
            return;
        }
        int removeConfirmMs = CardRingRouter.clampRemoveConfirmMs(
                parseInt(mRemoveConfirmInput.getText().toString(), MainHook.DEFAULT_REMOVE_CONFIRM_MS));
        int cooldownMs = CardRingRouter.clampCooldownMs(
                parseInt(mCooldownInput.getText().toString(), MainHook.DEFAULT_COOLDOWN_MS));

        Bundle extras = new Bundle();
        extras.putBoolean(MainHook.KEY_ENABLED, mEnableSwitch.isChecked());
        extras.putStringArrayList(MainHook.KEY_RING_AIDS, new ArrayList<>(mSelectedRing));
        extras.putInt(MainHook.KEY_REMOVE_CONFIRM_MS, removeConfirmMs);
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
