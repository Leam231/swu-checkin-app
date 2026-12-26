package com.leam.swucheckin;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.work.WorkManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 西大查寝：手机端状态看板（前台 30 秒刷新 + 每天 23:00 本地结果通知，可在界面开关）。 */
public class MainActivity extends Activity {

    public static final String PREFS = "app";
    public static final String PREF_REMIND = "remind";

    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 30000);
        }
    };

    private TextView tvStatus, tvMsg, tvIcon, tvPublished, tvDone, tvLast, tvAttempts;
    private LinearLayout historyBox;
    private SwitchView switchRemind;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setContentView(buildUi());
        if (prefs.getBoolean(PREF_REMIND, true)) {
            askNotificationPermission();
            ReminderScheduler.scheduleNext(this);
        }
        cancelLegacyWork();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        ticker.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(ticker);
        io.shutdown();
    }

    // ---------------------------------------------------------------- UI

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private GradientDrawable roundBg(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable strokeBg(int fill, int stroke, int radiusDp) {
        GradientDrawable g = roundBg(fill, radiusDp);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams margin(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(top), 0, dp(bottom));
        return lp;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundBg(Color.WHITE, 16));
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setElevation(dp(1));
        return c;
    }

    /** 给按钮加上按压缩放、水波纹和轻微振动反馈。 */
    private void pressFeedback(View v, int rippleColor, int radiusDp) {
        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundBg(0xFFFFFFFF, radiusDp));
        v.setForeground(ripple);
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().cancel();
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    break;
            }
            return false;
        });
    }

    private TextView addTile(LinearLayout row, String key, int weight) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(roundBg(0xFFF5F7FB, 12));
        tile.setPadding(dp(12), dp(10), dp(12), dp(10));
        tile.addView(text(key, 12, 0xFF6B7280, false));
        TextView v = text("—", 15, 0xFF111827, true);
        tile.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        lp.setMargins(0, 0, dp(8), 0);
        row.addView(tile, lp);
        return v;
    }

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF3F6FB);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, dp(28));
        sv.addView(root);

        // 顶部标题
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = text("SWU", 13, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(roundBg(0xFF2563EB, 12));
        header.addView(logo, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(12), 0, 0, 0);
        ht.addView(text("西南大学查寝打卡", 20, 0xFF111827, true));
        ht.addView(text("手机状态看板 · 每 30 秒刷新", 12, 0xFF6B7280, false));
        header.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView gear = text("设置", 13, 0xFF2563EB, true);
        gear.setPadding(dp(10), dp(8), dp(10), dp(8));
        gear.setBackground(roundBg(0x00FFFFFF, 8));
        gear.setOnClickListener(v -> showSettings());
        pressFeedback(gear, 0x1F2563EB, 8);
        header.addView(gear);
        root.addView(header);

        // 主状态卡
        LinearLayout hero = card();
        LinearLayout hr = new LinearLayout(this);
        hr.setOrientation(LinearLayout.HORIZONTAL);
        hr.setGravity(Gravity.CENTER_VERTICAL);

        tvIcon = text("…", 22, 0xFF6B7280, true);
        tvIcon.setGravity(Gravity.CENTER);
        tvIcon.setBackground(roundBg(0xFFEEF2FF, 24));
        hr.addView(tvIcon, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout htx = new LinearLayout(this);
        htx.setOrientation(LinearLayout.VERTICAL);
        htx.setPadding(dp(12), 0, 0, 0);
        tvStatus = text("加载中", 22, 0xFF111827, true);
        tvMsg = text("正在读取状态数据…", 13, 0xFF6B7280, false);
        htx.addView(tvStatus);
        htx.addView(tvMsg);
        hr.addView(htx);
        hero.addView(hr);
        root.addView(hero, margin(12, 0));

        // 状态格子
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        tvPublished = addTile(row1, "任务发布", 1);
        tvDone = addTile(row1, "今日完成", 1);
        root.addView(row1, margin(12, 0));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        tvLast = addTile(row2, "最近检查", 1);
        tvAttempts = addTile(row2, "今日尝试次数", 1);
        root.addView(row2, margin(8, 0));

        // 23:00 打卡结果提醒开关（iOS 风格滑动开关）
        LinearLayout remindCard = card();
        LinearLayout remindRow = new LinearLayout(this);
        remindRow.setOrientation(LinearLayout.HORIZONTAL);
        remindRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout remindText = new LinearLayout(this);
        remindText.setOrientation(LinearLayout.VERTICAL);
        remindText.addView(text("23:00 打卡结果提醒", 15, 0xFF111827, true));
        remindText.addView(text("晚上 11 点通知今天是否签到成功", 12, 0xFF6B7280, false));
        remindRow.addView(remindText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        switchRemind = new SwitchView(this);
        switchRemind.setContentDescription("23:00 打卡结果提醒");
        switchRemind.setChecked(prefs.getBoolean(PREF_REMIND, true));
        switchRemind.setOnChangeListener(checked -> {
            prefs.edit().putBoolean(PREF_REMIND, checked).apply();
            if (checked) {
                askNotificationPermission();
                ReminderScheduler.scheduleNext(this);
            } else {
                ReminderScheduler.cancel(this);
            }
        });
        remindRow.addView(switchRemind);

        remindCard.addView(remindRow);
        root.addView(remindCard, margin(12, 0));

        // 按钮
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        Button open = new Button(this);
        open.setText("打开手机看板");
        open.setAllCaps(false);
        open.setTextColor(Color.WHITE);
        open.setTextSize(14);
        open.setBackground(roundBg(0xFF2563EB, 12));
        open.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(StatusUtil.DASHBOARD_URL))));
        pressFeedback(open, 0x4DFFFFFF, 12);

        Button refresh = new Button(this);
        refresh.setText("刷新状态");
        refresh.setAllCaps(false);
        refresh.setTextColor(0xFF111827);
        refresh.setTextSize(14);
        refresh.setBackground(strokeBg(Color.WHITE, 0xFFE5E7EB, 12));
        refresh.setOnClickListener(v -> refresh());
        pressFeedback(refresh, 0x1F111827, 12);

        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b1.setMargins(0, 0, dp(8), 0);
        btns.addView(open, b1);
        btns.addView(refresh, new LinearLayout.LayoutParams(0, dp(46), 1f));
        root.addView(btns, margin(12, 0));

        // 历史记录
        LinearLayout hist = card();
        LinearLayout hhead = new LinearLayout(this);
        hhead.setOrientation(LinearLayout.HORIZONTAL);
        hhead.setGravity(Gravity.CENTER_VERTICAL);
        hhead.addView(text("运行记录", 14, 0xFF374151, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hhead.addView(text("最近 10 条", 12, 0xFF9CA3AF, false));
        hist.addView(hhead);

        historyBox = new LinearLayout(this);
        historyBox.setOrientation(LinearLayout.VERTICAL);
        hist.addView(historyBox, margin(6, 0));
        root.addView(hist, margin(12, 0));

        TextView foot = text("数据源：GitHub 公共仓库 swu-checkin-status/status.json\n每 30 秒自动刷新 · 只展示脱敏信息", 11, 0xFF9CA3AF, false);
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, margin(14, 0));

        return sv;
    }

    // ------------------------------------------------------------ refresh

    private void refresh() {
        String url = prefs.getString("url", StatusUtil.DEFAULT_URL);
        String preferred = prefs.getString("account", "");
        io.execute(() -> {
            try {
                JSONObject root = StatusUtil.fetch(url);
                StatusUtil.Acc acc = StatusUtil.pickAccount(root, preferred);
                runOnUiThread(() -> {
                    if (!isDestroyed()) render(acc);
                });
            } catch (Exception e) {
                String m = e.getMessage();
                runOnUiThread(() -> {
                    if (!isDestroyed()) showError(m);
                });
            }
        });
    }

    private void showError(String msg) {
        tvMsg.setTextColor(0xFFDC2626);
        tvMsg.setText("刷新失败：" + (msg == null ? "网络错误" : msg));
    }

    private void render(StatusUtil.Acc acc) {
        if (acc == null) {
            tvStatus.setText("暂无数据");
            tvStatus.setTextColor(0xFF6B7280);
            tvMsg.setTextColor(0xFF6B7280);
            tvMsg.setText("状态仓库还没有账号记录");
            tvIcon.setText("…");
            tvIcon.setTextColor(0xFF6B7280);
            tvIcon.setBackground(roundBg(0xFFE5E7EB, 24));
            historyBox.removeAllViews();
            historyBox.addView(text("暂无记录", 13, 0xFF9CA3AF, false));
            return;
        }
        JSONObject o = acc.obj;
        int code = o.optInt("status", -1);
        boolean done = o.optBoolean("done", false);

        tvStatus.setText(StatusUtil.statusLabel(code));
        tvStatus.setTextColor(StatusUtil.statusColor(code));
        tvMsg.setTextColor(0xFF6B7280);
        tvMsg.setText(o.optString("message", ""));

        tvIcon.setText(StatusUtil.statusGlyph(code));
        tvIcon.setTextColor(StatusUtil.statusColor(code));
        tvIcon.setBackground(roundBg(StatusUtil.statusSoft(code), 24));

        tvPublished.setText(o.optBoolean("published", false) ? "已发布" : "未发布");
        tvDone.setText(done || StatusUtil.isDone(code) ? "是" : "否");

        String last = o.optString("last_check", "—");
        tvLast.setText(TextUtils.isEmpty(last) ? "—" : last);
        tvAttempts.setText(o.optInt("attempts_today", 0) + " 次");

        historyBox.removeAllViews();
        JSONArray h = o.optJSONArray("history");
        int total = h == null ? 0 : h.length();
        if (total == 0) {
            historyBox.addView(text("暂无记录", 13, 0xFF9CA3AF, false));
        } else {
            int shown = 0;
            for (int i = total - 1; i >= 0 && shown < 10; i--, shown++) {
                JSONObject it = h.optJSONObject(i);
                if (it == null) continue;
                int sc = it.optInt("status", -1);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(8), 0, dp(8));

                TextView badge = text(StatusUtil.statusLabel(sc), 12, StatusUtil.statusColor(sc), true);
                badge.setPadding(dp(8), dp(3), dp(8), dp(3));
                badge.setBackground(roundBg(StatusUtil.statusSoft(sc), 8));
                row.addView(badge);

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(10), 0, 0, 0);
                col.addView(text(it.optString("message", ""), 14, 0xFF111827, true));
                col.addView(text(it.optString("time", it.optString("date", "")), 12, 0xFF6B7280, false));
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                historyBox.addView(row);
            }
        }
    }

    // ------------------------------------------------------------ settings

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        box.setPadding(p, dp(8), p, dp(4));

        TextView l1 = text("数据源 URL（仅 https）", 12, 0xFF6B7280, false);
        l1.setPadding(0, dp(8), 0, 0);
        box.addView(l1);
        EditText urlEd = new EditText(this);
        urlEd.setSingleLine(true);
        urlEd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlEd.setText(prefs.getString("url", StatusUtil.DEFAULT_URL));
        box.addView(urlEd);

        TextView l2 = text("账号名（留空 = 第一个账号）", 12, 0xFF6B7280, false);
        l2.setPadding(0, dp(8), 0, 0);
        box.addView(l2);
        EditText accEd = new EditText(this);
        accEd.setSingleLine(true);
        accEd.setText(prefs.getString("account", ""));
        box.addView(accEd);

        box.addView(text("23:00 打卡结果提醒可在主界面右侧开关中开启或关闭", 12, 0xFF6B7280, false));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("设置")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String url = urlEd.getText().toString().trim();
                    if (url.isEmpty()) url = StatusUtil.DEFAULT_URL;
                    prefs.edit()
                            .putString("url", url)
                            .putString("account", accEd.getText().toString().trim())
                            .apply();
                    refresh();
                })
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (save != null) pressFeedback(save, 0x1F111827, 8);
            if (cancel != null) pressFeedback(cancel, 0x1F111827, 8);
        });
        dialog.show();
    }

    // ------------------------------------------------------------ system

    private void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
    }

    private void cancelLegacyWork() {
        try {
            WorkManager.getInstance(this).cancelUniqueWork("poll-status");
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100
                && (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, "未授予通知权限，23:00 提醒将无法显示", Toast.LENGTH_LONG).show();
        }
    }
}
