package com.leam.swucheckin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** 开机、应用更新或系统时间/时区变化后，重新安排 23:00 提醒。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context ctx = context.getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(MainActivity.PREF_REMIND, true)) {
            ReminderScheduler.scheduleNext(ctx);
        }
    }
}
