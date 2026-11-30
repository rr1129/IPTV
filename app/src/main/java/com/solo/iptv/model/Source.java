package com.solo.iptv.model;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 一个直播源。两种形态：
 * 1) 在线订阅 URL（url 非空，local=false）；
 * 2) 本地粘贴的频道列表内容（存文本文件，local=true）。
 */
public class Source {

    private String id;
    private String name;
    private String url;
    private boolean local;
    private long createdAt;
    private long updatedAt;
    private int channelCount;

    public Source() {
    }

    public Source(String id, String name, String url, boolean local) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.local = local;
        this.createdAt = System.currentTimeMillis();
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id == null ? "" : id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name == null || name.isEmpty() ? "未命名直播源" : name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUrl() {
        return url == null ? "" : url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public boolean isLocal() {
        return local;
    }

    public void setLocal(boolean local) {
        this.local = local;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public int getChannelCount() {
        return channelCount;
    }

    public void setChannelCount(int channelCount) {
        this.channelCount = channelCount;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", getId());
        o.put("name", getName());
        o.put("url", getUrl());
        o.put("local", local);
        o.put("created", createdAt);
        o.put("updated", updatedAt);
        o.put("count", channelCount);
        return o;
    }

    public static Source fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        Source s = new Source();
        s.setId(o.optString("id"));
        s.setName(o.optString("name"));
        s.setUrl(o.optString("url"));
        s.setLocal(o.optBoolean("local"));
        s.setCreatedAt(o.optLong("created"));
        s.setUpdatedAt(o.optLong("updated"));
        s.setChannelCount(o.optInt("count"));
        return s;
    }
}
