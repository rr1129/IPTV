package com.solo.iptv.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.solo.iptv.R;
import com.solo.iptv.data.ChannelCache;
import com.solo.iptv.data.SourceStore;
import com.solo.iptv.model.Source;

import java.util.ArrayList;
import java.util.List;

/**
 * 直播源管理：启用 / 编辑 / 删除 / 新增。启用后立即返回列表页生效。
 */
public class SourceActivity extends AppCompatActivity implements SourceAdapter.Listener {

    private static final int REQ_ADD = 3001;

    private SourceAdapter adapter;
    private TextView tvTitle;
    private TextView tvEmpty;
    private List<Source> data = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_source);

        tvTitle = findViewById(R.id.tvTitle);
        tvEmpty = findViewById(R.id.tvEmpty);
        RecyclerView rvSources = findViewById(R.id.rvSources);
        adapter = new SourceAdapter(this);
        rvSources.setLayoutManager(new LinearLayoutManager(this));
        rvSources.setAdapter(adapter);

        findViewById(R.id.tvAdd).setOnClickListener(v -> openAdd());
        refreshList();
    }

    private void refreshList() {
        SourceStore store = SourceStore.get(this);
        data = store.list();
        Source active = store.active();
        adapter.setData(data, active == null ? "" : active.getId());
        tvTitle.setText("直播源管理 · " + data.size() + " 个");
        tvEmpty.setVisibility(data.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openAdd() {
        startActivityForResult(new Intent(this, AddSourceActivity.class), REQ_ADD);
    }

    @Override
    public void onEnable(Source source) {
        SourceStore.get(this).setActive(source.getId());
        setResult(RESULT_OK);
        refreshList();
        toast("已切换为：" + source.getName());
    }

    @Override
    public void onEdit(Source source) {
        Intent intent = new Intent(this, AddSourceActivity.class);
        intent.putExtra(AddSourceActivity.EXTRA_ID, source.getId());
        startActivityForResult(intent, REQ_ADD);
    }

    @Override
    public void onDelete(final Source source) {
        new AlertDialog.Builder(this)
                .setTitle("删除直播源")
                .setMessage("确定删除“" + source.getName() + "”吗？")
                .setPositiveButton("删除", (dialog, which) -> {
                    SourceStore.get(this).delete(source.getId());
                    ChannelCache.delete(this, source.getId());
                    setResult(RESULT_OK);
                    refreshList();
                    toast("已删除");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ADD && resultCode == RESULT_OK) {
            setResult(RESULT_OK);
            refreshList();
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
