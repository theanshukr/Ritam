package com.ritam.storage;

import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.Sha256Util;
import com.ritam.config.RitamProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalFileStorageService createService() {
        RitamProperties props = new RitamProperties();
        props.getStorage().setProvider("local");
        props.getStorage().getLocal().setBasePath(tempDir.toString());
        return new LocalFileStorageService(props);
    }

    @Test
    void uploadDownloadVerifyIntegrityAndDelete() throws Exception {
        LocalFileStorageService storage = createService();
        byte[] content = "RITAM_GEOTIFF_RASTER_DATA".getBytes(StandardCharsets.UTF_8);
        String key = "tenants/org-1/projects/proj-1/satellite/ndvi.tif";

        String uri = storage.upload(key, content, "image/tiff");
        // Must return logical relative URI, never exposing tempDir absolute OS path
        assertThat(uri).isEqualTo("local://ritam/" + key);
        assertThat(uri).doesNotContain(tempDir.toString());
        assertThat(storage.exists(key)).isTrue();

        byte[] downloaded = storage.download(key).readAllBytes();
        assertThat(Sha256Util.sha256Hex(downloaded)).isEqualTo(Sha256Util.sha256Hex(content));

        // Duplicate key rejected
        assertThatThrownBy(() -> storage.upload(key, content, "image/tiff"))
                .isInstanceOf(BadRequestException.class);

        storage.delete(key);
        assertThat(storage.exists(key)).isFalse();
        assertThatThrownBy(() -> storage.download(key))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsPathTraversalAndEmptyFiles() {
        LocalFileStorageService storage = createService();
        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> storage.upload("../../etc/passwd", data, "text/plain"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> storage.download("../secret.txt"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> storage.upload("tenants/org-1/empty.bin", new byte[0], "application/octet-stream"))
                .isInstanceOf(BadRequestException.class);
    }
}
