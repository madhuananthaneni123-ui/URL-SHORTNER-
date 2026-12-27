# Setting Up Google Safe Browsing & MaxMind GeoLite2

Both integrations are optional and degrade gracefully when unconfigured. The Dashboard and Analytics pages show live status badges (`Active` vs `Not Set`) for each one.

---

## 1. Google Safe Browsing API v4 (Link Safety Check)

> **Terms note:** Google's Safe Browsing API v4 is intended for **non-commercial use** (review Google's Safe Browsing terms before production/commercial use).

### Steps
1. Open [Google Cloud Console](https://console.cloud.google.com/) and create or select a project.
2. Go to **APIs & Services → Library**, search for **Safe Browsing API**, and click **Enable**.
3. Go to **APIs & Services → Credentials → Create Credentials → API key**.
4. *(Recommended)* Click **Edit API key**, restrict it to **Safe Browsing API** under API restrictions, and save.
5. Set the environment variable before running the app (never commit the key to Git):

   **PowerShell (current session):**
   ```powershell
   $env:SAFE_BROWSING_API_KEY = "YOUR_API_KEY_HERE"
   mvn spring-boot:run
   ```

   **Or with Docker Compose:** add `SAFE_BROWSING_API_KEY=YOUR_API_KEY_HERE` to a local `.env` file (gitignored).

### Test it
Try shortening Google's official safe-browsing test URL (never visit it in a browser):
- `http://malware.testing.google.test/testing/malware/`
The dashboard should reject it with an unsafe-link warning.

---

## 2. MaxMind GeoLite2 Country Database (Country Detection)

### Steps
1. Sign up for a free account at [MaxMind GeoLite2](https://www.maxmind.com/en/geolite2/signup).
2. Log in and go to **Download Databases**.
3. Download **GeoLite2 Country** (format: **GeoIP2 Binary `.mmdb`**).
4. Extract `GeoLite2-Country.mmdb` into a folder such as:
   ```
   D:\URL SHORTNER PROJECT\geoip\GeoLite2-Country.mmdb
   ```
   *(All `*.mmdb` files are already ignored in `.gitignore`.)*
5. Set `GEOIP_DB_PATH` before starting the app:

   **PowerShell:**
   ```powershell
   $env:GEOIP_DB_PATH = "D:\URL SHORTNER PROJECT\geoip\GeoLite2-Country.mmdb"
   mvn spring-boot:run
   ```

   **Or with Docker Compose:** simply place `GeoLite2-Country.mmdb` inside `./geoip/` — `docker-compose.yml` mounts it automatically at `/app/geoip/GeoLite2-Country.mmdb`.

---

## 3. Interactive Helper Script

Run the helper script to generate a local `.env` file and validate both settings:

```powershell
.\scripts\setup-integrations.ps1
```
