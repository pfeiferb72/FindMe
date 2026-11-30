package at.findme.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Anwendungsspezifische Konfiguration (Präfix {@code findme}). */
@ConfigurationProperties(prefix = "findme")
public record AppProperties(
        String publicBaseUrl,
        String adminBaseUrl,
        String mailFrom,
        boolean cookieSecure,
        boolean rateLimitDisabled,
        Security security,
        Storage storage,
        BootstrapAdmin bootstrapAdmin,
        String retentionCron) {

    public record Security(String encryptionKey, String hmacSecret, int finderTokenDays) {
    }

    public record Storage(String type, String localPath, S3 s3) {
    }

    public record S3(String endpoint, String region, String bucket, String accessKey, String secretKey,
                     boolean pathStyle, boolean createBucket) {
    }

    public record BootstrapAdmin(String email, String password) {
    }

    /** Basis-URL ohne abschließenden Schrägstrich. */
    public String baseUrl() {
        String url = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public String adminUrl() {
        String url = adminBaseUrl == null ? baseUrl() + "/admin" : adminBaseUrl.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Öffentliche Finder-URL eines QR-Codes, z. B. {@code https://findme.example/f/7bK9…}. */
    public String finderUrl(String qrToken) {
        return baseUrl() + "/f/" + qrToken;
    }
}
