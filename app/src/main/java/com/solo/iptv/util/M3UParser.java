package com.solo.iptv.util;

import com.solo.iptv.model.Channel;

import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 频道列表解析，兼容常见几种格式：
 * 1) 标准 M3U：`#EXTINF:-1 tvg-name="..." group-title="...",频道名` + 下一行地址
 * 2) 纯文本：`频道名,http://...` 或 `频道名 http://...` 或只有地址
 * 3) 带分组标记：`央视,#genre#`
 * 4) 单个 m3u8 / ts 直播流地址（当作一个频道）
 */
public final class M3UParser {

    private static final Pattern ATTR = Pattern.compile("([A-Za-z0-9_\\-]+)=\"([^\"]*)\"");

    private static final String[] SCHEMES = {
            "http://", "https://", "rtmp://", "rtsp://", "rtp://", "udp://", "mms://", "file://"
    };

    public static final String DEFAULT_GROUP = "未分组";

    private M3UParser() {
    }

    public static List<Channel> parse(String content, String baseUrl) {
        List<Channel> result = new ArrayList<>();
        if (content == null) {
            return result;
        }
        String text = content.replace("\r\n", "\n").replace('\r', '\n');
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        text = text.trim();
        if (text.isEmpty()) {
            return result;
        }

        // 拉取到的内容带 #EXT-X- 标签，说明这条地址本身就是一条 m3u8 直播流（不是频道列表）
        if (baseUrl != null && !baseUrl.isEmpty() && text.contains("#EXT-X-")) {
            result.add(new Channel(guessName(baseUrl), baseUrl, DEFAULT_GROUP, null));
            return result;
        }

        String pendingName = null;
        String pendingGroup = null;
        String pendingLogo = null;
        String currentGroup = null;
        int autoIndex = 0;

        for (String rawLine : text.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("#EXTM3U")) {
                continue;
            }
            if (line.startsWith("#EXTINF")) {
                pendingName = null;
                pendingGroup = null;
                pendingLogo = null;
                Matcher m = ATTR.matcher(line);
                while (m.find()) {
                    String key = m.group(1).toLowerCase(Locale.US);
                    String value = m.group(2).trim();
                    if (value.isEmpty()) {
                        continue;
                    }
                    if ("tvg-name".equals(key) || "name".equals(key)) {
                        pendingName = value;
                    } else if ("group-title".equals(key)) {
                        pendingGroup = value;
                    } else if ("tvg-logo".equals(key) || "logo".equals(key)) {
                        pendingLogo = value;
                    }
                }
                int comma = line.lastIndexOf(',');
                if (comma >= 0 && comma < line.length() - 1) {
                    String displayName = line.substring(comma + 1).trim();
                    if (!displayName.isEmpty()) {
                        pendingName = displayName;
                    }
                }
                continue;
            }
            if (line.startsWith("#EXTGRP:")) {
                pendingGroup = line.substring(8).trim();
                continue;
            }
            if (line.startsWith("#") && !line.contains("#genre#")) {
                continue;
            }
            if (line.contains("#genre#")) {
                int comma = line.indexOf(',');
                String group = comma >= 0 ? line.substring(0, comma) : line.replace("#genre#", "");
                group = group.trim();
                if (!group.isEmpty()) {
                    currentGroup = group;
                }
                continue;
            }

            String lower = line.toLowerCase(Locale.US);
            int schemeAt = -1;
            for (String scheme : SCHEMES) {
                int idx = lower.indexOf(scheme);
                if (idx >= 0 && (schemeAt < 0 || idx < schemeAt)) {
                    schemeAt = idx;
                }
            }

            String url;
            String name = null;
            if (schemeAt > 0) {
                String prefix = line.substring(0, schemeAt);
                name = cleanName(prefix);
                url = line.substring(schemeAt).trim();
            } else if (schemeAt == 0) {
                url = line;
            } else {
                // 相对地址（M3U 常见）
                if (baseUrl == null || baseUrl.isEmpty()) {
                    continue;
                }
                url = resolve(baseUrl, line);
                if (url == null) {
                    continue;
                }
            }

            while (url.endsWith(",")) {
                url = url.substring(0, url.length() - 1).trim();
            }
            if (url.isEmpty()) {
                continue;
            }

            String finalName = pendingName;
            if (finalName == null || finalName.isEmpty()) {
                finalName = name;
            }
            if (finalName == null || finalName.isEmpty()) {
                finalName = guessName(url);
            }
            if (finalName == null || finalName.isEmpty()) {
                autoIndex++;
                finalName = "频道 " + autoIndex;
            }

            String finalGroup = pendingGroup;
            if (finalGroup == null || finalGroup.isEmpty()) {
                finalGroup = currentGroup;
            }
            if (finalGroup == null || finalGroup.isEmpty()) {
                finalGroup = DEFAULT_GROUP;
            }

            result.add(new Channel(finalName.trim(), url, finalGroup.trim(), pendingLogo));
            pendingName = null;
            pendingGroup = null;
            pendingLogo = null;
        }

        // 整个文件没有频道结构，但地址本身就是一条流
        if (result.isEmpty() && baseUrl != null && !baseUrl.isEmpty() && looksLikeStream(baseUrl)) {
            result.add(new Channel(guessName(baseUrl), baseUrl, DEFAULT_GROUP, null));
        }
        return result;
    }

    private static boolean looksLikeStream(String url) {
        String lower = url.toLowerCase(Locale.US);
        return lower.endsWith(".m3u8") || lower.endsWith(".ts") || lower.endsWith(".flv")
                || lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.contains(".m3u8?");
    }

    private static String cleanName(String raw) {
        if (raw == null) {
            return null;
        }
        String name = raw.trim();
        while (name.length() > 0) {
            char c = name.charAt(name.length() - 1);
            if (c == ',' || c == '|' || c == '=' || c == ':' || c == '\t' || Character.isWhitespace(c)) {
                name = name.substring(0, name.length() - 1).trim();
            } else {
                break;
            }
        }
        if (name.startsWith("\\")) {
            name = name.substring(1).trim();
        }
        return name;
    }

    private static String resolve(String baseUrl, String relative) {
        try {
            return new URL(new URL(baseUrl), relative).toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static String guessName(String url) {
        if (url == null) {
            return null;
        }
        String value = url;
        int query = value.indexOf('?');
        if (query > 0) {
            value = value.substring(0, query);
        }
        int slash = value.lastIndexOf('/');
        String name = slash >= 0 ? value.substring(slash + 1) : value;
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        try {
            name = URLDecoder.decode(name, "UTF-8");
        } catch (Exception ignored) {
        }
        return name.trim();
    }
}
