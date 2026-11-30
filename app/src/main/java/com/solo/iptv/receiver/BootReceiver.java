package com.solo.iptv.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.solo.iptv.data.Prefs;
import com.solo.iptv.ui.MainActivity;

/**
 * 开机自启：系统启动完成后拉起 App，App 会按「启动续播」自动全屏播放上次频道。
 * 是否生效由设置里的「开机自动启动并全屏播放」控制。
 */
public class BootReceiver extends BroadcastReceiver {

    private static final long START_DELAY_MS = 2500;

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)
                && !"com.htc.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        if (!Prefs.get(context).isBootAutostart()) {
            return;
        }

        final PendingResult pending = goAsync();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                launch(context);
            } catch (Exception ignored) {
            } finally {
                pending.finish();
            }
        }, START_DELAY_MS);
    }

    private void launch(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(MainActivity.EXTRA_FROM_BOOT, true);
        context.startActivity(intent);
    }
}
