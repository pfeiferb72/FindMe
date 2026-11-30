package at.findme.storage;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import at.findme.common.config.AppProperties;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/** S3-kompatibler Object Storage (z. B. Versity S3 Gateway, Ceph, AWS S3, Hetzner, IONOS – Hosting in der EU). */
public class S3StorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(S3StorageService.class);

    private final S3Client client;
    private final String bucket;
    private final boolean useSse;

    public S3StorageService(AppProperties.S3 cfg) {
        this.bucket = cfg.bucket();
        this.client = S3Client.builder()
                .endpointOverride(URI.create(cfg.endpoint()))
                .region(Region.of(cfg.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(cfg.accessKey(), cfg.secretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(cfg.pathStyle()).build())
                .httpClient(UrlConnectionHttpClient.builder().build())
                // Kompatibilität mit S3-kompatiblen Diensten (Gateways, Ceph u. a.): Prüfsummen nur, wo erforderlich
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
        // Selbst betriebene Gateways (Path-Style) unterstützen meist keine SSE-S3-Kopfzeilen; bei Cloud-S3 aktiv.
        this.useSse = !cfg.pathStyle();
        if (cfg.createBucket()) {
            ensureBucket();
        }
    }

    /** Legt den Bucket an, falls er fehlt. Wartet beim Start bis zu 90 s auf den Speicherdienst. */
    private void ensureBucket() {
        for (int attempt = 1; ; attempt++) {
            try {
                try {
                    client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
                } catch (NoSuchBucketException e) {
                    create();
                } catch (S3Exception e) {
                    if (e.statusCode() != 404) {
                        throw e;
                    }
                    create();
                }
                return;
            } catch (SdkException e) {
                if (attempt >= 30) {
                    log.warn("Bucket {} konnte nicht geprüft werden: {}", bucket, e.getMessage());
                    return;
                }
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void create() {
        client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        log.info("Bucket {} angelegt", bucket);
    }

    @Override
    public void put(String key, byte[] data, String contentType) {
        PutObjectRequest.Builder req = PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType);
        if (useSse) {
            req.serverSideEncryption(ServerSideEncryption.AES256);
        }
        client.putObject(req.build(), RequestBody.fromBytes(data));
    }

    @Override
    public byte[] get(String key) {
        return client.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build()).asByteArray();
    }

    @Override
    public void delete(String key) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }
}
