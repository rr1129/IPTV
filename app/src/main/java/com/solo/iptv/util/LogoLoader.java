package com.solo.iptv.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import com.solo.iptv.R;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 极简台标加载器：内存 LRU + 缩略解码，不引第三方图片库，兼容低版本设备。
 */
public final class LogoLoader {

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(48);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private LogoLoader() {
    }

    public static void load(Context context, ImageView view, String url) {
        if (view == null) {
            return;
        }
        if (url == null || url.trim().isEmpty()) {
            view.setImageResource(R.drawable.ic_channel_placeholder);
            return;
        }
        final String key = url.trim();
        view.setTag(key);
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageResource(R.drawable.ic_channel_placeholder);
        final Context appContext = context.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bitmap = download(appContext, key);
            if (bitmap != null) {
                CACHE.put(key, bitmap);
            }
            final Bitmap result = bitmap;
            MAIN.post(() -> {
                if (result != null && key.equals(view.getTag())) {
                    view.setImageBitmap(result);
                }
            });
        });
    }

    private static Bitmap download(Context context, String url) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(url);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)");
            conn.setInstanceFollowRedirects(true);

            InputStream in = conn.getInputStream();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (bounds.outWidth / sample > 128 || bounds.outHeight / sample > 128) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            conn.disconnect();

            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)");
            InputStream in2 = conn.getInputStream();
            Bitmap bitmap = BitmapFactory.decodeStream(in2, null, opts);
            in2.close();
            return bitmap;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
