# 西大查寝 App（Android）

西南大学查寝打卡的**手机状态看板**：读取 `Leam231/swu-checkin-status` 仓库的 `status.json`，在手机上显示当前签到状态、今日尝试次数和最近 10 条运行记录；每天 23:00 检查当天结果并发送本地通知。

> 签到本身仍由 GitHub Actions（`Leam231/swu-checkin`）完成，本 App 只负责查看状态和本地提醒，不在手机端登录校园账号。

## 功能

- 状态卡片：任务未发布 / 签到成功 / 已签到 / 登录失败 / 网络异常 / 请假 / 无法反推宿舍
- 今日统计：是否发布、是否完成、最近检查时间、今日尝试次数
- 23:00 打卡结果提醒：主界面 iOS 风格滑动开关，可开启或关闭；开启后每天 23:00 检查当天状态，成功或未成功都会发本地通知（Android 13+ 需允许通知）
- 运行记录：最近 10 条
- 前台每 30 秒自动刷新，可手动刷新
- 按钮反馈：所有按键带水波纹、按压缩放和轻微振动；滑动开关按住时圆点缩小，切换时有回弹和振动反馈
- 设置：数据源 URL（仅 https）、账号名（多账号时选一个）

## 界面预览

![App 界面预览](docs/app-preview.png)

## 下载安装

到本仓库的 [Releases](../../releases) 下载 `app-debug.apk`，传到手机安装（需要允许「安装未知应用」）。

也可以从 Actions 的 `Build APK` 产物里下载。

## 构建

本地需要 JDK 17 + Android SDK 34 + Gradle 8.7：

```bash
gradle :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

推送到 `main` 或手动触发 `Build APK` workflow 也会自动构建并上传 APK 产物。

## 说明

- 数据只读公共 `status.json`，不包含账号密码，只展示脱敏信息
- 23:00 提醒使用系统闹钟（非精确时由系统延后，部分机型重启或升级后会丢失，App 启动时会自动重排）
- 打开 App 时是实时刷新
- 本应用不包含签名发布流程，Debug APK 适合自用安装
