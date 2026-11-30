package at.findme.common.web;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import at.findme.common.config.AppConfig.HmacKey;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Pseudonymisierte Client-Informationen. IP-Adressen werden nie im Klartext gespeichert,
 * sondern nur als HMAC (nicht umkehrbar ohne Serverschlüssel).
 */
@Component
public class ClientInfo {

    private final byte[] key;

    public ClientInfo(HmacKey key) {
        this.key = key.bytes();
    }

    /** Die IP wird von Tomcats RemoteIpValve aus X-Forwarded-For des vertrauenswürdigen Proxys gesetzt. */
    public String ip(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return ip == null ? "unknown" : ip;
    }

    public String ipHash(HttpServletRequest request) {
        return hmac("ip:" + ip(request));
    }

    public String hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8))).substring(0, 32);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String deviceClass(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "OTHER";
        }
        String ua = userAgent.toLowerCase(Locale.ROOT);
        if (ua.contains("bot") || ua.contains("crawler") || ua.contains("spider") || ua.contains("preview")
                || ua.contains("curl") || ua.contains("wget") || ua.contains("python")) {
            return "BOT";
        }
        if (ua.contains("mobile") || ua.contains("android") || ua.contains("iphone") || ua.contains("ipad")) {
            return "MOBILE";
        }
        if (ua.contains("windows") || ua.contains("macintosh") || ua.contains("linux") || ua.contains("x11")) {
            return "DESKTOP";
        }
        return "OTHER";
    }
}
