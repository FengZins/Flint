package mcs.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 实现的 UPnP IGD 端口映射（SSDP 发现 + SOAP 调用）。
 */
public final class Upnp {
    public record Mapping(String externalIp, int externalPort) {
    }

    private static final String SSDP_ADDR = "239.255.255.250";
    private static final int SSDP_PORT = 1900;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private Upnp() {
    }

    /**
     * 取本机局域网 IPv4（优先 192.168 / 10 / 172.16-31 网段）。
     */
    public static String localIp() {
        List<String> all = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a.isLoopbackAddress() || !(a instanceof java.net.Inet4Address)) {
                        continue;
                    }
                    String ip = a.getHostAddress();
                    if (ip.startsWith("169.254.")) {
                        continue;
                    }
                    all.add(ip);
                }
            }
        } catch (Exception ignored) {
        }
        for (String ip : all) {
            if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                return ip;
            }
        }
        return all.isEmpty() ? "127.0.0.1" : all.get(0);
    }

    /**
     * 查询公网 IP（第三方服务，仅用于展示）。
     */
    public static String publicIp() throws IOException, InterruptedException {
        try {
            String ip = Downloader.getString("https://api.ipify.org").trim();
            if (ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                return ip;
            }
        } catch (IOException ignored) {
        }
        String ip = Downloader.getString("https://ifconfig.me/ip").trim();
        if (ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return ip;
        }
        throw new IOException("无法获取公网 IP");
    }

    private record Gateway(String controlUrl, String serviceType) {
    }

    public static Mapping addPortMapping(int externalPort, String internalIp, int internalPort, String desc)
            throws IOException, InterruptedException {
        Gateway gw = findGateway();
        String body = "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body><u:AddPortMapping xmlns:u=\"" + gw.serviceType() + "\">"
                + "<NewRemoteHost></NewRemoteHost>"
                + "<NewExternalPort>" + externalPort + "</NewExternalPort>"
                + "<NewProtocol>TCP</NewProtocol>"
                + "<NewInternalPort>" + internalPort + "</NewInternalPort>"
                + "<NewInternalClient>" + internalIp + "</NewInternalClient>"
                + "<NewEnabled>1</NewEnabled>"
                + "<NewPortMappingDescription>" + escapeXml(desc) + "</NewPortMappingDescription>"
                + "<NewLeaseDuration>0</NewLeaseDuration>"
                + "</u:AddPortMapping></s:Body></s:Envelope>";
        soap(gw, "AddPortMapping", body);
        String ext = "未知";
        try {
            ext = externalIp(gw);
        } catch (Exception ignored) {
        }
        return new Mapping(ext, externalPort);
    }

    public static void deletePortMapping(int externalPort) throws IOException, InterruptedException {
        Gateway gw = findGateway();
        String body = "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body><u:DeletePortMapping xmlns:u=\"" + gw.serviceType() + "\">"
                + "<NewRemoteHost></NewRemoteHost>"
                + "<NewExternalPort>" + externalPort + "</NewExternalPort>"
                + "<NewProtocol>TCP</NewProtocol>"
                + "</u:DeletePortMapping></s:Body></s:Envelope>";
        soap(gw, "DeletePortMapping", body);
    }

    private static String externalIp(Gateway gw) throws IOException, InterruptedException {
        String body = "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body><u:GetExternalIPAddress xmlns:u=\"" + gw.serviceType() + "\"></u:GetExternalIPAddress></s:Body></s:Envelope>";
        String resp = soap(gw, "GetExternalIPAddress", body);
        Matcher m = Pattern.compile("<NewExternalIPAddress>([^<]*)</NewExternalIPAddress>", Pattern.CASE_INSENSITIVE).matcher(resp);
        if (m.find() && !m.group(1).isBlank()) {
            return m.group(1).trim();
        }
        return "未知";
    }

    private static String soap(Gateway gw, String action, String body) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(gw.controlUrl()))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "text/xml; charset=\"utf-8\"")
                .header("SOAPACTION", "\"" + gw.serviceType() + "#" + action + "\"")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() / 100 != 2) {
            String err = "";
            Matcher m = Pattern.compile("<errorCode>(\\d+)</errorCode>").matcher(res.body());
            if (m.find()) {
                err = "（UPnP 错误 " + m.group(1) + "，可能是端口已被映射或路由器不允许）";
            }
            throw new IOException("路由器拒绝了端口映射请求" + err);
        }
        return res.body();
    }

    private static Gateway findGateway() throws IOException, InterruptedException {
        Set<String> locations = discoverLocations();
        if (locations.isEmpty()) {
            throw new IOException("没有发现支持 UPnP 的路由器：请在路由器后台开启 UPnP 后重试，或改用 FRP 穿透");
        }
        Exception last = null;
        for (String loc : locations) {
            try {
                String xml = Downloader.getString(loc);
                Gateway gw = parseGateway(loc, xml);
                if (gw != null) {
                    return gw;
                }
            } catch (Exception e) {
                last = e;
            }
        }
        throw new IOException("找到了 UPnP 设备，但没有可用的 WAN 端口映射服务"
                + (last != null ? "（" + last.getMessage() + "）" : ""));
    }

    private static Set<String> discoverLocations() {
        Set<String> locations = new LinkedHashSet<>();
        String msg = "M-SEARCH * HTTP/1.1\r\n"
                + "HOST: " + SSDP_ADDR + ":" + SSDP_PORT + "\r\n"
                + "MAN: \"ssdp:discover\"\r\n"
                + "MX: 2\r\n"
                + "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n";
        try (DatagramSocket sock = new DatagramSocket(new InetSocketAddress(0))) {
            sock.setSoTimeout(900);
            byte[] data = msg.getBytes(StandardCharsets.UTF_8);
            InetAddress group = InetAddress.getByName(SSDP_ADDR);
            for (int i = 0; i < 2; i++) {
                sock.send(new DatagramPacket(data, data.length, group, SSDP_PORT));
            }
            long deadline = System.currentTimeMillis() + 2600;
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < deadline) {
                try {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    sock.receive(p);
                    String resp = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                    Matcher m = Pattern.compile("(?im)^location:\\s*(\\S+)\\s*$").matcher(resp);
                    if (m.find()) {
                        locations.add(m.group(1).trim());
                    }
                } catch (SocketTimeoutException e) {
                    // 继续等到超时
                }
            }
        } catch (Exception ignored) {
        }
        return locations;
    }

    private static Gateway parseGateway(String location, String xml) {
        try {
            javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            dbf.setNamespaceAware(false);
            dbf.setExpandEntityReferences(false);
            org.w3c.dom.Document doc = dbf.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            org.w3c.dom.NodeList services = doc.getElementsByTagName("service");
            String fallbackUrl = null;
            String fallbackType = null;
            for (int i = 0; i < services.getLength(); i++) {
                org.w3c.dom.Element svc = (org.w3c.dom.Element) services.item(i);
                String type = text(svc, "serviceType");
                String control = text(svc, "controlURL");
                if (type == null || control == null) {
                    continue;
                }
                boolean wanIp = type.contains("WANIPConnection");
                boolean wanPpp = type.contains("WANPPPConnection");
                if (!wanIp && !wanPpp) {
                    continue;
                }
                String url = resolve(location, control);
                if (wanIp) {
                    return new Gateway(url, type);
                }
                if (fallbackUrl == null) {
                    fallbackUrl = url;
                    fallbackType = type;
                }
            }
            if (fallbackUrl != null) {
                return new Gateway(fallbackUrl, fallbackType);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String text(org.w3c.dom.Element parent, String tag) {
        org.w3c.dom.NodeList list = parent.getElementsByTagName(tag);
        if (list.getLength() == 0) {
            return null;
        }
        String v = list.item(0).getTextContent();
        return v == null ? null : v.trim();
    }

    private static String resolve(String location, String controlUrl) {
        try {
            URI base = URI.create(location);
            URI ctl = base.resolve(controlUrl.trim());
            return ctl.toString();
        } catch (Exception e) {
            return controlUrl;
        }
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
