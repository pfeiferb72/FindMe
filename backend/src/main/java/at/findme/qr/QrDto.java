package at.findme.qr;

import java.time.Instant;

/** Darstellung eines QR-Codes für den Eigentümer. */
public record QrDto(Long id, Long itemId, String token, String url, String status, String labelText, long scanCount,
                    Instant lastScannedAt, Instant createdAt, Instant deactivatedAt, String deactivatedReason) {

    public static QrDto of(QrCode q, String url) {
        return new QrDto(q.getId(), q.getItemId(), q.getToken(), url, q.getStatus().name(), q.getLabelText(),
                q.getScanCount(), q.getLastScannedAt(), q.getCreatedAt(), q.getDeactivatedAt(), q.getDeactivatedReason());
    }
}
