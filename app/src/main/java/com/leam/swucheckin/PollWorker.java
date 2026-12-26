package com.leam.swucheckin;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * 旧版本的 15 分钟轮询通知，已停用。
 * 保留空实现用于取消旧版本遗留在 WorkManager 里的任务（MainActivity 启动时会 cancelUniqueWork）。
 */
public class PollWorker extends Worker {

    public PollWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        return Result.success();
    }
}
