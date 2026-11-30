package com.solo.iptv;

import android.app.Application;
import android.content.Context;

import androidx.multidex.MultiDex;

/**
 * 全局 Application：安装 multidex 以兼容 Android 4.x，并持有 Context。
 */
public class App extends Application {

    private static App instance;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        MultiDex.install(this);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
    }

    public static Context ctx() {
        return instance == null ? null : instance.getApplicationContext();
    }
}
