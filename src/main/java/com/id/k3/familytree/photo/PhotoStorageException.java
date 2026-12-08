package com.id.k3.familytree.photo;

/**
 * Runtime exception raised when reading or writing photo binaries in storage fails.
 */
public class PhotoStorageException extends RuntimeException {

    public PhotoStorageException(String message) {
        super(message);
    }

    public PhotoStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
