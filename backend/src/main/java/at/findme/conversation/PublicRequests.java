package at.findme.conversation;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Eingabeformate der öffentlichen und konversationsbezogenen Schnittstellen. */
public final class PublicRequests {

    private PublicRequests() {
    }

    public record ContactRequest(@Size(max = 4000) String message,
                                 @Size(max = 500) String foundLocation,
                                 Double latitude, Double longitude, Integer accuracy,
                                 @Email @Size(max = 320) String email,
                                 @Size(max = 5) String language,
                                 @Size(max = 200) String powChallenge,
                                 @Size(max = 20) String powNonce,
                                 @Size(max = 200) String website) {
    }

    public record MessageRequest(@Size(max = 4000) String body, Double latitude, Double longitude, Integer accuracy) {
    }

    public record ShareRequest(@Size(max = 200) String name, @Size(max = 320) String email,
                               @Size(max = 40) String phone, boolean confirmed) {
    }

    public record ReportRequest(@NotBlank @Size(max = 32) String reason, @Size(max = 2000) String details,
                                Long messageId) {
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 320) String email) {
    }

    public record RecoverRequest(@NotBlank @Email @Size(max = 320) String email,
                                 @Size(max = 200) String powChallenge, @Size(max = 20) String powNonce,
                                 @Size(max = 200) String website) {
    }

    public record TokenRequest(@NotBlank @Size(max = 100) String token) {
    }

    public record PublicReportRequest(@NotBlank @Size(max = 32) String qrToken, @NotBlank @Size(max = 32) String reason,
                                      @Size(max = 2000) String details,
                                      @Size(max = 200) String powChallenge, @Size(max = 20) String powNonce) {
    }
}
