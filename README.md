<div align="center">

<img src="app/src/main/res/drawable/img_onboarding_markets_hero_1796350153519.jpg" alt="Trade Pulse Banner" width="100%" />

<br />
<br />

# Trade Pulse — Android Market Intelligence, Quant & Multi-Platform Gold Tracker

**Pelacakan Pasar Real-Time Global & IDX · Chart Candlestick Interaktif · 19-Modul Algoritma Kuantitatif & Walk-Forward · Portofolio Cloud + Emas Multi-Aplikasi**

<br />

![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4%20%7C%20Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Algorithms](https://img.shields.io/badge/Engine-19--Module%20Quant%20%2B%20Walk--Forward-0284C7?style=for-the-badge)
![Firebase](https://img.shields.io/badge/Cloud-Firestore%20Sync-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)
![Auto Build](https://img.shields.io/badge/CI%2FCD-Auto%20APK%20Release-2088FF?style=for-the-badge&logo=githubactions&logoColor=white)

</div>

---

## Cara Unduh & Install APK

1. **Buka Menu `Releases` di GitHub:**
   - **Di Aplikasi GitHub Android:** Gulir ke bawah di halaman utama repositori lalu ketuk **Releases** → pilih rilisan **Latest** → buka **Assets** → ketuk **`TradePulse-latest.apk`**.
   - **Di Browser (Chrome / Desktop):** Klik panel **Releases** di sisi kanan halaman repositori → di bawah **Assets**, klik **`TradePulse-latest.apk`**.
2. **Install / Update di HP Android:**
   - Buka file `TradePulse-latest.apk` yang selesai diunduh lalu tekan **Install** (atau **Update**).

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
      <sub>Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury + Fisik Antam LM, Galeri 24 & UBS Gold.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_ob_quant_plan_1796386544939.jpg" alt="Quant & Walk-Forward" width="100%" /><br />
      <b>19-Modul Algoritma Kuantitatif & Walk-Forward</b><br />
      <sub>Kalman Filter, HMM, Validasi Out-of-Sample Walk-Forward, VaR, Rebalancing, dan Kalkulator Risiko.</sub>
    </td>
    <td width="50%" align="center">
      <img src="app/src/main/res/drawable/img_ob_mind_brain_1796386544738.jpg" alt="Adaptive ML & Trading Journal" width="100%" /><br />
      <b>Adaptive ML, Local Vector RAG & Jurnal</b><br />
      <sub>Kalibrasi online berbasis sesi pasar riil, Jurnal Psikologi Trading, serta riset grounded.</sub>
    </td>
  </tr>
</table>

### Ringkasan Kapabilitas Modul

| Area | Fitur & Keunggulan |
| :--- | :--- |
| **Pasar & Live Session** | Watchlist real-time (IDX, US Stocks, Crypto, Forex, Gold/XAUUSD), status jam buka/tutup bursa akurat, ticker langsung, dan pembaca artikel berita langsung ke tautan asli berita. |
| **Chart & Proyeksi Candlestick** | Grafik candlestick native Compose dengan zoom/pan/crosshair, overlay drawing tools, mode **Standar (Bar)**, serta mode **Per Detik (1s)** yang otomatis membeku secara jujur saat pasar tutup (`PASAR TUTUP`) tanpa angka atau sumbu buatan. |
| **Portofolio Emas Multi-Aplikasi** | Valuasi presisi `BigDecimal` (`31.1034768 gr/oz`) dengan pilihan platform **Emas Digital** (**Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury**, serta Spot XAU Umum) dan **Emas Fisik** (**Antam Logam Mulia, Galeri 24, UBS Gold**), lengkap dengan spread/buyback masing-masing aplikasi serta sinkronisasi Room DB + Cloud Firestore. |
| **Mesin Algoritma & Walk-Forward** | 19 modul analisis teknikal lokal, Filter Kalman, HMM Regime, Local Vector RAG, pengujian Walk-Forward out-of-sample, optimasi portofolio (Sharpe, VaR, drawdown), dan notifikasi sinyal beli/jual terverifikasi (ditambah dukungan opsional Gemini Search Grounding hanya untuk tanya-jawab riset aset online). |
| **Kalkulator & Jurnal Trading** | Kalkulator *Position Sizer & Risk* (`R:R`, lot/unit), simulasi *DCA & Compounding*, serta Jurnal Trading lengkap dengan pelacakan emosi/psikologi. |
| **Cloud Sync** | Autentikasi **Google Sign-In (Credential Manager)** + backup/sync real-time **Firebase Firestore** untuk saham, watchlist, jurnal, dan portofolio emas. |

---

<details>
<summary><b>Panduan Developer: Build Lokal & Pengujian</b></summary>

#### Prasyarat
- JDK 21 (Temurin / OpenJDK)
- Android SDK Platform 36.1 (`minSdk = 24`, `targetSdk = 36`)
- File `debug.keystore` (otomatis dibuat dari `debug.keystore.base64`: `base64 -d debug.keystore.base64 > debug.keystore`)

#### Perintah Build & Test
```bash
# Build APK debug lokal
gradle :app:assembleDebug

# Build Release APK (R8 minified, non-debuggable, Play Protect ready)
KEYSTORE_PATH=my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... gradle :app:assembleRelease

# Jalankan seluruh unit test & Robolectric UI test
gradle :app:testDebugUnitTest
```

Output APK Release dihasilkan di `app/build/outputs/apk/release/app-release.apk`. Untuk GitHub Actions agar tanda tangan rilis selalu konsisten antar-versi (mendukung OTA in-place update & reputasi Play Protect), atur GitHub Repository Secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, dan `RELEASE_KEY_PASSWORD` (alias `upload`).

</details>
