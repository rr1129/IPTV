package com.solo.iptv.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.solo.iptv.R;
import com.solo.iptv.model.Source;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 直播源列表适配器。
 */
public class SourceAdapter extends RecyclerView.Adapter<SourceAdapter.VH> {

    public interface Listener {
        void onEnable(Source source);

        void onEdit(Source source);

        void onDelete(Source source);
    }

    private List<Source> data = new ArrayList<>();
    private String activeId = "";
    private final Listener listener;
    private final SimpleDateFormat format = new SimpleDateFormat("MM-dd HH:mm", Locale.US);

    public SourceAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setData(List<Source> list, String activeId) {
        this.data = list == null ? new ArrayList<Source>() : list;
        this.activeId = activeId == null ? "" : activeId;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_source, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        final Source source = data.get(position);
        boolean active = source.getId().equals(activeId);

        holder.tvName.setText(source.getName());
        holder.tvBadge.setVisibility(active ? View.VISIBLE : View.GONE);
        holder.tvUrl.setText(source.isLocal() ? "本地粘贴的频道列表内容" : source.getUrl());
        holder.tvEnable.setText(active ? "使用中" : "启用");
        holder.tvEnable.setAlpha(active ? 0.5f : 1f);
        holder.tvEnable.setEnabled(!active);

        if (source.getChannelCount() > 0) {
            holder.tvMeta.setText(source.getChannelCount() + " 个频道 · 更新 "
                    + format.format(new Date(source.getUpdatedAt())));
        } else {
            holder.tvMeta.setText("尚未解析频道");
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null && !source.getId().equals(activeId)) {
                listener.onEnable(source);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onEdit(source);
            }
            return true;
        });
        holder.tvEnable.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEnable(source);
            }
        });
        holder.tvEdit.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEdit(source);
            }
        });
        holder.tvDelete.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDelete(source);
            }
        });
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName;
        TextView tvBadge;
        TextView tvUrl;
        TextView tvMeta;
        TextView tvEnable;
        TextView tvEdit;
        TextView tvDelete;

        VH(View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvBadge = itemView.findViewById(R.id.tvBadge);
            tvUrl = itemView.findViewById(R.id.tvUrl);
            tvMeta = itemView.findViewById(R.id.tvMeta);
            tvEnable = itemView.findViewById(R.id.tvEnable);
            tvEdit = itemView.findViewById(R.id.tvEdit);
            tvDelete = itemView.findViewById(R.id.tvDelete);
        }
    }
}
