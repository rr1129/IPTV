package com.solo.iptv.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.solo.iptv.R;
import com.solo.iptv.model.Channel;
import com.solo.iptv.util.LogoLoader;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 频道列表适配器，支撑两种条目：频道网格 / 播放页悬浮面板（紧凑）。
 */
public class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.VH> {

    public interface Listener {
        void onChannelClick(Channel channel, int position);

        void onChannelLongClick(Channel channel, int position);
    }

    private final boolean compact;
    private final Listener listener;

    private List<Channel> data = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();

    public ChannelAdapter(boolean compact, Listener listener) {
        this.compact = compact;
        this.listener = listener;
    }

    public void setData(List<Channel> list, Set<String> favs) {
        this.data = list == null ? new ArrayList<Channel>() : list;
        this.favorites = favs == null ? new HashSet<String>() : favs;
        notifyDataSetChanged();
    }

    public List<Channel> getData() {
        return data;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = compact ? R.layout.item_channel_compact : R.layout.item_channel;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new VH(view, compact);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        final Channel channel = data.get(position);
        holder.tvName.setText(channel.getName());

        if (holder.tvGroup != null) {
            holder.tvGroup.setText(channel.getGroup());
        }
        holder.tvStar.setVisibility(favorites.contains(channel.getName()) ? View.VISIBLE : View.GONE);

        if (holder.ivLogo != null) {
            LogoLoader.load(holder.itemView.getContext(), holder.ivLogo, channel.getLogo());
        }

        final int pos = holder.getAdapterPosition();
        holder.itemView.setOnClickListener(v -> {
            if (listener != null && pos != RecyclerView.NO_POSITION) {
                listener.onChannelClick(channel, pos);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onChannelLongClick(channel, pos);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName;
        TextView tvGroup;
        TextView tvStar;
        ImageView ivLogo;

        VH(View itemView, boolean compact) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvStar = itemView.findViewById(R.id.tvStar);
            if (!compact) {
                tvGroup = itemView.findViewById(R.id.tvGroup);
                ivLogo = itemView.findViewById(R.id.ivLogo);
            }
        }
    }
}
