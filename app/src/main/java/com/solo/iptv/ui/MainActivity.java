package com.solo.iptv.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.solo.iptv.R;
import com.solo.iptv.data.ChannelRepository;
import com.solo.iptv.data.Prefs;
import com.solo.iptv.data.SourceStore;
import com.solo.iptv.model.Channel;
import com.solo.iptv.model.Source;
import com.solo.iptv.ui.widget.ChipScrollView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 首页：频道列表 + 分组筛选 + 搜索 + 直播源入口。
 */
public class MainActivity extends AppCompatActivity implements ChannelAdapter.Listener {

    public static final String EXTRA_FROM_BOOT = "from_boot";

    private static final int REQ_SOURCE = 1001;
    private static final int REQ_ADD = 1002;

    private RecyclerView rvChannels;
    private ChannelAdapter adapter;
    private ChipScrollView groupScroll;
    private LinearLayout groupBar;
    private EditText etSearch;
    private TextView tvSource;
    private TextView tvStatus;
    private TextView tvEmptyTitle;
    private TextView tvEmptyDesc;
    private View emptyPanel;
    private View emptyButtons;
    private ProgressBar pbTop;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newSingleThreadExecutor();

    private Source source;
    private List<Channel> all = new ArrayList<>();
    private List<Channel> shown = new ArrayList<>();
    private String groupFilter;
    private boolean favOnly;
    private boolean refreshing;
    private boolean autoOpened;
    /** 已排队等待进入播放页，避免 180ms 内被多次调用排进两个播放页 */
    private boolean autoplayPending;
    /** 本页主动启动其它页面（播放页/直播源管理/添加页），用于区分「返回」与「从后台回到前台」 */
    private boolean internalNav;
    /** 最近获得焦点的分组标签下标，重建标签后用来恢复焦点 */
    private int chipFocusIndex = -1;

