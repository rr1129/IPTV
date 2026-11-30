package com.solo.iptv.data;

import android.content.Context;
import android.text.TextUtils;

import com.solo.iptv.model.Source;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 直播源持久化（SharedPreferences + JSON）。
 */
public class SourceStore {

    private static final String PREF = "source_store";
    private static final String KEY_LIST = "list";
    private static final String KEY_ACTIVE = "active";

    private static SourceStore sInstance;

    private final android.content.SharedPreferences sp;

    private SourceStore(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static synchronized SourceStore get(Context context) {
        if (sInstance == null) {
            sInstance = new SourceStore(context);
        }
        return sInstance;
    }

    public List<Source> list() {
        List<Source> out = new ArrayList<>();
        String json = sp.getString(KEY_LIST, "[]");
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                Source s = Source.fromJson(arr.optJSONObject(i));
                if (s != null && !TextUtils.isEmpty(s.getId())) {
                    out.add(s);
                }
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    private void persist(List<Source> list) {
        JSONArray arr = new JSONArray();
        for (Source s : list) {
            try {
                arr.put(s.toJson());
            } catch (JSONException ignored) {
            }
        }
        sp.edit().putString(KEY_LIST, arr.toString()).apply();
    }

    public Source get(String id) {
        if (TextUtils.isEmpty(id)) {
            return null;
        }
        for (Source s : list()) {
            if (id.equals(s.getId())) {
                return s;
            }
        }
        return null;
    }

    /**
     * 当前启用的直播源；若没有设置但列表非空，自动选中第一个。
     */
    public Source active() {
        String activeId = sp.getString(KEY_ACTIVE, null);
        List<Source> all = list();
        if (TextUtils.isEmpty(activeId) || get(activeId) == null) {
            if (all.isEmpty()) {
                return null;
            }
            Source first = all.get(0);
            setActive(first.getId());
            return first;
        }
        return get(activeId);
    }

    public void setActive(String id) {
        sp.edit().putString(KEY_ACTIVE, id).apply();
    }

    public void save(Source source) {
        if (source == null || TextUtils.isEmpty(source.getId())) {
            return;
        }
        List<Source> all = list();
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (source.getId().equals(all.get(i).getId())) {
                all.set(i, source);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            all.add(source);
        }
        persist(all);
    }

    public void delete(String id) {
        List<Source> all = list();
        for (int i = 0; i < all.size(); i++) {
            if (id.equals(all.get(i).getId())) {
                all.remove(i);
                break;
            }
        }
        persist(all);
        if (id.equals(sp.getString(KEY_ACTIVE, ""))) {
            sp.edit().remove(KEY_ACTIVE).apply();
        }
    }
}
