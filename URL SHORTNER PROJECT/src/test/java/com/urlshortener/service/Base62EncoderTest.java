package com.urlshortener.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Base62EncoderTest {

    private final Base62Encoder encoder = new Base62Encoder();

    @Test
    void encodesAndDecodesRoundTrip() {
        long[] values = {0L, 1L, 61L, 62L, 100_001L, 9_876_543_210L};
        for (long value : values) {
            String encoded = encoder.encode(value);
            assertFalse(encoded.isBlank());
            assertEquals(value, encoder.decode(encoded));
        }
    }

    @Test
    void encodeFromIdProducesCompactUniqueCodes() {
        String first = encoder.encodeFromId(1L);
        String second = encoder.encodeFromId(2L);
        assertNotEquals(first, second);
        assertTrue(first.matches("^[0-9a-zA-Z]+$"));
    }

    @Test
    void rejectsNegativeAndInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> encoder.encode(-1L));
        assertThrows(IllegalArgumentException.class, () -> encoder.encodeFromId(0L));
        assertThrows(IllegalArgumentException.class, () -> encoder.decode("abc$"));
    }
}
