package com.ritam.storage;

import java.io.InputStream;

public interface ObjectStorageService {

    String upload(String objectKey, byte[] data, String contentType);

    InputStream download(String objectKey);

    void delete(String objectKey);

    boolean exists(String objectKey);
}
