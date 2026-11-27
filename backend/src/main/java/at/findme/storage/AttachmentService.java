package at.findme.storage;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import at.findme.common.crypto.Tokens;
import at.findme.common.error.ApiException;
import at.findme.common.settings.SettingsService;

/** Prüft, bereinigt und speichert Bilder; liefert sie mit sicheren Kopfzeilen aus. */
@Service
public class AttachmentService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentService.class);

    private final StorageService storage;
    private final AttachmentRepository repo;
    private final SettingsService settings;

    public AttachmentService(StorageService storage, AttachmentRepository repo, SettingsService settings) {
        this.storage = storage;
        this.repo = repo;
        this.settings = settings;
    }

    public ImageSanitizer.SanitizedImage sanitize(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("FILE_MISSING", "Keine Datei übermittelt");
        }
        long max = settings.getInt("limits.maxUploadBytes", 5 * 1024 * 1024);
        if (file.getSize() > max) {
            throw new ApiException(org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                    "Die Datei ist zu groß (max. " + (max / 1024 / 1024) + " MB)");
        }
        try {
            return ImageSanitizer.sanitize(file.getBytes(), max);
        } catch (ImageSanitizer.InvalidImageException e) {
            throw ApiException.badRequest("INVALID_IMAGE", e.getMessage());
        } catch (IOException e) {
            throw ApiException.badRequest("UPLOAD_FAILED", "Upload fehlgeschlagen");
        }
    }

    public Attachment storeForItem(long itemId, ImageSanitizer.SanitizedImage img) {
        String key = "items/" + itemId + "/" + Tokens.randomBase62(16) + extension(img.contentType());
        storage.put(key, img.data(), img.contentType());
        deleteObjectOnRollback(key);
        return repo.save(Attachment.forItem(itemId, key, img));
    }

    public Attachment storeForMessage(long conversationId, long messageId, ImageSanitizer.SanitizedImage img) {
        String key = "conversations/" + conversationId + "/" + Tokens.randomBase62(16) + extension(img.contentType());
        storage.put(key, img.data(), img.contentType());
        deleteObjectOnRollback(key);
        return repo.save(Attachment.forMessage(conversationId, messageId, key, img));
    }

    public void delete(Attachment a) {
        repo.delete(a);
        String key = a.getStorageKey();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(key);
                }
            });
        } else {
            deleteQuietly(key);
        }
    }

    public void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Objekt {} konnte nicht gelöscht werden: {}", key, e.getMessage());
        }
    }

    private void deleteObjectOnRollback(String key) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(key);
                    }
                }
            });
        }
    }

    /** Auslieferung mit Kopfzeilen, die Inhaltsinterpretation durch den Browser verhindern. */
    public ResponseEntity<byte[]> serve(Attachment a) {
        byte[] data = storage.get(a.getStorageKey());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"bild" + extension(a.getContentType()) + "\"")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(data);
    }

    private static String extension(String contentType) {
        return "image/png".equals(contentType) ? ".png" : ".jpg";
    }
}
