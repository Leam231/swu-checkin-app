package com.leam.swucheckin;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/** 状态数据的读取与状态码映射，前台界面和后台轮询共用。 */
public final class StatusUtil {

    public static final String DEFAULT_URL = "https://leam231.github.io/swu-checkin-status/status.json";
    public static final String DASHBOARD_URL = "https://leam231.github.io/swu-checkin-status/";

    private StatusUtil() {}

    public static class Acc {
        public String name;
        public JSONObject obj;
    }

    public static JSONObject fetch(String url) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "swu-checkin-app/1.0");
        c.setRequestProperty("Accept", "application/json");
        c.setInstanceFollowRedirects(true);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            c.disconnect();
        }
    }

    public static Acc pickAccount(JSONObject root, String preferred) {
        JSONObject accounts = root == null ? null : root.optJSONObject("accounts");
        if (accounts == null) return null;
        JSONObject obj = null;
        String name = null;
        if (preferred != null && !preferred.isEmpty()) {
            obj = accounts.optJSONObject(preferred);
            if (obj != null) name = preferred;
        }
        if (obj == null) {
            Iterator<String> it = accounts.keys();
            if (it.hasNext()) {
                name = it.next();
                obj = accounts.optJSONObject(name);
            }
        }
        if (obj == null) return null;
        Acc a = new Acc();
        a.name = name;
        a.obj = obj;
        return a;
    }

    public static boolean isDone(int code) {
        return code == 1 || code == 2 || code == 5;
    }

    public static String statusLabel(int code) {
        switch (code) {
            case 0: return "任务未发布";
            case 1: return "签到成功";
            case 2: return "已签到";
            case 3: return "登录失败";
            case 4: return "网络异常";
            case 5: return "请假无需签到";
            case 6: return "无法反推宿舍";
            default: return "未知状态";
        }
    }

    public static String statusGlyph(int code) {
        switch (code) {
            case 1: case 2: case 5: return "✓";
            case 3: case 4: case 6: return "!";
            default: return "…";
        }
    }

    public static int statusColor(int code) {
        switch (code) {
            case 1: return 0xFF16A34A;
            case 2: return 0xFF2563EB;
            case 3: case 6: return 0xFFDC2626;
            case 4: return 0xFFD97706;
            case 5: return 0xFF0D9488;
            default: return 0xFF6B7280;
        }
    }

    public static int statusSoft(int code) {
        switch (code) {
            case 1: return 0xFFDCFCE7;
            case 2: return 0xFFDBEAFE;
            case 3: case 6: return 0xFFFEE2E2;
            case 4: return 0xFFFEF3C7;
            case 5: return 0xFFCCFBF1;
            default: return 0xFFE5E7EB;
        }
    }
}
