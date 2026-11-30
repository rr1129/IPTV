package com.solo.iptv.data;

import android.content.Context;
import android.text.TextUtils;

import com.solo.iptv.model.Channel;
import com.solo.iptv.model.Source;
import com.solo.iptv.util.HttpText;
import com.solo.iptv.util.M3UParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 频道列表读取 / 在线刷新。
 */
public class ChannelRepository {

    private ChannelRepository() {
    }

    /**
     * 优先读缓存；没有缓存时（本地粘贴的源）解析文本。
     */
    public static List<Channel> load(Context c, Source s) {
        if (s == null) {
            return new ArrayList<>();
        }
        List<Channel> cached = ChannelCache.loadChannels(c, s.getId());
        if (!cached.isEmpty()) {
            return cached;
        }
        if (s.isLocal()) {
            String text = ChannelCache.loadText(c, s.getId());
            if (!TextUtils.isEmpty(text)) {
                List<Channel> list = M3UParser.parse(text, null);
                if (!list.isEmpty()) {
                    ChannelCache.saveChannels(c, s.getId(), list);
                    return list;
                }
            }
        }
        return cached;
    }

    /**
     * 从在线地址拉取并解析，成功后写入缓存。
     */
    public static List<Channel> refresh(Context c, Source s, String userAgent) throws IOException {
        if (s == null || TextUtils.isEmpty(s.getUrl())) {
            throw new IOException("该直播源没有在线地址");
        }
        String content = HttpText.fetch(s.getUrl(), userAgent, 20000);
        List<Channel> list = M3UParser.parse(content, s.getUrl());
        if (list.isEmpty()) {
            throw new IOException("未解析到频道，请检查直播源地址或格式");
        }
        ChannelCache.saveChannels(c, s.getId(), list);
        return list;
    }
}
