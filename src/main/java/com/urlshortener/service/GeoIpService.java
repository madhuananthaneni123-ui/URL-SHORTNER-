package com.urlshortener.service;

import com.maxmind.geoip2.DatabaseReader;
import com.maxmind.geoip2.exception.GeoIp2Exception;
import com.maxmind.geoip2.model.CountryResponse;
import com.urlshortener.config.AppProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;

/**
 * Resolves visitor IP addresses to country names using MaxMind GeoLite2.
 * Falls back gracefully to "Local" or "Unknown" when the .mmdb database is not configured.
 */
@Service
public class GeoIpService {

    private static final Logger log = LoggerFactory.getLogger(GeoIpService.class);

    private final DatabaseReader databaseReader;

    public GeoIpService(AppProperties appProperties) {
        this.databaseReader = loadDatabase(appProperties.getGeoip().getDatabasePath());
    }

    private DatabaseReader loadDatabase(String dbPath) {
        if (dbPath == null || dbPath.isBlank()) {
            log.info("MaxMind GeoLite2 database path not set; country detection will report 'Unknown' (or 'Local').");
            return null;
        }
        File dbFile = new File(dbPath.trim());
        if (!dbFile.exists() || !dbFile.isFile()) {
            log.warn("MaxMind GeoLite2 database not found at '{}'; falling back to 'Unknown'.", dbPath);
            return null;
        }
        try {
            log.info("Loaded MaxMind GeoLite2 database from '{}'", dbFile.getAbsolutePath());
            return new DatabaseReader.Builder(dbFile).build();
        } catch (IOException ex) {
            log.warn("Failed to load MaxMind GeoLite2 database from '{}': {}", dbPath, ex.getMessage());
            return null;
        }
    }

    public boolean isConfigured() {
        return databaseReader != null;
    }

    public String resolveCountry(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return "Unknown";
        }
        try {
            InetAddress address = InetAddress.getByName(ipAddress.trim());
            if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
                return "Local";
            }
            if (databaseReader == null) {
                return "Unknown";
            }
            CountryResponse response = databaseReader.country(address);
            String name = response.getCountry().getName();
            return (name == null || name.isBlank()) ? "Unknown" : name;
        } catch (IOException | GeoIp2Exception ex) {
            log.debug("Could not resolve country for IP {}: {}", ipAddress, ex.getMessage());
            return "Unknown";
        }
    }

    @PreDestroy
    public void close() {
        if (databaseReader != null) {
            try {
                databaseReader.close();
            } catch (IOException ex) {
                log.debug("Error closing GeoIP DatabaseReader", ex);
            }
        }
    }
}
