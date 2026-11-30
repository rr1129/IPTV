package com.solo.iptv.model;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 单个频道。
 */
public class Channel {

    private String name;
    private String url;
    private String group;
    private String logo;

    public Channel() {
    }

    public Channel(String name, String url, String group, String logo) {
        this.name = name;
        this.url = url;
        this.group = group;
        this.logo = logo;
    }

    public String getName() {
        return name == null ? "" : name;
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

    public String getGroup() {
        return group == null || group.isEmpty() ? "未分组" : group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public String getLogo() {
        return logo == null ? "" : logo;
    }

    public void setLogo(String logo) {
        this.logo = logo;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("n", getName());
        o.put("u", getUrl());
        o.put("g", getGroup());
        o.put("l", getLogo());
        return o;
    }

    public static Channel fromJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        return new Channel(o.optString("n"), o.optString("u"), o.optString("g"), o.optString("l"));
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof Channel)) {
            return false;
        }
        Channel c = (Channel) obj;
        return getName().equals(c.getName()) && getUrl().equals(c.getUrl());
    }

    @Override
    public int hashCode() {
        return (getName() + getUrl()).hashCode();
    }
}
