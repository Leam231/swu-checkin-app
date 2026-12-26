package com.leam.swucheckin;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 每天 23:00 被闹钟唤起：读取最新状态，发一条“今天是否打卡成功”的本地通知，并安排下一天。 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String ACTION_REMIND = "com.leam.swucheckin.action.REMIND";
    public static final String CHANNEL_ID = "checkin_result";
    private static final int NOTIFY_ID = 1002;
    private static final TimeZone BJ = TimeZone.getTimeZone("GMT+8");

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context ctx = context.getApplicationContext();
        final PendingResult pending = goAsync();
        Thread t = new Thread(() -> {
            try {
                SharedPreferences prefs = ctx.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
                if (!prefs.getBoolean(MainActivity.PREF_REMIND, true)) return;

                String url = prefs.getString("url", StatusUtil.DEFAULT_URL);
                String preferred = prefs.getString("account", "");
                String title;
                String body;
                try {
                    JSONObject root = StatusUtil.fetch(url);
                    StatusUtil.Acc acc = StatusUtil.pickAccount(root, preferred);
                    if (acc == null) {
                        title = "23:00 查寝结果：暂无数据";
                        body = "状态仓库还没有账号记录";
                    } else {
                        JSONObject o = acc.obj;
                        SimpleDateFormat dayF = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                        dayF.setTimeZone(BJ);
                        String today = dayF.format(new Date());
                        boolean sameDay = today.equals(o.optString("date", ""));
                        int code = o.optInt("status", -1);
                        boolean done = o.optBoolean("done", false) || StatusUtil.isDone(code);
                        String label = StatusUtil.statusLabel(code);
                        if (sameDay && done) {
                            title = "23:00 查寝结果：已成功";
                            body = acc.name + " · " + label;
                        } else if (sameDay) {
                            title = "23:00 查寝结果：未成功";
                            body = acc.name + " · " + label + "，今天还没签到成功";
                        } else {
                            title = "23:00 查寝结果：未查到今日记录";
                            body = acc.name + " · 今天还没有签到记录";
                        }
                    }
                } catch (Exception e) {
                    title = "23:00 查寝结果：读取失败";
                    body = "网络异常或数据读取失败，请打开 App 查看";
                }
                send(ctx, title, body);
            } finally {
                if (ctx.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                        .getBoolean(MainActivity.PREF_REMIND, true)) {
                    ReminderScheduler.scheduleNext(ctx);
                }
                pending.finish();
            }
        }, "swu-reminder");
        t.start();
    }

    private void send(Context ctx, String title, String body) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "查寝结果提醒", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("每天 23:00 通知今天是否打卡成功");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        nm.notify(NOTIFY_ID, n);
    }
}