    private final Runnable hideStatusRunnable = new Runnable() {
        @Override
        public void run() {
            tvStatus.setVisibility(View.GONE);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rvChannels = findViewById(R.id.rvChannels);
        groupScroll = findViewById(R.id.groupScroll);
        groupBar = findViewById(R.id.groupBar);
        etSearch = findViewById(R.id.etSearch);
        tvSource = findViewById(R.id.tvSource);
        tvStatus = findViewById(R.id.tvStatus);
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle);
        tvEmptyDesc = findViewById(R.id.tvEmptyDesc);
        emptyPanel = findViewById(R.id.emptyPanel);
        emptyButtons = findViewById(R.id.emptyButtons);
        pbTop = findViewById(R.id.pbTop);

        adapter = new ChannelAdapter(false, this);
        rvChannels.setLayoutManager(new GridLayoutManager(this, calcSpan()));
        rvChannels.setAdapter(adapter);

        tvSource.setOnClickListener(v -> showSwitchDialog());
        tvSource.setOnLongClickListener(v -> {
            openSources();
            return true;
        });
        findViewById(R.id.tvSettings).setOnClickListener(v -> showSettings());
        findViewById(R.id.tvRefresh).setOnClickListener(v -> startRefresh());
        findViewById(R.id.tvAdd).setOnClickListener(v -> openAdd(false));
        findViewById(R.id.btnAddManual).setOnClickListener(v -> openAdd(false));
        findViewById(R.id.btnAddScan).setOnClickListener(v -> openAdd(true));

        etSearch.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    focusChip(chipFocusIndex >= 0 ? chipFocusIndex : 0);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    tvSource.requestFocus();
                    return true;
                }
            }
            return false;
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        reload(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (internalNav) {
            // 从播放页/其它页面返回，保持当前页面，不再弹播放页
            internalNav = false;
            return;
        }
        // 冷启动或从后台重新进入：自动续播上次频道
        if (!autoOpened) {
            maybeAutoplay();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 进入后台（而不是本 App 内部跳页面）时复位，下次重新进入再续播
        if (!internalNav && !isFinishing()) {
            autoOpened = false;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }

    // ---------------------------------------------------------------- 数据加载

    private void reload(boolean forceNetwork) {
        Source s = SourceStore.get(this).active();
        String previousId = source == null ? "" : source.getId();
        String nextId = s == null ? "" : s.getId();
        boolean switched = !previousId.equals(nextId);
        source = s;
        if (switched) {
            // 换源后旧的分组/收藏/搜索条件已无意义，全部复位
            groupFilter = null;
            favOnly = false;
            chipFocusIndex = -1;
            if (!TextUtils.isEmpty(etSearch.getText().toString())) {
                etSearch.setText("");
            }
        }
        if (s == null) {
            all = new ArrayList<>();
            applyFilter();
            tvSource.setText(R.string.no_source);
            return;
        }
        tvSource.setText(getString(R.string.source_prefix) + s.getName() + " ▾");
        all = ChannelRepository.load(this, s);
        applyFilter();

        boolean online = !TextUtils.isEmpty(s.getUrl());
        if (online && (forceNetwork || all.isEmpty())) {
            startRefresh();
        } else {
            maybeAutoplay();
        }
    }

    private void maybeAutoplay() {
        if (autoOpened || autoplayPending || source == null || all.isEmpty()) {
            return;
        }
        boolean fromBoot = getIntent() != null && getIntent().getBooleanExtra(EXTRA_FROM_BOOT, false);
        if (!fromBoot && !Prefs.get(this).isAutoplayLast()) {
            return;
        }
        String[] last = Prefs.get(this).getLast(source.getId());
        int index = -1;
        // 先按地址匹配（最准确），地址变了再按名称匹配
        for (int i = 0; last != null && i < all.size(); i++) {
            if (last[1].equals(all.get(i).getUrl())) {
                index = i;
                break;
            }
        }
        if (index < 0 && last != null) {
            for (int i = 0; i < all.size(); i++) {
                if (last[0].equals(all.get(i).getName())) {
                    index = i;
                    break;
                }
            }
        }
        if (index < 0) {
            // 没有上次记录（或频道已不存在）时退回第一个频道，保证“启动即进播放页”
            index = 0;
        }
        final int target = index;
        autoplayPending = true;
        // 等列表完成一次布局再进播放页，避免启动瞬间抢焦点
        rvChannels.postDelayed(() -> {
            autoplayPending = false;
            if (!isFinishing() && !autoOpened) {
                openPlayer(target);
            }
        }, 180);
    }

    private void applyFilter() {
        if (source == null) {
            shown = new ArrayList<>();
            adapter.setData(shown, null);
            buildGroups(null);
            emptyPanel.setVisibility(View.VISIBLE);
            rvChannels.setVisibility(View.GONE);
            tvEmptyTitle.setText(R.string.empty_title);
            tvEmptyDesc.setText(R.string.empty_desc);
            emptyButtons.setVisibility(View.VISIBLE);
            return;
        }

        String keyword = etSearch.getText().toString().trim().toLowerCase(Locale.US);
        Set<String> favorites = Prefs.get(this).favorites(source.getId());
        shown = new ArrayList<>();
        for (Channel c : all) {
            if (groupFilter != null && !groupFilter.equals(c.getGroup())) {
                continue;
            }
            if (favOnly && !favorites.contains(c.getName())) {
                continue;
            }
            if (!keyword.isEmpty() && !c.getName().toLowerCase(Locale.US).contains(keyword)) {
                continue;
            }
            shown.add(c);
        }
        adapter.setData(shown, favorites);
        buildGroups(favorites);

        boolean empty = shown.isEmpty();
        emptyPanel.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvChannels.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyButtons.setVisibility(View.GONE);
        tvEmptyTitle.setText("该直播源暂无频道");
        tvEmptyDesc.setText("点击“刷新”重新加载，或进入直播源管理重新导入。");
    }

    private void buildGroups(Set<String> favorites) {
        boolean keepFocus = groupBar.findFocus() != null;
        groupBar.removeAllViews();

        groupBar.addView(makeChip(0, getString(R.string.all), groupFilter == null && !favOnly, v -> {
            groupFilter = null;
            favOnly = false;
            applyFilter();
        }));
        groupBar.addView(makeChip(1, getString(R.string.fav_filter), favOnly, v -> {
            favOnly = true;
            groupFilter = null;
            applyFilter();
        }));

        LinkedHashSet<String> groups = new LinkedHashSet<>();
        for (Channel c : all) {
            groups.add(c.getGroup());
        }
        int index = 2;
        for (final String group : groups) {
            boolean selected = groupFilter != null && groupFilter.equals(group);
            groupBar.addView(makeChip(index++, group, selected, v -> {
                groupFilter = group;
                favOnly = false;
                applyFilter();
            }));
        }

        if (keepFocus && chipFocusIndex >= 0 && chipFocusIndex < groupBar.getChildCount()) {
            groupBar.getChildAt(chipFocusIndex).requestFocus();
        }
    }

    private TextView makeChip(final int index, String text, boolean selected, View.OnClickListener click) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextSize(13);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setTextColor(androidx.core.content.ContextCompat.getColorStateList(this, R.color.chip_text));
        chip.setBackgroundResource(R.drawable.chip_bg);
        chip.setSelected(selected);
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        chip.setClickable(true);
        chip.setFocusable(true);
        // 触屏设备（手机 / 带触控的盒子）只有 focusableInTouchMode 才能用方向键聚焦
        chip.setFocusableInTouchMode(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        chip.setLayoutParams(lp);
        chip.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                chipFocusIndex = index;
                animateChip(v, 1.08f);
                ensureChipVisible(v);
            } else {
                animateChip(v, 1f);
            }
        });
        // 部分遥控器把 OK 键映射成 ENTER / BUTTON_A，显式处理一次
        chip.setOnKeyListener((v, keyCode, event) -> {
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
        chip.setOnClickListener(click);
        return chip;
    }

    private void ensureChipVisible(View chip) {
        if (groupScroll == null) {
            return;
        }
        int left = chip.getLeft();
        int right = left + chip.getWidth();
        int viewportLeft = groupScroll.getScrollX() + dp(8);
        int viewportRight = groupScroll.getScrollX() + groupScroll.getWidth() - dp(8);
        if (left < viewportLeft) {
            groupScroll.smoothScrollTo(Math.max(0, left - dp(8)), 0);
        } else if (right > viewportRight) {
            groupScroll.smoothScrollTo(right - groupScroll.getWidth() + dp(8), 0);
        }
    }

    private void focusChip(int index) {
        if (groupBar.getChildCount() == 0) {
            return;
        }
        int target = index;
        if (target < 0 || target >= groupBar.getChildCount()) {
            target = 0;
        }
        View chip = groupBar.getChildAt(target);
        chip.requestFocus();
        ensureChipVisible(chip);
    }

    private void animateChip(View view, float scale) {
        view.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
    }

    /** 列表首行按「上」时，把焦点交给分组标签，保证标签一定可达。 */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP) {
            View focused = getCurrentFocus();
            if (focused != null && isInside(focused, rvChannels) && groupBar.getChildCount() > 0) {
                int position = rvChannels.getChildAdapterPosition(focused);
                RecyclerView.LayoutManager manager = rvChannels.getLayoutManager();
                if (manager instanceof GridLayoutManager && position >= 0) {
                    int first = ((GridLayoutManager) manager).findFirstVisibleItemPosition();
                    if (position <= Math.max(first, 0)) {
                        int target = chipFocusIndex >= 0 && chipFocusIndex < groupBar.getChildCount()
                                ? chipFocusIndex : 0;
                        groupBar.getChildAt(target).requestFocus();
                        return true;
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isInside(View child, View parent) {
        View current = child;
        while (current != null) {
            if (current == parent) {
                return true;
            }
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }
        return false;
    }

    // ---------------------------------------------------------------- 刷新

    private void startRefresh() {
        if (source == null) {
            openSources();
            return;
        }
        if (refreshing) {
            return;
        }
        if (TextUtils.isEmpty(source.getUrl())) {
            status("该直播源是本地粘贴内容，无需在线刷新");
            return;
        }
        refreshing = true;
        pbTop.setVisibility(View.VISIBLE);
        status("正在刷新直播源…");

        final Source snapshot = source;
        final String ua = Prefs.get(this).getUa();
        pool.execute(() -> {
            List<Channel> list = null;
            String error = null;
            try {
                list = ChannelRepository.refresh(MainActivity.this, snapshot, ua);
            } catch (Exception e) {
                error = msgOf(e);
            }
            final List<Channel> result = list;
            final String err = error;
            main.post(() -> {
                if (isFinishing()) {
                    return;
                }
                refreshing = false;
                pbTop.setVisibility(View.GONE);
                if (result != null && source != null && snapshot.getId().equals(source.getId())) {
                    all = result;
                    snapshot.setChannelCount(result.size());
                    snapshot.setUpdatedAt(System.currentTimeMillis());
                    SourceStore.get(MainActivity.this).save(snapshot);
                    applyFilter();
                    status("已更新 " + result.size() + " 个频道");
                    maybeAutoplay();
                } else if (err != null) {
                    status("刷新失败：" + err);
                    maybeAutoplay();
                }
            });
        });
    }

    private void status(String text) {
        tvStatus.setText(text);
        tvStatus.setVisibility(View.VISIBLE);
        main.removeCallbacks(hideStatusRunnable);
        main.postDelayed(hideStatusRunnable, 2600);
    }

    // ---------------------------------------------------------------- 交互

    @Override
    public void onChannelClick(Channel channel, int position) {
        if (source == null) {
            return;
        }
        int index = indexOfInstance(all, channel);
        if (index < 0) {
            index = 0;
        }
        openPlayer(index);
    }

    @Override
    public void onChannelLongClick(Channel channel, int position) {
        if (source == null) {
            return;
        }
        boolean added = Prefs.get(this).toggleFavorite(source.getId(), channel.getName());
        toast(added ? "已收藏：" + channel.getName() : "已取消收藏：" + channel.getName());
        applyFilter();
    }

    private void openPlayer(int index) {
        if (source == null) {
            return;
        }
        autoOpened = true;
        internalNav = true;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, source.getId());
        intent.putExtra(PlayerActivity.EXTRA_INDEX, index);
        startActivity(intent);
    }

    private void openSources() {
        internalNav = true;
        startActivityForResult(new Intent(this, SourceActivity.class), REQ_SOURCE);
    }

    /**
     * 顶部直播源名称：点一下直接弹出切换列表，不用先进管理页。
     */
    private void showSwitchDialog() {
        if (SourceStore.get(this).list().isEmpty()) {
            chooseAdd();
            return;
        }
        internalNav = true;
        SourceSwitchDialog.show(this, new SourceSwitchDialog.Listener() {
            @Override
            public void onPick(Source picked) {
                internalNav = false;
                switchSource(picked);
            }

            @Override
            public void onAdd() {
                internalNav = false;
                chooseAdd();
            }

            @Override
            public void onManage() {
                internalNav = true;
                openSources();
            }
        });
    }

    private void switchSource(Source picked) {
        if (picked == null) {
            return;
        }
        Source current = source;
        if (current != null && current.getId().equals(picked.getId())) {
            toast("正在使用：" + picked.getName());
            return;
        }
        SourceStore.get(this).setActive(picked.getId());
        autoOpened = false;
        autoplayPending = false;
        reload(false);
        toast("已切换到：" + picked.getName()
                + (all.isEmpty() ? "（暂无频道，可点“刷新”重新拉取）" : "（" + all.size() + " 个频道）"));
    }

    /** 添加直播源前先选入口：手动输入 or 手机扫码。 */
    private void chooseAdd() {
        String[] items = {"手动输入地址 / 粘贴列表", "手机扫设备二维码传入"};
        new AlertDialog.Builder(this)
                .setTitle("添加直播源")
                .setItems(items, (dialog, which) -> openAdd(which == 1))
                .show();
    }

    private void openAdd(boolean scan) {
        internalNav = true;
        Intent intent = new Intent(this, AddSourceActivity.class);
        if (scan) {
            intent.putExtra(AddSourceActivity.EXTRA_SCAN, true);
        }
        startActivityForResult(intent, REQ_ADD);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SOURCE || requestCode == REQ_ADD) {
            reload(false);
        }
    }

    private void showSettings() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_settings, null, false);
        EditText etUa = view.findViewById(R.id.etUa);
        CheckBox cbAutoPlay = view.findViewById(R.id.cbAutoPlay);
        CheckBox cbAutoNext = view.findViewById(R.id.cbAutoNext);
        CheckBox cbBootStart = view.findViewById(R.id.cbBootStart);

        Prefs prefs = Prefs.get(this);
        etUa.setText(prefs.getUa());
        cbAutoPlay.setChecked(prefs.isAutoplayLast());
        cbAutoNext.setChecked(prefs.isAutoNext());
        cbBootStart.setChecked(prefs.isBootAutostart());

        view.findViewById(R.id.tvDonate).setOnClickListener(v -> showDonate());

        new AlertDialog.Builder(this)
                .setTitle("设置")
                .setView(view)
                .setPositiveButton("保存", (dialog, which) -> {
                    prefs.setUa(etUa.getText().toString().trim());
                    prefs.setAutoplayLast(cbAutoPlay.isChecked());
                    prefs.setAutoNext(cbAutoNext.isChecked());
                    prefs.setBootAutostart(cbBootStart.isChecked());
                    toast("设置已保存");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showDonate() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_donate, null, false);
        androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog
                .Builder(this)
                .setView(view)
                .create();
        view.findViewById(R.id.btnDonateClose).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    // ---------------------------------------------------------------- 小工具

    private int calcSpan() {
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        int span = (int) (widthDp / 210f);
        if (span < 2) {
            span = 2;
        }
        if (span > 8) {
            span = 8;
        }
        return span;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private int indexOfInstance(List<Channel> list, Channel target) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == target) {
                return i;
            }
        }
        return -1;
    }

    private String msgOf(Throwable e) {
        if (e == null) {
            return "未知错误";
        }
        String msg = e.getMessage();
        return TextUtils.isEmpty(msg) ? e.getClass().getSimpleName() : msg;
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
