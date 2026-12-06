<div align="center">

<img src="app/src/main/res/drawable/img_onboarding_markets_hero_1796350153519.jpg" alt="Trade Pulse Banner" width="100%" style="max-height: 280px; object-fit: cover; border-radius: 16px;" />

<br />
<br />

# Trade Pulse — Android Market Intelligence, Quant & Multi-Platform Gold Tracker

**Pelacakan Pasar Real-Time Global & IDX · Chart Candlestick Interaktif · 19-Modul Analisis Teknikal & Walk-Forward · Portofolio Cloud + Emas Multi-Aplikasi · Gemini AI Research**

<br />

[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](releases/TradePulse-latest.apk?raw=true)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4%20%7C%20Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](app/build.gradle.kts)
[![Material 3](https://img.shields.io/badge/Design-Material%203%20Adaptive-0284C7?style=for-the-badge&logo=materialdesign&logoColor=white)](app/src/main/java/com/example/ui/theme)
[![Firebase](https://img.shields.io/badge/Sync-Firestore%20%2B%20AI%20Logic-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](firestore.rules)
[![Auto Build](https://img.shields.io/badge/CI%2FCD-Auto%20APK%20Release-2088FF?style=for-the-badge&logo=githubactions&logoColor=white)](.github/workflows/build-and-release-apk.yml)

<br />

### Unduh & Install Langsung di Android

[![Download Direct APK](https://img.shields.io/badge/Download%20APK%20Langsung-(Install%20Seketika%20v1.1.1)-10B981?style=for-the-badge&logo=android&logoColor=white)](releases/TradePulse-latest.apk?raw=true)
[![Download Auto-Built Release](https://img.shields.io/badge/Download%20APK%20Terbaru-(GitHub%20Releases%20Auto--Build)-0EA5E9?style=for-the-badge&logo=githubactions&logoColor=white)](releases/latest/download/TradePulse-latest.apk)
[![All Releases](https://img.shields.io/badge/Semua%20Rilis%20%26%20Changelog-GitHub%20Releases-1F2937?style=for-the-badge&logo=github&logoColor=white)](releases)

<sub><i>Application ID: <code>com.aistudio.tradepulse.kxmzqv</code> · Snapshot APK Siap Install: <code>v1.1.1 (Build #3)</code> · Kedua tombol di atas mengunduh file binary <code>.apk</code> langsung (bukan halaman web preview).</i></sub>

</div>

---

## Cara Install & Auto-Update via GitHub

Aplikasi Android **Trade Pulse** bisa langsung Anda unduh dan instal di HP Android tanpa perlu Android Studio:

1. **Unduh File `.apk` Asli (Bukan Halaman Preview):**
   - **Cara Tercepat (Langsung dari File Repo):** Ketuk tombol hijau **[`Download APK Langsung (Install Seketika)`](releases/TradePulse-latest.apk?raw=true)** — tautan memakai `?raw=true` agar browser HP langsung mengunduh file biner `TradePulse-latest.apk`.
   - **Cara Auto-Build Terbaru (Setelah Push Update):** Ketuk tombol biru **[`Download APK Terbaru (GitHub Releases Auto-Build)`](releases/latest/download/TradePulse-latest.apk)** untuk mengambil APK hasil kompilasi otomatis GitHub Actions terbaru.
2. **Pasang di HP Android:**
   - Buka file `TradePulse-latest.apk` dari notifikasi selesai unduh atau *File Manager*.
   - Jika diminta izin pemasangan dari luar Play Store, aktifkan **Izinkan dari sumber ini (Install unknown apps)** lalu tekan **Install**.
3. **Update Otomatis Setiap Ada Perubahan Kode:**
   - Setiap commit baru yang di-push ke branch `main` atau `master` langsung menjalankan workflow **[Build & Auto-Release Trade Pulse APK](.github/workflows/build-and-release-apk.yml)** dengan Android SDK 36.1.
   - `versionCode` dinaikkan otomatis setiap build dan ditandatangani dengan signing key yang konsisten (`debug.keystore.base64`), sehingga Anda cukup mengunduh ulang APK terbaru lalu pilih **Update** tanpa menghapus data lokal.

---

## Sorotan Fitur Utama

<table>
  <tr>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_ob_markets_chart_1796386543579.jpg" alt="Markets and Candlestick" width="100%" /><br />
      <b>Pasar Global & Candlestick Native</b><br />
      <sub>Saham IDX & US, Kripto, Forex, Komoditas, Sub-Panel Volume/RSI, Drawing Tools, dan Berita Terkini.</sub>
    </td>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_onboarding_gold_wealth_1796350155269.jpg" alt="Multi-Platform Gold Portfolio" width="100%" /><br />
      <b>Portofolio Cloud & Emas Multi-Aplikasi</b><br />
      <sub>Pegadaian, Lakuemas, IndoGold, Pluang, Treasury + Fisik Antam LM, Galeri 24 & UBS Gold.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_ob_quant_plan_1796386544939.jpg" alt="Quant & Walk-Forward" width="100%" /><br />
      <b>19-Modul Kuantitatif & Walk-Forward</b><br />
      <sub>Validasi Out-of-Sample Walk-Forward, Value-at-Risk (VaR), Rebalancing, dan Position Sizer/DCA.</sub>
    </td>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_ob_mind_brain_1796386544738.jpg" alt="Adaptive ML & Trading Journal" width="100%" /><br />
      <b>Adaptive ML, Jurnal & Riset Gemini AI</b><br />
      <sub>Kalibrasi online berbasis sesi pasar riil, Jurnal Psikologi Trading, dan riset AI grounded.</sub>
    </td>
  </tr>
</table>

### Ringkasan Kapabilitas Modul

| Area | Fitur & Keunggulan |
| :--- | :--- |
| **Pasar & Live Session** | Watchlist real-time (IDX, US Stocks, Crypto, Forex, Gold/XAUUSD), status jam buka/tutup bursa akurat, ticker langsung, dan pembaca artikel berita langsung ke tautan asli berita. |
| **Chart & Proyeksi Candlestick** | Grafik candlestick native Compose dengan zoom/pan/crosshair, overlay drawing tools, mode **Standar (Bar)**, serta mode **Per Detik (1s)** yang otomatis membeku secara jujur saat pasar tutup (`PASAR TUTUP`) tanpa angka atau sumbu buatan. |
| **Portofolio Emas Multi-Aplikasi** | Valuasi presisi `BigDecimal` (`31.1034768 gr/oz`) dengan pilihan platform **Emas Digital** (**Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury**, serta Spot XAU Umum) dan **Emas Fisik** (**Antam Logam Mulia, Galeri 24, UBS Gold**), lengkap dengan spread/buyback masing-masing aplikasi serta sinkronisasi Room DB + Cloud Firestore. |
| **Kuantitatif & Walk-Forward** | 19 modul analisis teknikal, pengujian Walk-Forward historis, optimasi portofolio (Sharpe, VaR, drawdown), alarm harga/RSI/volume, dan eksekusi sinyal beli/jual terverifikasi. |
| **Kalkulator & Jurnal Trading** | Kalkulator *Position Sizer & Risk* (`R:R`, lot/unit), simulasi *DCA & Compounding*, serta Jurnal Trading lengkap dengan pelacakan emosi/psikologi. |
| **Cloud Sync & AI Research** | Autentikasi **Google Sign-In (Credential Manager)** + backup/sync real-time **Firebase Firestore** + riset pasar cerdas via **Firebase AI Logic (App Check)** tanpa API key tertanam di klien. |

---

## Arsitektur & Pipeline Auto-Update APK

```text
Push Update (AI Studio / Git) ──▶ GitHub Actions (.github/workflows/build-and-release-apk.yml)
                                       │
                                       ├── 1. Setup JDK 21 + Android SDK (API 36.1) + Gradle 9.3.1
                                       ├── 2. Restore debug.keystore (SHA-1/256 konsisten)
                                       ├── 3. Hitung versionCode monotonik & versionName
                                       ├── 4. Build :app:assembleDebug APK
                                       └── 5. Publish ke GitHub Releases (tag v1.1.x + TradePulse-latest.apk)
```

### Tech Stack Utama

- **Bahasa & UI:** Kotlin 2.4, Jetpack Compose, Material Design 3 Adaptive Layouts, Edge-to-Edge, Navigation & Haptics.
- **Data & Cloud:** Room Persistence (`v8` + migrasi skema otomatis), DataStore Preferences, Firebase Firestore, Firebase Auth (Google Sign-In via Credential Manager), Firebase AI Logic + App Check.
- **Asinkron & Latar Belakang:** Kotlin Coroutines, `StateFlow`, WorkManager (`AutonomousLmTrainingScheduler`).
- **Keamanan:** Zero hardcoded keys, Secrets Gradle Plugin (`.env` / `.env.example`), zero-trust `firestore.rules` teruji dengan `@firebase/rules-unit-testing`.

---

<details>
<summary><b>Panduan Developer: Build Lokal & Pengujian</b></summary>

#### Prasyarat
- JDK 21 (Temurin / OpenJDK)
- Android SDK Platform 36 (`minSdk = 24`, `targetSdk = 36`)
- File `debug.keystore` (otomatis dibuat dari `debug.keystore.base64`: `base64 -d debug.keystore.base64 > debug.keystore`)

#### Perintah Build & Test
```bash
# Build APK yang siap dipasang di perangkat Android
./gradlew :app:assembleDebug

# Jalankan seluruh unit test & Robolectric UI test
./gradlew :app:testDebugUnitTest
```

Output APK lokal tersedia di:
- `app/build/outputs/apk/debug/app-debug.apk`
- Snapshot terkurasi repositori: [`releases/TradePulse-latest.apk`](releases/TradePulse-latest.apk?raw=true) (verifikasi integritas di `releases/TradePulse-latest.apk.sha256`).

</details>
