package com.solo.iptv.util;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.List;

/**
 * 取设备在局域网内的 IPv4 地址，用于生成手机可访问的二维码地址。
 */
public final class NetUtil {

    private NetUtil() {
    }

    public static String localIpv4() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                List<InetAddress> addresses = Collections.list(ni.getInetAddresses());
                for (InetAddress address : addresses) {
                    if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) {
                        continue;
                    }
                    String name = ni.getName() == null ? "" : ni.getName().toLowerCase();
                    String ip = address.getHostAddress();
                    if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("eth")
                            || name.startsWith("en") || name.startsWith("wl")) {
                        return ip;
                    }
                    if (fallback == null) {
                        fallback = ip;
                    }
                }
            }
        } catch (SocketException ignored) {
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
