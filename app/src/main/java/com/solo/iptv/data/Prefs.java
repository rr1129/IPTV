package com.solo.iptv.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.solo.iptv.model.Channel;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 轻量设置 + 收藏 + 上次播放记录。
 */
public class Prefs {

    private static final String FILE = "prefs";
    private static final String DEFAULT_UA = "VLC/3.0.18 LibVLC/3.0.18";

    private static Prefs sInstance;

    private final SharedPreferences sp;

    private Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static synchronized Prefs get(Context context) {
        if (sInstance == null) {
            sInstance = new Prefs(context);
        }
        return sInstance;
    }

    public String getUa() {
        String ua = sp.getString("ua", DEFAULT_UA);
        return ua == null || ua.trim().isEmpty() ? DEFAULT_UA : ua.trim();
    }

    public void setUa(String ua) {
        sp.edit().putString("ua", ua == null ? "" : ua.trim()).apply();
    }

    public boolean isAutoplayLast() {
        return sp.getBoolean("autoplay_start", true);
    }

    public void setAutoplayLast(boolean v) {
        sp.edit().putBoolean("autoplay_start", v).apply();
    }

    public boolean isBootAutostart() {
        return sp.getBoolean("boot_autostart", false);
    }

    public void setBootAutostart(boolean v) {
        sp.edit().putBoolean("boot_autostart", v).apply();
    }

    public boolean isAutoNext() {
        return sp.getBoolean("auto_next", true);
    }

    public void setAutoNext(boolean v) {
        sp.edit().putBoolean("auto_next", v).apply();
    }

    public int getAspect() {
        return sp.getInt("aspect", 0);
    }

    public void setAspect(int mode) {
        sp.edit().putInt("aspect", mode).apply();
    }

    public Set<String> favorites(String sourceId) {
        return new HashSet<>(sp.getStringSet("fav_" + sourceId, Collections.<String>emptySet()));
    }

    public boolean isFavorite(String sourceId, String channelName) {
        return favorites(sourceId).contains(channelName);
    }

    /**
     * @return true 表示本次为“收藏”，false 表示“取消收藏”
     */
    public boolean toggleFavorite(String sourceId, String channelName) {
        Set<String> set = favorites(sourceId);
        boolean added;
        if (set.contains(channelName)) {
            set.remove(channelName);
            added = false;
        } else {
            set.add(channelName);
            added = true;
        }
        sp.edit().putStringSet("fav_" + sourceId, new HashSet<>(set)).apply();
        return added;
    }

    public void saveLast(String sourceId, Channel channel) {
        if (channel == null) {
            return;
        }
        JSONObject o = new JSONObject();
        try {
            o.put("name", channel.getName());
            o.put("url", channel.getUrl());
            o.put("group", channel.getGroup());
        } catch (JSONException ignored) {
        }
        sp.edit().putString("last_" + sourceId, o.toString()).apply();
    }

    /**
     * @return {name, url, group} 或 null
     */
    public String[] getLast(String sourceId) {
        String json = sp.getString("last_" + sourceId, null);
        if (json == null) {
            return null;
        }
        try {
            JSONObject o = new JSONObject(json);
            return new String[]{o.optString("name"), o.optString("url"), o.optString("group")};
        } catch (JSONException e) {
            return null;
        }
    }
}
