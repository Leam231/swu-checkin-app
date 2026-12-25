package com.leam.swucheckin;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** 西大查寝：手机端状态看板（前台 30 秒刷新 + 后台 WorkManager 通知）。 */
public class MainActivity extends Activity {

    public static final String PREFS = "app";
    private static final TimeZone BJ = TimeZone.getTimeZone("GMT+8");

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

    private TextView tvStatus, tvMsg, tvIcon, tvPublished, tvDone, tvLast, tvAttempts, tvRemind;
    private LinearLayout historyBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        setContentView(buildUi());
        askNotificationPermission();
        scheduleWork();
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

    private TextView addFullTile(LinearLayout parent, String key, int top) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(roundBg(0xFFF5F7FB, 12));
        tile.setPadding(dp(12), dp(10), dp(12), dp(10));
        tile.addView(text(key, 12, 0xFF6B7280, false));
        TextView v = text("—", 15, 0xFF111827, true);
        tile.addView(v);
        parent.addView(tile, margin(top, 0));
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
        gear.setPadding(dp(10), dp(8), dp(4), dp(8));
        gear.setOnClickListener(v -> showSettings());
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

        tvRemind = addFullTile(root, "23:00 邮件提醒", 8);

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

        Button refresh = new Button(this);
        refresh.setText("刷新状态");
        refresh.setAllCaps(false);
        refresh.setTextColor(0xFF111827);
        refresh.setTextSize(14);
        refresh.setBackground(strokeBg(Color.WHITE, 0xFFE5E7EB, 12));
        refresh.setOnClickListener(v -> refresh());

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

        SimpleDateFormat dayF = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        dayF.setTimeZone(BJ);
        String today = dayF.format(new Date());
        boolean sameDay = today.equals(o.optString("date", ""));
        boolean doneToday = sameDay && (done || StatusUtil.isDone(code));
        boolean sent = sameDay && today.equals(o.optString("reminder_sent", ""));
        int hour = Calendar.getInstance(BJ).get(Calendar.HOUR_OF_DAY);

        String remind;
        if (sent) remind = "已发送";
        else if (doneToday) remind = "无需发送";
        else if (!sameDay) remind = "—";
        else remind = hour >= 23 ? "待发送" : "23:00 检查";
        tvRemind.setText(remind);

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

        CheckBox notifyCb = new CheckBox(this);
        notifyCb.setText("后台通知（约 15 分钟检查一次最新状态）");
        notifyCb.setTextSize(13);
        notifyCb.setChecked(prefs.getBoolean("notify", true));
        notifyCb.setPadding(0, dp(10), 0, 0);
        box.addView(notifyCb);

        new AlertDialog.Builder(this)
                .setTitle("设置")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String url = urlEd.getText().toString().trim();
                    if (url.isEmpty()) url = StatusUtil.DEFAULT_URL;
                    prefs.edit()
                            .putString("url", url)
                            .putString("account", accEd.getText().toString().trim())
                            .putBoolean("notify", notifyCb.isChecked())
                            .apply();
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ------------------------------------------------------------ system

    private void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
    }

    private void scheduleWork() {
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(PollWorker.class, 15, TimeUnit.MINUTES)
                .setInitialDelay(1, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("poll-status", ExistingPeriodicWorkPolicy.KEEP, req);
    }
}
