package com.solo.iptv.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.HorizontalScrollView;

/**
 * 分组标签用的横向滚动容器。
 * 系统 HorizontalScrollView 在指针稍微抖动时就会拦截事件，导致鼠标遥控 / 触控点击子项失效；
 * 这里把拦截阈值放大到 3 倍滑动阈值，点击仍然落到标签上，横向拖拽依然可滚动。
 */
public class ChipScrollView extends HorizontalScrollView {

    private final int slop;
    private float downX;
    private float downY;

    public ChipScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = Math.max(dp(context, 12), ViewConfiguration.get(context).getScaledTouchSlop() * 3);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(ev.getX() - downX);
                float dy = Math.abs(ev.getY() - downY);
                if (dx > slop && dx > dy) {
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
