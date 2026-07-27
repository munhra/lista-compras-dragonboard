package br.com.dragonboard.listacompras.network;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

public final class NetworkAddressResolver {
    private NetworkAddressResolver() { }

    public static String findLocalIpv4Address() {
        try {
            Enumeration<NetworkInterface> available = NetworkInterface.getNetworkInterfaces();
            if (available == null) return null;
            List<NetworkInterface> interfaces = Collections.list(available);
            String fallback = null;
            for (NetworkInterface network : interfaces) {
                if (!network.isUp() || network.isLoopback()) continue;
                Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) continue;
                    String host = address.getHostAddress();
                    String name = network.getName() == null ? "" :
                            network.getName().toLowerCase(Locale.ROOT);
                    if (name.startsWith("wlan") || name.startsWith("eth")) return host;
                    if (address.isSiteLocalAddress() && fallback == null) fallback = host;
                }
            }
            return fallback;
        } catch (SocketException ignored) {
            return null;
        }
    }
}
