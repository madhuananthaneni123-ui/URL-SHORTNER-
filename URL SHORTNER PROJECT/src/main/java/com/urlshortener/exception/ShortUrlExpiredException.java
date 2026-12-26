package com.urlshortener.exception;

public class ShortUrlExpiredException extends RuntimeException {
    public ShortUrlExpiredException(String shortCode) {
        super("Short link '/" + shortCode + "' has expired and is no longer active.");
    }
}
