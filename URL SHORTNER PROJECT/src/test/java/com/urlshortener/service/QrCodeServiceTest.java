package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QrCodeServiceTest {

    @Test
    void generatesValidPngBytes() {
        AppProperties props = new AppProperties();
        props.getQr().setSize(250);
        QrCodeService service = new QrCodeService(props);

        byte[] png = service.generatePng("http://localhost:8080/abc123");
        assertNotNull(png);
        assertTrue(png.length > 100);
        // PNG magic bytes: 0x89 0x50 0x4E 0x47
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 'P', png[1]);
        assertEquals((byte) 'N', png[2]);
        assertEquals((byte) 'G', png[3]);
    }
}
