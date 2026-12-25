package com.leam.swucheckin;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** 后台每 15 分钟左右拉一次 status.json，签到成功或失败时发本地通知。 */
public class PollWorker extends Worker {

    public static final String CHANNEL_ID = "checkin";
    private static final TimeZone BJ = TimeZone.getTimeZone("GMT+8");

    public PollWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context ctx = getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean("notify", true)) return Result.success();

        String url = prefs.getString("url", StatusUtil.DEFAULT_URL);
        String preferred = prefs.getString("account", "");
        try {
            JSONObject root = StatusUtil.fetch(url);
            StatusUtil.Acc acc = StatusUtil.pickAccount(root, preferred);
            if (acc == null) return Result.success();

            JSONObject o = acc.obj;
            SimpleDateFormat dayF = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            dayF.setTimeZone(BJ);
            String today = dayF.format(new Date());

            String date = o.optString("date", "");
            int code = o.optInt("status", -1);
            boolean done = o.optBoolean("done", false) || StatusUtil.isDone(code);
            boolean todayDone = today.equals(date) && done;
            boolean bad = today.equals(date) && (code == 3 || code == 4 || code == 6);
            if (!todayDone && !bad) return Result.success();

            int hour = Calendar.getInstance(BJ).get(Calendar.HOUR_OF_DAY);
            if (!todayDone && hour < 21) return Result.success();

            String key = todayDone ? "done:" + date : "bad:" + date;
            String last = prefs.getString("last_notified", "");
            if (key.equals(last)) return Result.success();

            String title = todayDone ? "查寝已成功" : "查寝还没成功";
            String text = todayDone
                    ? acc.name + " · " + StatusUtil.statusLabel(code)
                    : acc.name + " · " + StatusUtil.statusLabel(code) + "，今天还没签到成功";
            sendNotification(ctx, title, text);
            prefs.edit().putString("last_notified", key).apply();
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    private void sendNotification(Context ctx, String title, String text) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "查寝提醒", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("查寝签到结果通知");
            nm.createNotificationChannel(ch);
        }
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        nm.notify(1001, n);
    }
}
