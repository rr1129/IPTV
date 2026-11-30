package com.solo.iptv.net;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 极简局域网 HTTP 服务：电视显示二维码 -> 手机扫码打开表单 -> 提交后回调设备添加直播源。
 * 只依赖 JDK，无需第三方库；token 校验避免同网段他人误写。
 */
public class LanServer {

    public interface Handler {
        /**
         * 手机提交表单时回调；返回值会作为网页内容回给手机。
         */
        String onSubmit(Map<String, String> form);
    }

    private static final int MAX_BODY = 512 * 1024;

    private final int port;
    private final String token;
    private final Handler handler;
    private final ExecutorService workers = Executors.newFixedThreadPool(2);

    private ServerSocket serverSocket;
    private volatile boolean running;
    private Thread acceptThread;

    public LanServer(int port, String token, Handler handler) {
        this.port = port;
        this.token = token == null ? "" : token;
        this.handler = handler;
    }

    public int getPort() {
        return port;
    }

    public boolean start() {
        try {
            serverSocket = new ServerSocket(port, 8, InetAddress.getByName("0.0.0.0"));
        } catch (Exception e) {
            serverSocket = null;
            return false;
        }
        running = true;
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (running) {
                    try {
                        final Socket socket = serverSocket.accept();
                        workers.execute(new Runnable() {
                            @Override
                            public void run() {
                                handle(socket);
                            }
                        });
                    } catch (IOException e) {
                        break;
                    } catch (Exception e) {
                        break;
                    }
                }
            }
        }, "iptv-lan-server");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return true;
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        serverSocket = null;
        workers.shutdownNow();
    }

    // ---------------------------------------------------------------- HTTP

    private void handle(Socket socket) {
        try {
            socket.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String target = parts.length > 1 ? parts[1] : "/";

            int contentLength = 0;
            while (true) {
                String line = readLine(in);
                if (line == null || line.isEmpty()) {
                    break;
                }
                if (line.toLowerCase().startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(line.substring(15).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            String body = "";
            if ("POST".equals(method) && contentLength > 0 && contentLength <= MAX_BODY) {
                body = readBody(in, contentLength);
            }

            int q = target.indexOf('?');
            String route = q >= 0 ? target.substring(0, q) : target;
            Map<String, String> query = parse(q >= 0 ? target.substring(q + 1) : "");
            Map<String, String> form = parse(body);

            int status = 200;
            String html;
            if ("/".equals(route) || "/index.html".equals(route)) {
                if (!token.equals(query.get("t"))) {
                    status = 403;
                    html = page("链接已失效", "二维码已过期，请在电视上重新生成后扫码。", false);
                } else {
                    html = formPage(query.get("t"));
                }
            } else if ("/submit".equals(route) && "POST".equals(method)) {
                if (!token.equals(form.get("t"))) {
                    status = 403;
                    html = page("链接已失效", "请在电视上重新生成二维码后扫码。", false);
                } else if (handler == null) {
                    status = 500;
                    html = page("提交失败", "设备端未就绪，请重试。", false);
                } else {
                    html = handler.onSubmit(form);
                }
            } else if ("/favicon.ico".equals(route)) {
                status = 404;
                html = "";
            } else {
                status = 404;
                html = page("页面不存在", "请重新扫码访问。", false);
            }

            respond(socket.getOutputStream(), status, html);
        } catch (Exception ignored) {
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                break;
            }
            if (c != '\r') {
                buffer.write(c);
            }
            if (buffer.size() > 8192) {
                break;
            }
        }
        if (c == -1 && buffer.size() == 0) {
            return null;
        }
        return buffer.toString("UTF-8");
    }

    private static String readBody(InputStream in, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(data, offset, length - offset);
            if (read < 0) {
                break;
            }
            offset += read;
        }
        return new String(data, 0, offset, "UTF-8");
    }

    private static void respond(OutputStream out, int status, String html) throws IOException {
        byte[] body = html == null ? new byte[0] : html.getBytes("UTF-8");
        StringBuilder head = new StringBuilder();
        head.append("HTTP/1.1 ").append(status).append(status == 200 ? " OK" : " ERROR").append("\r\n");
        head.append("Content-Type: text/html; charset=utf-8\r\n");
        head.append("Content-Length: ").append(body.length).append("\r\n");
        head.append("Cache-Control: no-store\r\n");
        head.append("Connection: close\r\n\r\n");
        out.write(head.toString().getBytes("UTF-8"));
        out.write(body);
        out.flush();
    }

    public static Map<String, String> parse(String text) {
        Map<String, String> map = new HashMap<>();
        if (text == null || text.isEmpty()) {
            return map;
        }
        for (String pair : text.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            try {
                map.put(URLDecoder.decode(key, "UTF-8"), URLDecoder.decode(value, "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    // ---------------------------------------------------------------- 页面

    public static String formPage(String token) {
        String t = escape(token);
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>IPTV · 添加直播源</title><style>"
                + "body{margin:0;background:#0d1117;color:#e6edf3;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif}"
                + ".card{max-width:560px;margin:0 auto;padding:26px 20px 40px}"
                + "h1{font-size:20px;margin:6px 0 8px}p.tip{color:#9aa7b4;font-size:13px;line-height:1.7;margin:0 0 14px}"
                + "label{display:block;font-size:13px;color:#9aa7b4;margin:16px 0 6px}"
                + "input,textarea{width:100%;box-sizing:border-box;background:#1a2330;border:1px solid #253041;color:#e6edf3;"
                + "border-radius:10px;padding:12px;font-size:15px;outline:none}"
                + "textarea{min-height:150px;font-family:ui-monospace,Menlo,monospace;font-size:13px}"
                + "button{width:100%;margin-top:24px;background:#3b82f6;border:0;color:#fff;font-size:16px;padding:15px;border-radius:12px}"
                + ".foot{color:#9aa7b4;font-size:12px;margin-top:18px;line-height:1.7}"
                + "</style></head><body><div class=\"card\">"
                + "<h1>IPTV · 添加直播源</h1>"
                + "<p class=\"tip\">填写直播源地址，或直接粘贴 M3U / TXT 频道列表内容，提交后会发送到电视端解析。</p>"
                + "<form method=\"post\" action=\"/submit\">"
                + "<input type=\"hidden\" name=\"t\" value=\"" + t + "\">"
                + "<label>名称（可留空）</label>"
                + "<input name=\"name\" placeholder=\"例如 家庭直播源\">"
                + "<label>直播源地址</label>"
                + "<input name=\"url\" placeholder=\"http://example.com/tv.m3u\" inputmode=\"url\" autocapitalize=\"off\" autocorrect=\"off\">"
                + "<label>或粘贴频道列表内容</label>"
                + "<textarea name=\"content\" placeholder=\"#EXTM3U&#10;#EXTINF:-1 group-title=&quot;央视&quot;,CCTV-1&#10;http://...\"></textarea>"
                + "<button type=\"submit\">提交到电视</button></form>"
                + "<p class=\"foot\">手机与电视需连同一个 Wi-Fi。若页面打不开，请确认路由器未开启「AP 隔离 / 访客网络隔离」，"
                + "或在手机浏览器直接输入二维码下方显示的地址。</p>"
                + "</div></body></html>";
    }

    public static String page(String title, String message, boolean success) {
        String color = success ? "#22d3a6" : "#f97316";
        String icon = success ? "✓" : "!";
        return "<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>IPTV</title><style>"
                + "body{margin:0;background:#0d1117;color:#e6edf3;font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif}"
                + ".card{max-width:520px;margin:0 auto;padding:56px 24px;text-align:center}"
                + ".badge{display:inline-block;width:54px;height:54px;line-height:54px;border-radius:27px;font-size:26px;"
                + "background:" + color + ";color:#0d1117;font-weight:bold}"
                + "h1{font-size:19px;margin:18px 0 8px}p{color:#9aa7b4;font-size:14px;line-height:1.8;margin:0}"
                + "a{display:inline-block;margin-top:26px;color:#3b82f6;font-size:14px;text-decoration:none}"
                + "</style></head><body><div class=\"card\">"
                + "<div class=\"badge\">" + icon + "</div>"
                + "<h1>" + escape(title) + "</h1>"
                + "<p>" + escape(message) + "</p>"
                + "<a href=\"javascript:history.back()\">返回继续填写</a>"
                + "</div></body></html>";
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
