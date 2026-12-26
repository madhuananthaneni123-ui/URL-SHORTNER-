package com.urlshortener.service;

import org.springframework.stereotype.Component;

/**
 * Encodes positive database IDs into compact Base62 short codes.
 */
@Component
public class Base62Encoder {

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int BASE = ALPHABET.length();
    private static final long ID_OFFSET = 100_000L;

    public String encode(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("Value must be non-negative: " + value);
        }
        if (value == 0) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        long current = value;
        while (current > 0) {
            int remainder = (int) (current % BASE);
            sb.append(ALPHABET.charAt(remainder));
            current /= BASE;
        }
        return sb.reverse().toString();
    }

    public String encodeFromId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("ID must be positive: " + id);
        }
        return encode(id + ID_OFFSET);
    }

    public long decode(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalArgumentException("Encoded value must not be blank");
        }
        long result = 0;
        for (int i = 0; i < encoded.length(); i++) {
            int index = ALPHABET.indexOf(encoded.charAt(i));
            if (index < 0) {
                throw new IllegalArgumentException("Invalid Base62 character: " + encoded.charAt(i));
            }
            result = result * BASE + index;
        }
        return result;
    }
}
