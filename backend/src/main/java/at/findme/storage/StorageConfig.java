package at.findme.storage;

import java.nio.file.Path;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import at.findme.common.config.AppProperties;

@Configuration
public class StorageConfig {

    @Bean
    public StorageService storageService(AppProperties props) {
        AppProperties.Storage s = props.storage();
        if (s == null || "local".equalsIgnoreCase(s.type())) {
            return new LocalStorageService(Path.of(s == null || s.localPath() == null ? "./data/uploads" : s.localPath()));
        }
        return new S3StorageService(s.s3());
    }
}
