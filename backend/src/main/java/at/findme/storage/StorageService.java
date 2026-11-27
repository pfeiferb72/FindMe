package at.findme.storage;

/** Ablage von Binärdaten (Bilder). Implementierungen: S3-kompatibler Object Storage oder Dateisystem. */
public interface StorageService {

    void put(String key, byte[] data, String contentType);

    byte[] get(String key);

    void delete(String key);
}
