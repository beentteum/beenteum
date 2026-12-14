
package com.beentteum.admin.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 카페 이미지 저장소 환경설정.
 */
@Component
@Validated
@ConfigurationProperties(prefix = "app.cafe-image")
public class CafeImageStorageProperties {

    @NotNull
    private Path uploadDir = Path.of("uploads", "cafes");

    @NotBlank
    private String urlPrefix = "/uploads/cafes";

    public Path getUploadDir() {
        return uploadDir;
    }

    public void setUploadDir(Path uploadDir) {
        this.uploadDir = uploadDir;
    }

    public String getUrlPrefix() {
        return urlPrefix;
    }

    public void setUrlPrefix(String urlPrefix) {
        this.urlPrefix = urlPrefix;
    }

    public Path getNormalizedUploadDir() {
        return uploadDir.toAbsolutePath().normalize();
    }
}
