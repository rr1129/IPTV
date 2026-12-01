package com.solo.iptv.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.solo.iptv.R;
import com.solo.iptv.data.SourceStore;
import com.solo.iptv.model.Source;

import java.util.List;

/**
 * 直播源快速切换弹窗：列出全部直播源，遥控器上下选择、OK 即切换。
 * 首页与播放页共用。
 */
public final class SourceSwitchDialog {

    public interface Listener {
        /** 选中某个直播源（含当前源，调用方自行判断是否重复） */
        void onPick(Source source);

        /** 添加新直播源 */
        void onAdd();

        /** 进入直播源管理页（编辑 / 删除） */
        void onManage();
    }

    private SourceSwitchDialog() {
    }

    public static AlertDialog show(final Activity activity, final Listener listener) {
        final SourceStore store = SourceStore.get(activity);
        final List<Source> all = store.list();
        Source active = store.active();
        final String activeId = active == null ? "" : active.getId();

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(activity, R.color.card));

        int pad = dp(activity, 18);
        root.setPadding(pad, pad, pad, dp(activity, 12));

        TextView title = new TextView(activity);
        title.setText("切换直播源 · 共 " + all.size() + " 个");
        title.setTextColor(ContextCompat.getColor(activity, R.color.text));
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(activity);
        hint.setText(all.isEmpty()
                ? "还没有直播源，先添加一个吧"
                : "遥控器上下选择，按 OK 切换；切换后频道列表立即刷新");
        hint.setTextColor(ContextCompat.getColor(activity, R.color.text2));
        hint.setTextSize(12);
        hint.setPadding(0, dp(activity, 6), 0, dp(activity, 10));
        root.addView(hint);

        final ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, Math.min(Math.max(all.size(), 1), 5) * 62 + 4));
        scroll.setLayoutParams(scrollLp);
        root.addView(scroll);

        final AlertDialog dialog = new AlertDialog.Builder(activity).setView(root).create();

        for (final Source source : all) {
            final boolean current = source.getId().equals(activeId);
            View row = makeRow(activity, source, current, () -> {
                dialog.dismiss();
                if (listener != null) {
                    listener.onPick(source);
                }
            });
            listBox.addView(row);
        }

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(activity, 10);
        footer.setLayoutParams(footerLp);

        View add = makeButton(activity, "＋ 添加直播源", true, () -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onAdd();
            }
        });
        footer.addView(add);

        View manage = makeButton(activity, "管理", false, () -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onManage();
            }
        });
        LinearLayout.LayoutParams manageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 38));
        manageLp.leftMargin = dp(activity, 8);
        footer.addView(manage, manageLp);

        root.addView(footer);

        dialog.setOnShowListener(d -> {
            if (listBox.getChildCount() > 0) {
                listBox.getChildAt(0).requestFocus();
            } else {
                add.requestFocus();
            }
        });
        dialog.show();
        return dialog;
    }

    private static View makeRow(final Activity activity, final Source source,
                                boolean current, final Runnable action) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.chip_bg);
        row.setSelected(current);
        row.setClickable(true);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(activity, 8);
        row.setLayoutParams(lp);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(activity);
        name.setText(source.getName());
        name.setTextColor(ContextCompat.getColor(activity, R.color.text));
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        column.addView(name);

        TextView meta = new TextView(activity);
        String detail = source.isLocal() ? "本地粘贴内容" : source.getUrl();
        String count = source.getChannelCount() > 0 ? source.getChannelCount() + " 个频道" : "未解析频道";
        meta.setText(count + " · " + detail);
        meta.setTextColor(ContextCompat.getColor(activity, R.color.text2));
        meta.setTextSize(11);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        meta.setPadding(0, dp(activity, 3), 0, 0);
        column.addView(meta);

        row.addView(column);

        TextView badge = new TextView(activity);
        badge.setText(current ? "使用中" : "切换");
        badge.setTextColor(ContextCompat.getColor(activity, R.color.text2));
        badge.setTextSize(11);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundResource(R.drawable.bg_btn);
        badge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(activity, 10);
        row.addView(badge, badgeLp);

        row.setOnClickListener(v -> action.run());
        row.setOnFocusChangeListener((v, hasFocus) -> {
            v.animate().scaleX(hasFocus ? 1.02f : 1f).scaleY(hasFocus ? 1.02f : 1f)
                    .setDuration(110).start();
        });
        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_UP
                    && (keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    || keyCode == KeyEvent.KEYCODE_BUTTON_A
                    || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                v.performClick();
                return true;
            }
            return false;
        });
        return row;
    }

    private static View makeButton(final Activity activity, String text,
                                   final boolean primary, final Runnable action) {
        TextView btn = new TextView(activity);
        btn.setText(text);
        btn.setTextSize(13);
        btn.setGravity(Gravity.CENTER);
        btn.setTextColor(ContextCompat.getColor(
                activity, primary ? R.color.white : R.color.text2));
        btn.setBackgroundResource(primary ? R.drawable.chip_selected : R.drawable.bg_btn);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                primary ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 38),
                primary ? 1f : 0f));
        btn.setOnClickListener(v -> action.run());
        btn.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_UP
                    && (keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    || keyCode == KeyEvent.KEYCODE_BUTTON_A
                    || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                v.performClick();
                return true;
            }
            return false;
        });
        return btn;
    }

    private static int dp(Activity activity, float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                activity.getResources().getDisplayMetrics());
    }
}
