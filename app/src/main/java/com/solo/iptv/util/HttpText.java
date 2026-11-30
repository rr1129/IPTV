package com.solo.iptv.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * 拉取直播源文本：手动跟随重定向、限制体积、自动识别 UTF-8 / GBK 编码。
 * 国内不少 IPTV 列表是 GBK 编码，直接按 UTF-8 读会乱码。
 */
public final class HttpText {

    private static final int MAX_BYTES = 20 * 1024 * 1024;

    private HttpText() {
    }

    public static String fetch(String url, String userAgent, int timeoutMs) throws IOException {
        String current = url == null ? "" : url.trim();
        if (current.isEmpty()) {
            throw new IOException("地址为空");
        }
        String ua = (userAgent == null || userAgent.trim().isEmpty())
                ? "VLC/3.0.18 LibVLC/3.0.18" : userAgent.trim();

        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(current);
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("User-Agent", ua);
                conn.setRequestProperty("Accept", "*/*");
                conn.setRequestProperty("Accept-Encoding", "identity");
                conn.setRequestProperty("Connection", "close");

                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.isEmpty()) {
                        throw new IOException("重定向地址缺失（HTTP " + code + "）");
                    }
                    current = new URL(u, location).toString();
                    continue;
                }
                if (code < 200 || code >= 300) {
                    throw new IOException("HTTP " + code);
                }

                String contentType = conn.getContentType();
                InputStream in = conn.getInputStream();
                byte[] data = readAll(in);
                return decode(data, contentType);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        throw new IOException("重定向次数过多");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int len;
        while ((len = in.read(buf)) != -1) {
            total += len;
            if (total > MAX_BYTES) {
                throw new IOException("直播源文件过大");
            }
            out.write(buf, 0, len);
        }
        return out.toByteArray();
    }

    private static String decode(byte[] data, String contentType) {
        String charset = parseCharset(contentType);
        if (charset != null) {
            try {
                return new String(data, charset);
            } catch (Exception ignored) {
            }
        }
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return decoder.decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(data, Charset.forName("GB18030"));
            } catch (Exception ignored) {
                return new String(data, StandardCharsets.UTF_8);
            }
        }
    }

    private static String parseCharset(String contentType) {
        if (contentType == null) {
            return null;
        }
        String lower = contentType.toLowerCase();
        int idx = lower.indexOf("charset=");
        if (idx < 0) {
            return null;
        }
        String cs = contentType.substring(idx + 8).trim();
        int semi = cs.indexOf(';');
        if (semi >= 0) {
            cs = cs.substring(0, semi);
        }
        cs = cs.replace("\"", "").trim();
        if (cs.isEmpty()) {
            return null;
        }
        try {
            Charset.forName(cs);
            return cs;
        } catch (Exception e) {
            return null;
        }
    }
}
