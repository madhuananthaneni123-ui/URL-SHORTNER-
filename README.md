# LinkPulse — URL Shortener (Java 21 + Spring Boot)

A full-stack URL shortener built with **Java 21**, **Spring Boot**, **Spring Data JPA (Hibernate)**, **Spring Security (BCrypt)**, **Thymeleaf**, **Bootstrap 5**, **Chart.js**, **MySQL**, **ZXing**, **uap-java**, **MaxMind GeoLite2**, and **Google Safe Browsing**.

## Features

### Core Features
- **Shorten & Redirect**: Automatically creates unique Base62 codes from database IDs and redirects visitors to the original URL.
- **Custom Alias & Expiry Date**: Users can pick readable custom aliases (with reserved-word protection) and optional expiration timestamps.
- **Authentication & Dashboard**: User registration, sign in, session management (BCrypt-hashed passwords), view own links, and delete links.
- **Click Count**: Real-time click totals displayed per link and across the dashboard.

### Standout Features
- **QR Code Generation**: Every short link gets an inline preview and downloadable PNG QR code powered by **ZXing**.
- **Password-Protected Links**: Optional per-link passwords stored strictly as **BCrypt** hashes with an unlock screen for visitors.
- **Analytics Charts**: Interactive **Chart.js** charts showing clicks by **date**, **device type**, and **country**, plus a recent click activity table.
- **Link Safety Check**: Validates URLs and checks them against the **Google Safe Browsing Lookup API v4** before saving *(note: Google Safe Browsing API is for non-commercial use — review Google's terms)*.

## Project Structure

```
src/main/java/com/urlshortener/
├── config/       # AppProperties, SecurityConfig, WebConfig
├── controller/   # Home, Auth, Dashboard, QrCode, Redirect, GlobalExceptionHandler
├── dto/          # Request/response DTOs for forms and Chart.js analytics API
├── entity/       # User, ShortUrl, ClickEvent
├── exception/    # Custom domain exceptions
├── repository/   # Spring Data JPA repositories
└── service/      # Base62Encoder, UrlValidation, SafeBrowsing, QrCode, UserAgent, GeoIp, ShortUrl, Analytics, User
sql/schema.sql    # Standalone MySQL schema script
```

## Prerequisites

- **Java 21**
- **Maven 3.9+**
- **MySQL 8.x**

## Configuration

Copy `.env.example` or set these environment variables before starting the app:

| Variable | Default | Description |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/url_shortener?...` | MySQL JDBC URL |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | `root` | MySQL password |
| `APP_BASE_URL` | `http://localhost:8080` | Public base URL used in short links & QR codes |
| `SAFE_BROWSING_ENABLED` | `true` | Enable/disable Google Safe Browsing checks |
| `SAFE_BROWSING_API_KEY` | *(empty)* | Google Safe Browsing v4 API key (skipped if empty) |
| `SAFE_BROWSING_FAIL_CLOSED` | `false` | Reject URLs if Safe Browsing API is unreachable |
| `GEOIP_DB_PATH` | *(empty)* | Path to MaxMind `GeoLite2-Country.mmdb` file |

## Running the App

1. Start MySQL (the database `url_shortener` is created automatically via `createDatabaseIfNotExist=true`, or run `sql/schema.sql` manually).
2. Run the application:
   ```bash
   mvn spring-boot:run
   ```
3. Open <http://localhost:8080>, register an account, and start shortening links!

## Running Tests

Tests run against an in-memory **H2** database (MySQL compatibility mode), so no live MySQL instance is required to verify the build:

```bash
mvn test
```

## Optional: MaxMind GeoLite2 Country Database

Download `GeoLite2-Country.mmdb` from MaxMind's free GeoLite2 program and set `GEOIP_DB_PATH` to its local path. Without it, local IPs are labeled `Local` and public IPs default to `Unknown`.
