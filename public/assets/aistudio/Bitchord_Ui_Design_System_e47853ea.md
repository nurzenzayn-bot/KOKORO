# BitChord UI Design System & Implementation Reference

Dokumen ini merangkum arsitektur desain antarmuka, *design tokens*, parameter shader, dimensi komponen, dan fisika animasi dari repositori **[kushagrasinghx/BitChord](https://github.com/kushagrasinghx/BitChord)**. Referensi ini dirancang agar siap digunakan kembali sebagai panduan saat membangun antarmuka bergaya **Apple Music / iOS 26 Liquid Glass** menggunakan **Jetpack Compose**.

## 1. Filosofi & Fondasi Teknis

BitChord dibangun di atas **Jetpack Compose (Material 3)** dan **Compose Multiplatform (`sharedUi`)**, namun mengganti hampir seluruh permukaan visual, tipografi, bentuk sudut, ikon, dan fisika gerak dengan bahasa desain Apple Music & iOS modern.

| Komponen Stack | Library / Implementasi di BitChord | Fungsi Utama |
| :--- | :--- | :--- |
| UI Framework | Jetpack Compose + Material 3 (`1.7.3` / BOM `2024.12.01`) | Struktur layar, tema dasar, `SharedTransitionScope` |
| Liquid Glass | `Kyant0/backdrop` (vendored di `ui/components/backdrop`) | Blur real-time, *lens refraction*, *chromatic aberration*, *highlight* tepi |
| Frosted Blur | `dev.chrisbanes.haze:haze:1.3.1` & `haze-materials` | *Progressive blur* untuk top bar ala Telegram dan dialog |
| Ikonografi | `Jetpack_SF_Symbols` (`sfsymbols-android:1.1.1`) | Ikon vektor SF Symbols untuk pengaturan dan menu bergaya iOS |
| Gambar & Warna | `Coil 3` (`3.0.4`) + `androidx.palette:palette-ktx:1.0.0` | Pemuatan *artwork* dan ekstraksi palet warna dinamis |
| Media & Canvas | `AndroidX Media3` (`1.11.1`) | *Animated album canvas* dan ekspor video lirik |

## 2. Sistem Warna (`ui/theme/Theme.kt`)

BitChord menggunakan palet dasar **monokrom kontras tinggi** agar warna *artwork* album menjadi fokus utama tanpa bertabrakan dengan warna aksen sistem.

| Token Material 3 | Dark Mode (AMOLED) | Light Mode | Catatan Penggunaan |
| :--- | :--- | :--- | :--- |
| `background` | `#000000` | `#FFFFFF` | Latar halaman utama (hitam pekat AMOLED) |
| `surface` | `#0D0D0F` | `#F7F7F9` | Permukaan dasar kartu/kontainer |
| `surfaceVariant` | `#1C1C1E` | `#F2F2F7` | Setara `secondarySystemBackground` iOS |
| `onSurfaceVariant` | `#8E8E93` | `#6E6E73` | Setara `systemGray` iOS untuk metadata/subjudul |
| `outline` | `#2C2C2E` | `#E5E5EA` | Garis pemisah tipis (*hairline divider*) |
| `primary` / `onPrimary` | `#FFFFFF` / `#000000` | `#000000` / `#FFFFFF` | Aksen netral adaptif tema |
| `AccentRed` | `#FA2D48` | `#FA2D48` | Merah khas Apple Music (khusus elemen tertentu seperti badge Replay) |

## 3. Tipografi Kalibrasi Presisi (`ui/theme/Theme.kt`)

BitChord memakai font **SF Pro Display**, tetapi menerapkan dua koreksi optik penting agar tampilannya di Android identik dengan iOS:

1. **Weight Shift Satu Tingkat Lebih Ringan**: Karena rendering font di Android/Compose cenderung tampak lebih tebal dibanding iOS, setiap bobot dipetakan satu tingkat lebih ringan:
   - `FontWeight.W400` & `W500` → `sf_pro_display_regular`
   - `FontWeight.W600` → `sf_pro_display_medium`
   - `FontWeight.W700` → `sf_pro_display_semibold`
   - `FontWeight.W800` → `sf_pro_display_bold`
2. **Optical Letter Spacing**: Ukuran kecil di bawah 20sp diberi *tracking* lebih longgar (meniru *SF Pro Text*), sementara judul besar dirapatkan.

| Style Token | Weight (Scale) | Ukuran | Letter Spacing |
| :--- | :--- | :--- | :--- |
| `displayLarge` | `W800` (Bold) | `34.sp` | `-0.5.sp` |
| `headlineLarge` | `W800` (Bold) | `30.sp` | `-0.4.sp` |
| `headlineMedium` | `W700` (Semibold) | `22.sp` | `-0.25.sp` |
| `titleLarge` | `W700` (Semibold) | `20.sp` | `-0.2.sp` |
| `titleMedium` | `W600` (Medium) | `16.sp` | `+0.05.sp` |
| `bodyLarge` | `W400` (Regular) | `16.sp` | `+0.2.sp` |
| `bodyMedium` | `W400` (Regular) | `14.sp` | `+0.3.sp` |
| `labelMedium` | `W600` (Medium) | `12.sp` | `+0.25.sp` |
| `labelSmall` | `W600` (Medium) | `11.sp` | `+0.3.sp` |

## 4. Geometri Sudut: Apple Squircle (`ContinuousCornerShape.kt`)

Alih-alih `RoundedCornerShape` standar (yang memiliki lompatan kelengkungan mendadak di pertemuan busur dan garis lurus), BitChord memakai `ContinuousCornerShape` yang mewarisi `CornerBasedShape`.

- **Konstruksi Kurva**: Menggunakan pendekatan *corner smoothing* ala Figma/iOS—setiap sudut 90° dibagi menjadi busur lingkaran yang lebih pendek di tengah, diapit dua kurva Bézier kubik (`cubicTo`) yang melandai halus ke sisi lurus.
- **Keuntungan Teknis**: Karena tetap merupakan turunan `CornerBasedShape`, shader *lens refraction* dan *highlight* pada `Kyant0/backdrop` tetap bisa membaca radius sudutnya secara langsung.
- **Pengecualian**: Bilah navigasi kapsul dan tombol pil penuh tetap memakai `RoundedCornerShape(percent = 50)`.

## 5. Efek Kaca: Liquid Glass & Progressive Blur

### A. Liquid Glass (`ui/components/LiquidGlass.kt`)

Membutuhkan Android 12+ (`Build.VERSION_CODES.S` / API 31) untuk `RenderEffect`, dan Android 13+ (`TIRAMISU` / API 33) untuk efek *lens refraction*.

| Parameter | Nilai Standar | Mode Performa (`glassPerformance`) | Keterangan |
| :--- | :--- | :--- | :--- |
| `VIBRANCY` | `1f` (`saturation = 1.5f`) | `1f` | Meningkatkan saturasi latar di balik kaca |
| `BLUR_RADIUS_DP` | `8.dp` | `16.dp` (`FROST_BLUR_RADIUS_DP`) | Blur digandakan saat lensa dimatikan agar teks tetap kabur |
| `RESOLUTION_SCALE` | `0.33f` (~11% piksel) | `0.25f` (~6% piksel) | *Downsampling* krusial agar 6 permukaan kaca tetap 60–120 FPS |
| `LENS_HEIGHT` / `LENS_AMOUNT` | `0.5f` × `48.dp` (`24.dp`) | Nonaktif | Disertai `depthEffect = true` & `chromaticAberration = true` |
| `SURFACE_OPACITY` | `0.4f` | `0.4f` | Tint `#FAFAFA` (Light) atau `#121212` (Dark) |
| `GLASS_EDGE_WIDTH` / `COLOR` | `0.5.dp` / `White 10%` | `0.5.dp` / `White 10%` | Garis tepi *hairline* saat efek kaca/highlight tidak aktif |

**Aturan Kontras di Atas Kaca**:
- **Warna Ikon/Teks (`glassContentColor`)**: Selalu hitam murni (`Color.Black`) di Light Mode dan putih murni (`Color.White`) di Dark Mode—tidak memakai abu-abu `onSurface` karena latar kaca selalu berubah.
- **Indikator Tab Aktif (`glassIndicatorColor`)**: Putih transparan di kedua tema (`White 50%` di Light Mode, `White 14%` di Dark Mode) agar tab terpilih tampak terangkat (*lifted*), bukan tenggelam.
- **Varian Ringan**:
  - `Modifier.lightweightLiquidGlass`: Mempertahankan *tint*, `Highlight.Default`, dan *hairline* tanpa menangkap *backdrop* (cocok untuk latar statis).
  - `Modifier.liquidGlassRim`: Hanya menggambar kilau tepi (*directional highlight*) untuk komponen yang mempertahankan warna isiannya sendiri.
  - **Fallback `reduceDynamicBlur`**: Diubah menjadi latar `surface` solid + border `0.5.dp` `White 10%`.

### B. Progressive Top Blur & Bottom Scrim (`TopFadeBlur.kt`, `BottomFadeScrim.kt`, `FadeCurve.kt`)

- **TopFadeBlur (Haze)**: `BLUR_MAX = 24.dp`, `FADE_RUN = 16.dp` di bawah kontrol *top bar*, mulai memudar di `FOOT_FADE_START = 0.6f` menggunakan `8` titik stop gradien.
- **BottomFadeScrim**: Tinggi `180.dp` untuk *tab bar* saja, dan meluas menjadi `254.dp` saat *mini player* menumpuk di atasnya.
- **Kurva Anti-Banding (`FadeCurve.kt`)**: Semua gradien pudar menggunakan rumus **Perlin Smootherstep** (`6t⁵ - 15t⁴ + 10t³`) yang dipotong menjadi `FADE_CURVE_STOPS = 16` stop. Turunan pertama dan keduanya bernilai 0 di ujung awal dan akhir sehingga mata tidak pernah melihat garis batas awal/akhir gradien.

## 6. Navigasi Mengambang & Mini Player (`GlassNavBar.kt`, `FloatingBottomBar.kt`)

Bilah navigasi mengadopsi pola *floating capsule* iOS 26 yang menyatu dengan *mini player* melalui `SharedTransitionScope`.

| Elemen / Properti | Nilai Exact | Catatan |
| :--- | :--- | :--- |
| `NAV_BAR_GUTTER` | `19.dp` | Margin kiri-kanan bilah mengambang |
| `NAV_BAR_LIFT` | `6.dp` | Jarak di atas `GESTURE_BAR_FLOOR` (`15.dp`), total `21.dp` dari bawah |
| `PILL_INSET` | `4.dp` | Jarak pil seleksi di dalam kontainer bar |
| `TAB_ICON_SIZE` | `28.dp` | Dengan `TAB_VERTICAL_PADDING = 6.5.dp` & `TAB_ICON_LABEL_GAP = 1.dp` |
| Tinggi Bar (Expanded / Inline) | `62.dp` / `48.dp` | `INLINE_LIFT = 7.dp`, `INLINE_GUTTER = 28.dp`, `INLINE_SPACING = 14.dp` |
| Mini Player Artwork | `30.4.dp` (radius `5.7.dp`) | Padding kiri `16.dp` agar sudut kotak tidak menabrak kurva kapsul |
| Mini Player Typography | Judul `13.sp` (`W700`, `+0.15.sp`), Artis `12.sp` (`+0.35.sp`) | Jarak pusat tombol Play & Next: `44.dp` (identik dengan Apple) |
| Spring Pil Seleksi (`GlassSpring`) | `dampingRatio = 0.72f`, `stiffness = 320f` | Disertai efek elastis `STRETCH = 0.16f` dan `SQUASH = 0.5f` saat digeser |

## 7. Komponen Native iOS & Fisika Gerak

### A. Fisika *Player Sheet* (`PlayerSheetMotion.kt`)
- Menggunakan pegas ***critically damped*** (tanpa pantulan / *zero bounce*) dengan `SLIDE_STIFFNESS = 195f` dan ambang berhenti `SLIDE_SETTLED_PX = 0.5f` (durasi respons ~0,45 detik).
- Karakter gerak: meluncur cepat di awal lalu melambat panjang saat mendarat, memberi waktu bagi mata mengikuti transisi *artwork* ke posisinya.

### B. `IosSwitch` (`IosSwitch.kt`)
- **Dimensi**: Track `64.dp × 28.dp`, Thumb `40.dp × 24.dp`, `ThumbPadding = 2.dp`, bayangan thumb `2.dp` `CircleShape`, dibungkus `minimumInteractiveComponentSize()` (target sentuh 48dp).
- **Warna**: Aktif selalu hijau iOS (`#30D158` Dark / `#34C759` Light), nonaktif `#8E8E93` (`36%` Dark / `22%` Light).
- **Animasi & Haptik**: Posisi thumb memakai `spring(dampingRatio = 0.78f, stiffness = 700f)`. Saat ditekan, thumb memanjang ke arah tujuan dengan `scaleX = 1.18f` (`dampingRatio = 0.7f, stiffness = 900f`) menggunakan `TransformOrigin` dinamis, serta memicu haptik saat status berubah.

### C. Pendukung Pengalaman Sentuh
- **`IosOverscroll.kt`**: Efek pantulan *elastic overscroll* bergaya iOS di ujung daftar gulir.
- **`DisplayRefreshRates.kt`**: Pengelolaan *refresh rate* layar agar transisi pegas tetap mulus di layar 90Hz/120Hz.

## 8. Ekstraksi Warna Dinamis dari Artwork (`ArtworkPalette.kt`)

Setiap halaman rilis/artis/player tidak mengambil satu warna mentah, melainkan menghasilkan objek `ArtworkPalette` berisi 7 token siap pakai yang adaptif terhadap Dark/Light Mode:
`background`, `wash` (rata-rata warna tepi bawah *artwork* agar foto artis menyatu mulus ke halaman), `elevated` (isian tombol/chip), `accent` (sudah dikoreksi kontrasnya agar terbaca di atas `background`), `onBackground`, `onBackgroundVariant`, `divider`, serta `topBandLuminance` (untuk menentukan warna ikon *status bar*).

**Optimasi Kinerja & Kualitas Warna**:
- **Dua Tahap Quantization**: Pass pertama memakai `clearFilters = true` untuk `dominant` agar sampul gelap/monokrom tetap gelap (tidak terjebak warna kulit atau pinggiran *anti-aliasing*). Pass kedua memakai `clearFilters = false` khusus untuk memilih kandidat `accent` yang cerah.
- **Zero-Flash LRU Cache**: Menyimpan `128` entri `seedCache` (didekode pada ukuran `128px`). Jika sampul sudah pernah dibaca, halaman langsung terwarnai pada frame pertama (`snap()`). Jika baru pertama kali dilihat, warna bertransisi halus selama `TINT_FADE_MS = 260ms`.

## 9. Checklist Penerapan Cepat di Proyek Compose Baru

1. Terapkan skema warna netral AMOLED (`Theme.kt`) dan font *SF Pro Display* (atau *Inter/Plus Jakarta Sans* dengan *optical tracking* yang sama jika lisensi SF Pro tidak dipakai).
2. Ganti `RoundedCornerShape` pada kartu/dialog/panel dengan `ContinuousCornerShape` untuk sudut *squircle*.
3. Pasang *scrim* berbasis `smootherStep` (`16` stop) di atas dan bawah layar gulir sebelum menumpuk kontrol mengambang.
4. Gunakan `RenderEffect` / `Haze` pada API 31+ dengan `resolutionScale = 0.33f` dan sediakan *fallback* solid + border `0.5.dp` `White 10%` untuk perangkat lama atau mode hemat daya.
5. Gunakan *critically damped spring* (`stiffness ≈ 195f`) untuk transisi layar penuh, dan *underdamped spring* (`dampingRatio ≈ 0.72–0.78f`) untuk interaksi mikro seperti pil tab dan *switch*.
