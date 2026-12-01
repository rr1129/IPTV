package com.solo.iptv.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.source.rtsp.RtspMediaSource;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource;
import com.solo.iptv.R;
import com.solo.iptv.data.ChannelRepository;
import com.solo.iptv.data.Prefs;
import com.solo.iptv.data.SourceStore;
import com.solo.iptv.model.Channel;
import com.solo.iptv.model.Source;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

/**
 * 播放页：全屏播放 + 悬浮频道面板 + 遥控器/按键操作。
 */
public class PlayerActivity extends AppCompatActivity implements Player.Listener, ChannelAdapter.Listener {

    public static final String EXTRA_SOURCE_ID = "source_id";
    public static final String EXTRA_INDEX = "index";

    private static final int REQ_SOURCE = 2001;

    // 播放方式自动回退：默认推断 -> 强制 HLS -> 强制 TS/普通流
    private static final int MODE_AUTO = 0;
    private static final int MODE_HLS = 1;
    private static final int MODE_PROGRESSIVE = 2;
    private static final int[] ATTEMPTS = {MODE_AUTO, MODE_HLS, MODE_PROGRESSIVE};

    private static final int[] RESIZE_MODES = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL
    };
    private static final String[] RESIZE_NAMES = {"适应屏幕", "裁剪铺满", "拉伸铺满"};

    private PlayerView playerView;
    private SimpleExoPlayer player;
    private DefaultMediaSourceFactory mediaSourceFactory;

    private View overlay;
    private View loadingBox;
    private ProgressBar pbLoading;
    private TextView tvStatus;
    private TextView tvTitle;
    private TextView tvMeta;
    private TextView tvClock;
    private TextView tvPanelTitle;
    private TextView tvFav;
    private RecyclerView rvPanel;

    private ChannelAdapter panelAdapter;

    private Source source;
    private List<Channel> channels = new ArrayList<>();
    private List<Channel> groupChannels = new ArrayList<>();

    private int currentIndex = -1;
    private String group = "未分组";
    private int retryCount;
    private int attemptIndex;
    private boolean overlayVisible;
    private int aspectMode;
    private boolean destroyed;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private final Runnable hideOverlayRunnable = new Runnable() {
        @Override
        public void run() {
            setOverlayVisible(false);
        }
    };

    private final Runnable hideStatusRunnable = new Runnable() {
        @Override
        public void run() {
            loadingBox.setVisibility(View.GONE);
        }
    };

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            tvClock.setText(clockFormat.format(new Date()));
            main.postDelayed(this, 1000);
        }
    };

    private final Runnable retryRunnable = new Runnable() {
        @Override
        public void run() {
            if (!destroyed) {
                prepareCurrent();
            }
        }
    };

    private final Runnable nextRunnable = new Runnable() {
        @Override
        public void run() {
            if (!destroyed) {
                step(1);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        playerView = findViewById(R.id.playerView);
        overlay = findViewById(R.id.overlay);
        loadingBox = findViewById(R.id.loadingBox);
        pbLoading = findViewById(R.id.pbLoading);
        tvStatus = findViewById(R.id.tvStatus);
        tvTitle = findViewById(R.id.tvTitle);
        tvMeta = findViewById(R.id.tvMeta);
        tvClock = findViewById(R.id.tvClock);
        tvPanelTitle = findViewById(R.id.tvPanelTitle);
        tvFav = findViewById(R.id.tvFav);
        rvPanel = findViewById(R.id.rvPanel);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        source = SourceStore.get(this).get(getIntent().getStringExtra(EXTRA_SOURCE_ID));
        if (source == null) {
            toast("直播源不存在");
            finish();
            return;
        }
        channels = ChannelRepository.load(this, source);
        if (channels.isEmpty()) {
            toast("该直播源还没有频道，请先回到列表刷新");
            finish();
            return;
        }

        initPlayer();

        panelAdapter = new ChannelAdapter(true, this);
        rvPanel.setLayoutManager(new LinearLayoutManager(this));
        rvPanel.setAdapter(panelAdapter);

        aspectMode = Prefs.get(this).getAspect();
        if (aspectMode < 0 || aspectMode >= RESIZE_MODES.length) {
            aspectMode = 0;
        }
        playerView.setResizeMode(RESIZE_MODES[aspectMode]);

        int index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (index < 0 || index >= channels.size()) {
            index = 0;
        }
        playIndex(index);

        bindOverlay();
        main.post(clockRunnable);

        // 触屏设备：点画面呼出/收起频道面板
        playerView.setOnClickListener(v -> setOverlayVisible(!overlayVisible));
        overlay.setOnClickListener(v -> setOverlayVisible(false));
    }

    private void bindOverlay() {
        tvFav.setOnClickListener(v -> toggleFavorite());
        findViewById(R.id.tvGroup).setOnClickListener(v -> showGroupDialog());
        findViewById(R.id.tvAspect).setOnClickListener(v -> cycleAspect());
        findViewById(R.id.tvReload).setOnClickListener(v -> {
            retryCount = 0;
            attemptIndex = 0;
            prepareCurrent();
            toast("正在重新加载");
            resetHideTimer();
        });
        findViewById(R.id.tvSwitchSource).setOnClickListener(v -> {
            setOverlayVisible(false);
            showSwitchDialog();
        });
        findViewById(R.id.tvExit).setOnClickListener(v -> finish());

        setOverlayVisible(false);
    }

    private void initPlayer() {
        DefaultHttpDataSource.Factory dataSource = new DefaultHttpDataSource.Factory()
                .setUserAgent(Prefs.get(this).getUa())
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(20000)
                .setAllowCrossProtocolRedirects(true);
        mediaSourceFactory = new DefaultMediaSourceFactory(dataSource);

        player = new SimpleExoPlayer.Builder(this)
                .setMediaSourceFactory(mediaSourceFactory)
                .build();
        player.addListener(this);
        playerView.setPlayer(player);
        playerView.setUseController(false);
        playerView.setControllerAutoShow(false);
    }

    // ---------------------------------------------------------------- 播放

    private void playIndex(int index) {
        if (index < 0 || index >= channels.size()) {
            return;
        }
        currentIndex = index;
        Channel channel = channels.get(index);
        group = channel.getGroup();
        retryCount = 0;
        attemptIndex = 0;

        tvTitle.setText(channel.getName());
        updateMeta();
        updateFavLabel();
        rebuildGroup();

        if (!isSupportedScheme(channel.getUrl())) {
            setStatus("暂不支持该地址协议（仅支持 http / https / rtsp）", false);
            Prefs.get(this).saveLast(source.getId(), channel);
            return;
        }

        setStatus("正在连接…", true);
        openMedia(channel.getUrl());
        Prefs.get(this).saveLast(source.getId(), channel);
    }

    private void openMedia(String url) {
        try {
            player.setMediaSource(buildMediaSource(url, ATTEMPTS[attemptIndex]));
            player.prepare();
            player.setPlayWhenReady(true);
        } catch (Exception e) {
            setStatus("地址无效：" + msgOf(e), false);
        }
    }

    private void prepareCurrent() {
        if (currentIndex < 0 || currentIndex >= channels.size()) {
            return;
        }
        setStatus("正在重新连接…", true);
        openMedia(channels.get(currentIndex).getUrl());
    }

    private MediaSource buildMediaSource(String rawUrl, int mode) {
        String url = rawUrl == null ? "" : rawUrl.trim();
        Map<String, String> headers = null;

        // 部分源用 "地址|User-Agent=xxx&Referer=yyy" 携带请求头
        int pipe = url.indexOf('|');
        int schemeAt = url.indexOf("://");
        if (pipe > 0 && schemeAt >= 0 && pipe > schemeAt) {
            headers = parseHeaders(url.substring(pipe + 1));
            url = url.substring(0, pipe).trim();
        }

        if (url.toLowerCase(Locale.US).startsWith("rtsp://")) {
            return new RtspMediaSource.Factory().createMediaSource(MediaItem.fromUri(url));
        }

        DataSource.Factory factory = httpFactory(headers);

        if (mode == MODE_HLS || (mode == MODE_AUTO && looksLikeHls(url))) {
            return new HlsMediaSource.Factory(factory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(MediaItem.fromUri(url));
        }
        if (mode == MODE_PROGRESSIVE) {
            return new ProgressiveMediaSource.Factory(factory)
                    .createMediaSource(MediaItem.fromUri(url));
        }
        return mediaSourceFactory.createMediaSource(MediaItem.fromUri(url));
    }

    private DataSource.Factory httpFactory(Map<String, String> headers) {
        DefaultHttpDataSource.Factory factory = new DefaultHttpDataSource.Factory()
                .setUserAgent(Prefs.get(this).getUa())
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(20000)
                .setAllowCrossProtocolRedirects(true);
        if (headers != null && !headers.isEmpty()) {
            factory.setDefaultRequestProperties(headers);
        }
        return factory;
    }

    /**
     * 地址里带 m3u8 关键字就按 HLS 播；不带扩展名的源由“自动回退”兜底。
     */
    private boolean looksLikeHls(String url) {
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("m3u8") || lower.contains(".m3u") || lower.contains("hls");
    }

    private boolean isSupportedScheme(String rawUrl) {
        String url = rawUrl == null ? "" : rawUrl.trim();
        int pipe = url.indexOf('|');
        if (pipe > 0) {
            url = url.substring(0, pipe).trim();
        }
        String lower = url.toLowerCase(Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("rtsp://") || lower.startsWith("file://")
                || lower.startsWith("content://");
    }

    private Map<String, String> parseHeaders(String raw) {
        Map<String, String> headers = new HashMap<>();
        if (TextUtils.isEmpty(raw)) {
            return headers;
        }
        String[] parts = raw.split("&");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq).trim();
            String value = part.substring(eq + 1).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                headers.put(key, value);
            }
        }
        return headers;
    }

    private void step(int delta) {
        if (groupChannels.isEmpty()) {
            return;
        }
        int current = indexOfInstance(groupChannels, channels.get(currentIndex));
        if (current < 0) {
            current = 0;
        }
        int next = current + delta;
        if (next < 0) {
            next = groupChannels.size() - 1;
        }
        if (next >= groupChannels.size()) {
            next = 0;
        }
        int index = indexOfInstance(channels, groupChannels.get(next));
        if (index >= 0) {
            playIndex(index);
        }
    }

    private void rebuildGroup() {
        groupChannels = new ArrayList<>();
        for (Channel c : channels) {
            if (group.equals(c.getGroup())) {
                groupChannels.add(c);
            }
        }
        if (groupChannels.isEmpty() && currentIndex >= 0) {
            groupChannels.add(channels.get(currentIndex));
        }
        updatePanel();
    }

    private void updatePanel() {
        if (source == null || currentIndex < 0) {
            return;
        }
        tvPanelTitle.setText("分组 " + group + " · " + groupChannels.size() + " 个频道");
        panelAdapter.setData(groupChannels, Prefs.get(this).favorites(source.getId()));
        int selected = indexOfInstance(groupChannels, channels.get(currentIndex));
        if (selected >= 0 && rvPanel.getLayoutManager() instanceof LinearLayoutManager) {
            ((LinearLayoutManager) rvPanel.getLayoutManager()).scrollToPositionWithOffset(selected, dp(4));
        }
    }

    private void updateMeta() {
        if (currentIndex < 0 || source == null) {
            return;
        }
        tvMeta.setText(source.getName() + " · " + (currentIndex + 1) + "/" + channels.size());
    }

    private void updateFavLabel() {
        boolean fav = source != null && currentIndex >= 0
                && Prefs.get(this).isFavorite(source.getId(), channels.get(currentIndex).getName());
        tvFav.setText(fav ? "★ 已收藏" : "☆ 收藏");
    }

    // ---------------------------------------------------------------- 交互

    private void toggleFavorite() {
        if (source == null || currentIndex < 0) {
            return;
        }
        boolean added = Prefs.get(this).toggleFavorite(source.getId(), channels.get(currentIndex).getName());
        updateFavLabel();
        updatePanel();
        toast(added ? "已收藏" : "已取消收藏");
        resetHideTimer();
    }

    private void cycleAspect() {
        aspectMode = (aspectMode + 1) % RESIZE_MODES.length;
        playerView.setResizeMode(RESIZE_MODES[aspectMode]);
        Prefs.get(this).setAspect(aspectMode);
        toast(RESIZE_NAMES[aspectMode]);
        resetHideTimer();
    }

    private void showGroupDialog() {
        final List<String> groups = new ArrayList<>();
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (Channel c : channels) {
            unique.add(c.getGroup());
        }
        groups.addAll(unique);
        String[] items = groups.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("选择分组")
                .setItems(items, (dialog, which) -> {
                    String target = items[which];
                    for (Channel c : channels) {
                        if (target.equals(c.getGroup())) {
                            playIndex(indexOfInstance(channels, c));
                            break;
                        }
                    }
                    setOverlayVisible(false);
                })
                .show();
    }

    private void setOverlayVisible(boolean visible) {
        if (overlayVisible == visible) {
            return;
        }
        overlayVisible = visible;
        overlay.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            updatePanel();
            rvPanel.requestFocus();
            resetHideTimer();
        } else {
            main.removeCallbacks(hideOverlayRunnable);
        }
    }

    private void resetHideTimer() {
        main.removeCallbacks(hideOverlayRunnable);
        if (overlayVisible) {
            main.postDelayed(hideOverlayRunnable, 6000);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int key = event.getKeyCode();
            if (key == KeyEvent.KEYCODE_BACK) {
                if (overlayVisible) {
                    setOverlayVisible(false);
                    return true;
                }
            } else if (!overlayVisible) {
                switch (key) {
                    case KeyEvent.KEYCODE_DPAD_UP:
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                    case KeyEvent.KEYCODE_CHANNEL_UP:
                    case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                        step(-1);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                    case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    case KeyEvent.KEYCODE_MEDIA_NEXT:
                        step(1);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER:
                    case KeyEvent.KEYCODE_ENTER:
                    case KeyEvent.KEYCODE_MENU:
                    case KeyEvent.KEYCODE_M:
                        setOverlayVisible(true);
                        return true;
                    default:
                        break;
                }
            } else {
                resetHideTimer();
            }
        }
        return super.dispatchKeyEvent(event);
    }

    // ---------------------------------------------------------------- 回调

    @Override
    public void onChannelClick(Channel channel, int position) {
        int index = indexOfInstance(channels, channel);
        if (index >= 0) {
            playIndex(index);
        }
        setOverlayVisible(false);
    }

    @Override
    public void onChannelLongClick(Channel channel, int position) {
        if (source == null) {
            return;
        }
        boolean added = Prefs.get(this).toggleFavorite(source.getId(), channel.getName());
        toast(added ? "已收藏" : "已取消收藏");
        updatePanel();
        updateFavLabel();
        resetHideTimer();
    }

    @Override
    public void onPlaybackStateChanged(int state) {
        if (destroyed) {
            return;
        }
        if (state == Player.STATE_BUFFERING) {
            pbLoading.setVisibility(View.VISIBLE);
            loadingBox.setVisibility(View.VISIBLE);
            tvStatus.setText("缓冲中…");
            tvStatus.setVisibility(View.VISIBLE);
            main.removeCallbacks(hideStatusRunnable);
        } else if (state == Player.STATE_READY) {
            retryCount = 0;
            pbLoading.setVisibility(View.GONE);
            tvStatus.setText("直播中");
            tvStatus.setVisibility(View.VISIBLE);
            main.removeCallbacks(hideStatusRunnable);
            main.postDelayed(hideStatusRunnable, 1200);
        } else if (state == Player.STATE_ENDED) {
            setStatus("播放结束", false);
            if (Prefs.get(this).isAutoNext()) {
                main.postDelayed(nextRunnable, 800);
            }
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        if (destroyed) {
            return;
        }
        int code = error.errorCode;
        // 格式不识别：自动换一种播放方式再试（默认推断 -> HLS -> TS/普通流）
        if (isFormatError(code) && attemptIndex < ATTEMPTS.length - 1) {
            attemptIndex++;
            setStatus("格式不匹配，正在尝试其它播放方式…", true);
            main.removeCallbacks(nextRunnable);
            main.postDelayed(retryRunnable, 800);
            return;
        }
        setStatus("播放出错：" + describe(error), false);
        if (!Prefs.get(this).isAutoNext()) {
            return;
        }
        if (retryCount < 1) {
            retryCount++;
            main.removeCallbacks(nextRunnable);
            main.postDelayed(retryRunnable, 1500);
        } else {
            retryCount = 0;
            main.removeCallbacks(nextRunnable);
            main.postDelayed(nextRunnable, 1000);
        }
    }

    private boolean isFormatError(int code) {
        return code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                || code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                || code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
                || code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SOURCE) {
            reloadAfterSourceSwitch();
        }
    }

    private void reloadAfterSourceSwitch() {
        Source next = SourceStore.get(this).active();
        reloadAfterSourceSwitch(next);
    }

    /**
     * 播放中切换直播源：立刻换频道列表并续播——优先同名频道，找不到就从第一个开始。
     */
    private void reloadAfterSourceSwitch(final Source next) {
        if (next == null) {
            return;
        }
        if (source != null && source.getId().equals(next.getId())) {
            toast("正在使用：" + next.getName());
            return;
        }
        List<Channel> list = ChannelRepository.load(this, next);
        if (!list.isEmpty()) {
            applySource(next, list, currentChannelName());
            return;
        }
        if (TextUtils.isEmpty(next.getUrl())) {
            toast("新直播源暂无频道，请回列表页刷新");
            return;
        }
        toast("正在拉取「" + next.getName() + "」…");
        final String ua = Prefs.get(this).getUa();
        new Thread(() -> {
            List<Channel> fetched = null;
            try {
                fetched = ChannelRepository.refresh(PlayerActivity.this, next, ua);
            } catch (Exception ignored) {
            }
            final List<Channel> result = fetched;
            runOnUiThread(() -> {
                if (isFinishing() || destroyed) {
                    return;
                }
                if (result == null || result.isEmpty()) {
                    toast("新直播源暂无频道，请回列表页刷新");
                    return;
                }
                applySource(next, result, null);
            });
        }).start();
    }

    private void applySource(Source next, List<Channel> list, String preferredName) {
        source = next;
        channels = list;
        int index = 0;
        if (preferredName != null) {
            for (int i = 0; i < list.size(); i++) {
                if (preferredName.equals(list.get(i).getName())) {
                    index = i;
                    break;
                }
            }
        }
        if (index == 0) {
            // 没有同名频道时，用这个源上次看过的频道，实在没有才第一个
            String[] last = Prefs.get(this).getLast(next.getId());
            for (int i = 0; last != null && i < list.size(); i++) {
                if (last[1].equals(list.get(i).getUrl())) {
                    index = i;
                    break;
                }
            }
        }
        toast("已切换直播源：" + next.getName());
        playIndex(index);
    }

    private String currentChannelName() {
        return (currentIndex >= 0 && currentIndex < channels.size())
                ? channels.get(currentIndex).getName() : null;
    }

    private void showSwitchDialog() {
        SourceStore store = SourceStore.get(this);
        if (store.list().isEmpty()) {
            toast("还没有其它直播源，请先回列表页添加");
            return;
        }
        SourceSwitchDialog.show(this, new SourceSwitchDialog.Listener() {
            @Override
            public void onPick(Source picked) {
                SourceStore.get(PlayerActivity.this).setActive(picked.getId());
                reloadAfterSourceSwitch(picked);
            }

            @Override
            public void onAdd() {
                startActivityForResult(new Intent(PlayerActivity.this, AddSourceActivity.class),
                        REQ_SOURCE);
            }

            @Override
            public void onManage() {
                startActivityForResult(new Intent(PlayerActivity.this, SourceActivity.class),
                        REQ_SOURCE);
            }
        });
    }

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (player != null) {
            player.setPlayWhenReady(true);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) {
            player.setPlayWhenReady(false);
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        if (player != null) {
            player.removeListener(this);
            player.release();
            player = null;
        }
        if (playerView != null) {
            playerView.setPlayer(null);
        }
        super.onDestroy();
    }

    // ---------------------------------------------------------------- 小工具

    private void hideSystemUi() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void setStatus(String text, boolean loading) {
        tvStatus.setText(text);
        tvStatus.setVisibility(View.VISIBLE);
        loadingBox.setVisibility(View.VISIBLE);
        pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        main.removeCallbacks(hideStatusRunnable);
        if (!loading) {
            main.postDelayed(hideStatusRunnable, 2000);
        }
    }

    private String describe(PlaybackException error) {
        int code = error.errorCode;
        if (isFormatError(code)) {
            return "无法识别该直播流格式（m3u8 与 TS 均已尝试失败，可能是加密源、非常规源或链接已失效）";
        }
        String name = error.getErrorCodeName();
        Throwable cause = error.getCause();
        String detail = cause == null ? "" : (cause.getMessage() == null ? "" : cause.getMessage());
        if (detail.length() > 70) {
            detail = detail.substring(0, 70) + "…";
        }
        return TextUtils.isEmpty(detail) ? name : name + " " + detail;
    }

    private int indexOfInstance(List<Channel> list, Channel target) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == target) {
                return i;
            }
        }
        return -1;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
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
