package com.solo.iptv.data;

import android.content.Context;
import android.text.TextUtils;

import com.solo.iptv.model.Channel;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 频道列表本地缓存，保证断网时也能打开列表、切换直播源。
 */
public class ChannelCache {

    private ChannelCache() {
    }

    private static File cacheFile(Context c, String sourceId) {
        return new File(c.getFilesDir(), "channels_" + sourceId + ".json");
    }

    private static File textFile(Context c, String sourceId) {
        return new File(c.getFilesDir(), "source_" + sourceId + ".txt");
    }

    public static void saveChannels(Context c, String sourceId, List<Channel> channels) {
        JSONArray arr = new JSONArray();
        for (Channel ch : channels) {
            if (ch == null) {
                continue;
            }
            try {
                arr.put(ch.toJson());
            } catch (JSONException ignored) {
            }
        }
        write(cacheFile(c, sourceId), arr.toString());
    }

    public static List<Channel> loadChannels(Context c, String sourceId) {
        List<Channel> out = new ArrayList<>();
        String json = read(cacheFile(c, sourceId));
        if (TextUtils.isEmpty(json)) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                Channel ch = Channel.fromJson(arr.optJSONObject(i));
                if (ch != null && !TextUtils.isEmpty(ch.getUrl())) {
                    out.add(ch);
                }
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    public static void saveText(Context c, String sourceId, String text) {
        write(textFile(c, sourceId), text);
    }

    public static String loadText(Context c, String sourceId) {
        return read(textFile(c, sourceId));
    }

    public static void delete(Context c, String sourceId) {
        //noinspection ResultOfMethodCallIgnored
        cacheFile(c, sourceId).delete();
        //noinspection ResultOfMethodCallIgnored
        textFile(c, sourceId).delete();
    }

    public static void write(File file, String content) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(file);
            fos.write((content == null ? "" : content).getBytes("UTF-8"));
            fos.flush();
        } catch (IOException ignored) {
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static String read(File file) {
        if (!file.exists()) {
            return null;
        }
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            return readAll(in);
        } catch (IOException e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) != -1) {
            out.write(buf, 0, len);
        }
        return out.toString("UTF-8");
    }
}
