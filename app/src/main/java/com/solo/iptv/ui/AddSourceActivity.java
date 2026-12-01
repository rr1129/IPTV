package com.solo.iptv.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.solo.iptv.R;
import com.solo.iptv.data.ChannelCache;
import com.solo.iptv.data.ChannelRepository;
import com.solo.iptv.data.Prefs;
import com.solo.iptv.data.SourceStore;
import com.solo.iptv.model.Channel;
import com.solo.iptv.model.Source;
import com.solo.iptv.net.LanServer;
import com.solo.iptv.util.HttpText;
import com.solo.iptv.util.M3UParser;
import com.solo.iptv.util.NetUtil;
import com.solo.iptv.util.QrUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 添加 / 编辑直播源。
 * 扫码方式：设备显示二维码，手机扫码后在网页表单里填写地址，提交后直接发送到设备。
 */
public class AddSourceActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "source_id";
    public static final String EXTRA_SCAN = "scan_now";

    private static final Random RANDOM = new Random();

    private EditText etName;
    private EditText etUrl;
    private EditText etContent;
    private TextView tvResult;
    private TextView btnTest;
    private TextView btnSave;
    private ProgressBar pb;

    private Source editing;

    private LanServer shareServer;
    private AlertDialog shareDialog;
    private boolean submittingFromPhone;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_source);

        etName = findViewById(R.id.etName);
        etUrl = findViewById(R.id.etUrl);
        etContent = findViewById(R.id.etContent);
        tvResult = findViewById(R.id.tvTestResult);
        btnTest = findViewById(R.id.btnTest);
        btnSave = findViewById(R.id.btnSave);
        pb = findViewById(R.id.pb);

        String editId = getIntent().getStringExtra(EXTRA_ID);
        if (!TextUtils.isEmpty(editId)) {
            editing = SourceStore.get(this).get(editId);
            if (editing != null) {
                etName.setText(editing.getName());
                if (editing.isLocal()) {
                    etContent.setText(ChannelCache.loadText(this, editing.getId()));
                } else {
                    etUrl.setText(editing.getUrl());
                }
            }
        }

        findViewById(R.id.btnPaste).setOnClickListener(v -> paste());
        findViewById(R.id.btnScan).setOnClickListener(v -> showQrDialog());
        btnTest.setOnClickListener(v -> testParse());
        btnSave.setOnClickListener(v -> save());

        if (getIntent().getBooleanExtra(EXTRA_SCAN, false)) {
            etName.post(this::showQrDialog);
        }
    }

    // ---------------------------------------------------------------- 输入

    private void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) {
            toast("剪贴板为空");
            return;
        }
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            toast("剪贴板为空");
            return;
        }
        CharSequence seq = clip.getItemAt(0).coerceToText(this);
        String text = seq == null ? "" : seq.toString().trim();
        if (text.isEmpty()) {
            toast("剪贴板为空");
            return;
        }
        if (!text.contains("\n") && (text.startsWith("http://") || text.startsWith("https://")
                || text.startsWith("rtsp://") || text.startsWith("rtmp://"))) {
            etUrl.setText(text);
            if (isEmptyName()) {
                etName.setText(deriveName(text));
            }
        } else {
            etContent.setText(text);
        }
        toast("已从剪贴板载入，可直接点“测试解析”");
    }

    /**
     * 设备端显示二维码，手机扫码在网页中填写并提交。
     */
    private void showQrDialog() {
        if (shareDialog != null) {
            shareDialog.show();
            return;
        }
        String ip = NetUtil.localIpv4();
        if (TextUtils.isEmpty(ip)) {
            toast("设备没有连接到局域网（Wi-Fi/有线），无法使用手机扫码输入；可改用“从剪贴板粘贴”");
            return;
        }

        String token = randomToken();
        LanServer server = null;
        int port = 0;
        for (int candidate = 8765; candidate <= 8772; candidate++) {
            LanServer trial = new LanServer(candidate, token, this::onPhoneSubmit);
            if (trial.start()) {
                server = trial;
                port = candidate;
                break;
            }
            trial.stop();
        }
        if (server == null) {
            toast("本地接收服务启动失败，请改用手动输入");
            return;
        }
        shareServer = server;

        final String url = "http://" + ip + ":" + port + "/?t=" + token;
        Bitmap qr = QrUtil.encode(url, dp(220));
        if (qr == null) {
            stopShare();
            toast("二维码生成失败");
            return;
        }

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_qr_share, null, false);
        ImageView ivQr = view.findViewById(R.id.ivQr);
        TextView tvUrl = view.findViewById(R.id.tvUrl);
        ivQr.setImageBitmap(qr);
        tvUrl.setText(url);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        view.findViewById(R.id.btnClose).setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> shareDialog = null);
        shareDialog = dialog;
        dialog.show();
    }

    /**
     * 手机端提交时被调用（在服务线程中执行）。
     */
    private String onPhoneSubmit(Map<String, String> form) {
        String name = form.get("name") == null ? "" : form.get("name").trim();
        String url = form.get("url") == null ? "" : form.get("url").trim();
        String content = form.get("content") == null ? "" : form.get("content").trim();
        if (url.isEmpty() && content.isEmpty()) {
            return LanServer.page("内容为空", "请至少填写直播源地址，或粘贴频道列表内容。", false);
        }

        final String fName = name;
        final String fUrl = url;
        final String fContent = content;
        submittingFromPhone = true;
        runOnUiThread(() -> {
            if (isFinishing()) {
                return;
            }
            if (shareDialog != null) {
                shareDialog.dismiss();
            }
            etName.setText(fName);
            if (!fContent.isEmpty()) {
                etUrl.setText("");
                etContent.setText(fContent);
            } else {
                etContent.setText("");
                etUrl.setText(fUrl);
            }
            toast("手机已提交，正在解析…");
            save();
        });

        return LanServer.page("已提交到设备",
                "设备正在解析这个直播源，稍等会自动打开频道列表。现在可以关闭本页面了。", true);
    }

    // ---------------------------------------------------------------- 解析 / 保存

    private void testParse() {
        final String url = text(etUrl);
        final String content = text(etContent);
        if (url.isEmpty() && content.isEmpty()) {
            toast("请先填写直播源地址，或粘贴频道列表内容");
            return;
        }
        setBusy(true);
        tvResult.setText("解析中…");
        final String ua = Prefs.get(this).getUa();

        new Thread(() -> {
            String message;
            int count = 0;
            try {
                List<Channel> list;
                if (!content.isEmpty()) {
                    list = M3UParser.parse(content, null);
                } else {
                    list = M3UParser.parse(HttpText.fetch(url, ua, 20000), url);
                }
                count = list.size();
                StringBuilder sample = new StringBuilder();
                for (int i = 0; i < Math.min(5, count); i++) {
                    if (i > 0) {
                        sample.append(" / ");
                    }
                    sample.append(list.get(i).getName());
                }
                if (count > 0) {
                    message = "解析到 " + count + " 个频道：" + sample + (count > 5 ? " …" : "");
                } else {
                    message = "没有解析到频道，请检查地址或列表格式";
                }
            } catch (Exception e) {
                message = "解析失败：" + msgOf(e);
            }
            final String finalMessage = message;
            final int finalCount = count;
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                setBusy(false);
                tvResult.setText(finalMessage);
                if (finalCount == 0) {
                    toast(finalMessage);
                }
            });
        }).start();
    }

    private void save() {
        final String url = text(etUrl);
        final String content = text(etContent);
        if (url.isEmpty() && content.isEmpty()) {
            toast("请填写直播源地址，或粘贴频道列表内容");
            return;
        }
        String name = text(etName);
        if (name.isEmpty()) {
            name = deriveName(url);
        }
        final String finalName = name;
        final String id = editing != null ? editing.getId() : UUID.randomUUID().toString();
        final boolean isLocal = !content.isEmpty();
        final String ua = Prefs.get(this).getUa();
        final boolean fromPhone = submittingFromPhone;
        submittingFromPhone = false;

        setBusy(true);
        final String nameForThread = finalName;
        new Thread(() -> {
            List<Channel> list = new ArrayList<>();
            String error = null;
            if (isLocal) {
                ChannelCache.saveText(AddSourceActivity.this, id, content);
                list = M3UParser.parse(content, null);
            } else {
                Source probe = new Source(id, nameForThread, url, false);
                try {
                    list = ChannelRepository.refresh(AddSourceActivity.this, probe, ua);
                } catch (Exception e) {
                    error = msgOf(e);
                }
            }
            final int count = list.size();
            final String finalError = error;
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                setBusy(false);
                if (count == 0 && !fromPhone) {
                    String tip = "没有解析到频道，可能是网络不通或列表格式不支持。";
                    if (finalError != null) {
                        tip = tip + "\n" + finalError;
                    }
                    new AlertDialog.Builder(AddSourceActivity.this)
                            .setTitle("未解析到频道")
                            .setMessage(tip + "\n\n仍要保存这个直播源吗？")
                            .setPositiveButton("仍然保存", (d, w) -> commit(id, finalName, url, isLocal, 0))
                            .setNegativeButton("重新填写", null)
                            .show();
                } else {
                    commit(id, finalName, url, isLocal, count);
                }
            });
        }).start();
    }

    private void commit(String id, String name, String url, boolean local, int count) {
        Source source = new Source(id, name, local ? "" : url, local);
        source.setChannelCount(count);
        source.setUpdatedAt(System.currentTimeMillis());
        if (editing != null) {
            source.setCreatedAt(editing.getCreatedAt());
        }
        SourceStore store = SourceStore.get(this);
        store.save(source);
        if (editing == null) {
            // 新加的源直接启用，省得再加一步“切换”
            store.setActive(id);
        } else if (store.active() == null) {
            store.setActive(id);
        }
        toast(count > 0
                ? (editing == null ? "已添加并启用：" : "已保存：") + name + "（" + count + " 个频道）"
                : (editing == null ? "已添加并启用：" : "已保存：") + name);
        setResult(RESULT_OK);
        finish();
    }

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopShare();
    }

    private void stopShare() {
        shareDialog = null;
        if (shareServer != null) {
            shareServer.stop();
            shareServer = null;
        }
    }

    // ---------------------------------------------------------------- 小工具

    private void setBusy(boolean busy) {
        pb.setVisibility(busy ? View.VISIBLE : View.GONE);
        btnTest.setEnabled(!busy);
        btnSave.setEnabled(!busy);
        btnTest.setAlpha(busy ? 0.6f : 1f);
        btnSave.setAlpha(busy ? 0.6f : 1f);
    }

    private boolean isEmptyName() {
        return text(etName).isEmpty();
    }

    private String text(EditText et) {
        return et.getText().toString().trim();
    }

    private String deriveName(String url) {
        if (!TextUtils.isEmpty(url)) {
            try {
                String host = new java.net.URL(url.trim()).getHost();
                if (!TextUtils.isEmpty(host)) {
                    return host;
                }
            } catch (Exception ignored) {
            }
        }
        return "我的直播源";
    }

    private String randomToken() {
        String chars = "abcdefghijkmnpqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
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
