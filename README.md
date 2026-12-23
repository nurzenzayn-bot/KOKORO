<div align="center">

<img src="app/src/main/res/drawable/ic_kokoro_foreground_1797609148882.jpg" alt="KOKORO Logo" width="120" style="border-radius: 28px;" />

# KOKORO (`com.kokoro.id`)

**Komunikasi Suara, Video, & Pesan Gratis Cukup dengan 6 Digit Angka**

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-30D158?style=for-the-badge&logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](app/src/main/java/com/example/MainActivity.kt)
[![WebRTC](https://img.shields.io/badge/VoIP-Stream%20WebRTC-FF5A5F?style=for-the-badge&logo=webrtc&logoColor=white)](app/src/main/java/com/example/call/WebRtcManager.kt)
[![Firebase](https://img.shields.io/badge/Backend-Firestore%20%26%20Google%20Auth-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](firestore.rules)
[![Release](https://img.shields.io/badge/Build-Signed%20Release%20APK-0A84FF?style=for-the-badge&logo=githubactions&logoColor=white)](.github/workflows/release.yml)

[✨ Fitur Utama](#-fitur-utama) • [🏗️ Arsitektur & Alur](#️-arsitektur--alur-panggilan) • [📅 Timeline Rilis](#-timeline-rilis-otomatis) • [🚀 Rilis & Update In-App](#-rilis-apk--pembaruan-in-app)

</div>

---

## 💡 Apa itu KOKORO?

**KOKORO** adalah aplikasi komunikasi Android berbasis **VoIP WebRTC** gratis tanpa biaya pulsa atau kartu SIM. Setiap perangkat cukup memilih **6 digit angka unik** (misalnya `082-419`) sebagai identitas panggilan—pengguna bisa langsung menelepon suara, melakukan *video call*, menyimpan kontak, melihat riwayat, dan berkirim pesan cepat antar perangkat.

Antarmuka KOKORO dirancang mengikuti sistem desain **BitChord Liquid Glass** dengan dukungan tema **Dark AMOLED (`#000000`)**, **Light (`#FFFFFF`)**, sudut *continuous squircle*, *progressive fade scrims*, dan kontrol kaca transparan dinamis (*Haze backdrop blur*).

---

## ✨ Fitur Utama

| Modul | Kemampuan Interaktif |
| :--- | :--- |
| 🔢 **Identitas 6-Digit Bebas** | Pengguna memilih sendiri 6 digit angka unik dengan pengecekan ketersediaan *real-time*, saran acak, serta klaim atomik via transaksi Firestore (dapat diganti kapan saja di Pengaturan). |
| 📞 **Telepon & Video Gratis (WebRTC)** | Panggilan suara & video *peer-to-peer* terenkripsi via STUN dengan kontrol *Mute*, *Speakerphone*, *Toggle Kamera*, *Flip Kamera*, *Quick Chat* dalam panggilan, serta mode *Floating Mini-Call Bar*. |
| 💬 **Pesan Teks Instan** | Tab percakapan terpisah maupun *drawer* pesan cepat langsung di layar panggilan aktif. |
| 👥 **Kontak & Riwayat** | Penyimpanan kontak 6-digit dengan penanda favorit serta riwayat panggilan masuk, keluar, dan tak terjawab. |
| 🌓 **BitChord Liquid Glass UI** | Dukungan tema Sistem / Dark AMOLED / Light mode serta sakelar **Efek Liquid Glass Dinamis** (`IosSwitch`) untuk menghemat baterai. |
| 🔄 **Update In-App via GitHub Releases** | Aplikasi memeriksa rilis terbaru di GitHub secara otomatis atau manual dari menu Pengaturan dan mengarahkan unduhan APK rilis terbaru langsung dari ponsel. |

---

## 🏗️ Arsitektur & Alur Panggilan

<details>
<summary><b>🔍 Klik untuk melihat diagram alur signaling WebRTC & klaim 6-digit</b></summary>

```mermaid
sequenceDiagram
    autonumber
    participant A as Perangkat Pemanggil (ID: 120488)
    participant FS as Firebase Firestore (Signaling & Registry)
    participant B as Perangkat Penerima (ID: 774901)

    A->>FS: Cek numberRegistry/774901
    FS-->>A: Pemilik terverifikasi (uid B)
    A->>A: WebRtcManager.ensureInitialized() (Dispatchers.Default)
    A->>FS: Buat calls/{callId} + SDP Offer + status "ringing"
    FS-->>B: Snapshot listener mendeteksi panggilan masuk
    B->>B: Tampilkan CallOverlaySheet (Terima / Tolak)
    B->>FS: Tulis SDP Answer + status "connected"
    A<<-->>B: Pertukaran ICE Candidates via calls/{callId}/candidates
    A<<==>>B: Media Suara & Video P2P Langsung (WebRTC)
```

</details>

<details>
<summary><b>🎨 Klik untuk melihat spesifikasi desain BitChord Liquid Glass</b></summary>

- **Tipografi**: `Plus Jakarta Sans` (Display / Angka Dialer) & `Inter` (Body / Label UI).
- **Palet Warna**:
  - Dark AMOLED: Background `#000000`, Surface `#121214`, Aksen iOS Green `#30D158`, Aksen iOS Blue `#0A84FF`.
  - Light Mode: Background `#FFFFFF`, Surface `#F4F4F6`, Aksen `#248A3D`.
- **Geometri & Gerakan**: `ContinuousCornerShape` (*squircle*), 16-stop *Smootherstep* bottom fade scrim, serta transisi overlay panggilan *critically damped spring* (`stiffness = 195f`).

</details>

<details>
<summary><b>📂 Klik untuk melihat struktur kode utama</b></summary>

- `app/src/main/java/com/example/MainActivity.kt` — Root navigasi Compose, izin runtime, & pemicu cek update.
- `app/src/main/java/com/example/call/WebRtcManager.kt` — Mesin WebRTC *lazy* off-main-thread + deteksi HW AEC/NS otomatis.
- `app/src/main/java/com/example/call/CallCoordinatorViewModel.kt` — Koordinasi panggilan masuk/keluar, ICE candidates, & timer.
- `app/src/main/java/com/example/data/HexaRepository.kt` — Transaksi klaim 6-digit, kontak, riwayat, & pesan Firestore.
- `app/src/main/java/com/example/data/GitHubUpdateChecker.kt` — Klien OkHttp GitHub Releases API untuk pembaruan in-app.
- `app/src/main/java/com/example/ui/` — Seluruh layar dan komponen BitChord Liquid Glass.
- `.github/workflows/release.yml` — Pipeline CI/CD otomatis APK Release, pembaruan timeline, dan GitHub Releases.

</details>

---

## 📅 Timeline Rilis Otomatis

> Tabel di bawah ini diperbarui **secara otomatis** oleh GitHub Actions setiap kali ada *push* ke `main` atau tag versi baru (`v*.*.*`).

<!-- TIMELINE:START -->
| Versi | Build | Tanggal (WIB) | Commit | Ringkasan Perubahan | Unduhan |
| :--- | :---: | :--- | :---: | :--- | :---: |
| [v1.0.16](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.16) | `16` | 23 Dec 2026, 22:53 WIB | `2682e57` | Merge pull request #7 from nurzenzayn-bot/fix/send-message-permission-denied | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.16/KOKORO-v1.0.16-release.apk) |
| [v1.0.15](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.15) | `15` | 23 Dec 2026, 22:21 WIB | `febe41e` | Merge pull request #6 from nurzenzayn-bot/feat/blocklist-and-badge | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.15/KOKORO-v1.0.15-release.apk) |
| [v1.0.14](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.14) | `14` | 23 Dec 2026, 14:56 WIB | `49acbc1` | Merge pull request #5 from nurzenzayn-bot/fix/call-connect-and-contrast | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.14/KOKORO-v1.0.14-release.apk) |
| [v1.0.12](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.12) | `12` | 23 Dec 2026, 13:32 WIB | `4ebbc3e` | Merge pull request #3 from nurzenzayn-bot/feat/search-filter-share | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.12/KOKORO-v1.0.12-release.apk) |
| [v1.0.11](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.11) | `11` | 23 Dec 2026, 11:41 WIB | `1622459` | Merge pull request #2 from nurzenzayn-bot/fix/ci-jdk21 | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.11/KOKORO-v1.0.11-release.apk) |
| [v1.0.9](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.9) | `9` | 19 Dec 2026, 14:45 WIB | `3f3fa04` | Fix incoming call build errors | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.9/KOKORO-v1.0.9-release.apk) |
| [v1.0.7](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.7) | `7` | 19 Dec 2026, 14:13 WIB | `3341aa9` | Fix top header blur obscuring status/title area | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.7/KOKORO-v1.0.7-release.apk) |
| [v1.0.6](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.6) | `6` | 19 Dec 2026, 13:32 WIB | `ee695f7` | Fix release build compile errors | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.6/KOKORO-v1.0.6-release.apk) |
| [v1.0.3](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.3) | `3` | 19 Dec 2026, 01:41 WIB | `87147f0` | Pembaruan aplikasi | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.3/KOKORO-v1.0.3-release.apk) |
| [v1.0.2](https://github.com/nurzenzayn-bot/KOKORO/releases/tag/v1.0.2) | `2` | 19 Dec 2026, 00:42 WIB | `00a3f28` | fix(build): resolve default_web_client_id dynamically, update CI workflow, and clean public docs | [APK Release](https://github.com/nurzenzayn-bot/KOKORO/releases/download/v1.0.2/KOKORO-v1.0.2-release.apk) |
| `v1.0.0` | `1` | 18 Des 2026, 23:45 WIB | `initial` | Rilis awal KOKORO (`com.kokoro.id`): WebRTC suara/video, klaim 6-digit, pesan, BitChord UI, & Update In-App GitHub | `KOKORO-v1.0.0-release.apk` |
<!-- TIMELINE:END -->

---

## 🚀 Rilis APK & Pembaruan In-App

### 1. Konfigurasi Build Release di GitHub Actions
Workflow [`.github/workflows/release.yml`](.github/workflows/release.yml) akan otomatis berjalan pada setiap `git push` ke `main` atau tag `v*` untuk:
1. Mengompilasi **Signed Release APK** (`./gradlew :app:assembleRelease`) — bukan APK debug.
2. Menyematkan `BuildConfig.GITHUB_REPO` (`${{ github.repository }}`), `versionCode`, dan `versionName` ke dalam APK.
3. Memperbarui tabel **Timeline Rilis** di `README.md` dan `CHANGELOG.md`.
4. Memublikasikan **GitHub Release** baru lengkap dengan berkas `KOKORO-vX.Y.Z-release.apk` dan checksum `.sha256`.


### 2. Cara Kerja Pembaruan In-App (GitHub Releases)
- Pada APK hasil rilis GitHub Actions, alamat repositori (`owner/repo`) otomatis tertanam di `BuildConfig.GITHUB_REPO`. Anda juga dapat mengubah/mengisi repositori GitHub secara manual melalui **Pengaturan → Pembaruan Aplikasi**.
- Setiap kali aplikasi dibuka (atau saat pengguna menekan **Periksa Pembaruan**), KOKORO memanggil endpoint resmi GitHub Releases (`GET /repos/{owner}/{repo}/releases/latest`).
- Jika versi tag di GitHub lebih baru dari versi terpasang, dialog pembaruan muncul lengkap dengan catatan rilis serta tombol **Unduh APK Rilis** untuk mengunduh versi terbaru langsung ke perangkat.
