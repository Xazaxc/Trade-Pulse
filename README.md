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

## Unduh & Install Aplikasi Android (APK)

> **File APK Terbaru (`v1.1.1` / Build `#3`)**: **[`apk/TradePulse-latest.apk`](apk/TradePulse-latest.apk)** (`36 MB` · `com.aistudio.tradepulse.kxmzqv`)

> [!IMPORTANT]
> **Jika Anda membuka GitHub lewat Aplikasi GitHub di HP Android:**
> Aplikasi GitHub Android tidak mengizinkan unduhan langsung dari tautan badge/query di dalam README (tautan seperti itu akan memantul kembali ke README). Gunakan salah satu dari **2 cara resmi di bawah ini** agar file `.apk` benar-benar terunduh dan terpasang:
>
> 1. **Cara 1 — Lewat Menu `Releases` (Selalu Versi Auto-Build Terbaru):**
>    - Di halaman utama repositori ini pada aplikasi GitHub, gulir ke bawah ke bagian **`Releases`** (di bawah deskripsi/bahasa repo), lalu ketuk rilisan **Latest (`v1.1.x`)**.
>    - Buka **`Assets`** → ketuk **`TradePulse-latest.apk`** → Android akan langsung mengunduh & membuka pemasang aplikasi (*Package Installer*).
> 2. **Cara 2 — Lewat File APK Langsung di Repositori Ini:**
>    - Ketuk tautan teks berikut: **[`apk/TradePulse-latest.apk`](apk/TradePulse-latest.apk)**
>    - Di halaman file tersebut:
>      - Jika lewat **Browser (Chrome)**: tekan tombol **View raw** (ikon unduh) untuk langsung mengunduh file `.apk`.
>      - Jika lewat **Aplikasi GitHub Android**: tekan menu titik tiga **`⋮` → Open in browser (Chrome)**, lalu tekan **View raw** → buka file yang terunduh dan tekan **Install / Update**.

### Update Otomatis Saat Kode Diperbarui
Setiap kali Anda melakukan update kode dan mem-push ke GitHub, workflow **[Build & Auto-Release Trade Pulse APK](.github/workflows/build-and-release-apk.yml)** otomatis berjalan di GitHub Actions untuk:
1. Mengompilasi ulang `.apk` terbaru memakai Android SDK 36.1.
2. Menaikkan `versionCode` secara otomatis & menandatanganinya dengan signing key yang konsisten (`debug.keystore.base64`).
3. Menerbitkan **`TradePulse-latest.apk`** terbaru di halaman **Releases** agar dapat langsung dipakai untuk **Update** tanpa menghapus aplikasi atau kehilangan data lokal.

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

## Arsitektur & Pipeline Auto-Update APK

```text
Push Update (AI Studio / Git) ──▶ GitHub Actions (.github/workflows/build-and-release-apk.yml)
                                       │
                                       ├── 1. Setup JDK 21 + Android SDK (API 36.1) + Gradle 9.3.1
                                       ├── 2. Restore debug.keystore (SHA-1/256 konsisten)
                                       ├── 3. Hitung versionCode monotonik & versionName
                                       ├── 4. Build :app:assembleDebug APK
                                       └── 5. Publish ke GitHub Releases (TradePulse-latest.apk)
```

---

<details>
<summary><b>Panduan Developer: Build Lokal & Pengujian</b></summary>

#### Prasyarat
- JDK 21 (Temurin / OpenJDK)
- Android SDK Platform 36.1 (`minSdk = 24`, `targetSdk = 36`)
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
- Snapshot repositori: [`apk/TradePulse-latest.apk`](apk/TradePulse-latest.apk) (verifikasi integritas SHA-256 di [`apk/TradePulse-latest.apk.sha256`](apk/TradePulse-latest.apk.sha256)).

</details>
