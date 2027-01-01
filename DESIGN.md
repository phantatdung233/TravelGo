---
name: "TravelGo Transit M3 — Stitch Brand System"
slug: "travelgo-transit-m3"
schema: "v2"
platform:
  target: "android-mobile-portrait"
  language: "Kotlin"
  ui_framework: "Jetpack Compose Material 3"
  min_sdk: 26
  color_mode: "material3-brand-light-dark-with-user-override"
  locale: "vi-VN"
  reference_viewport: "360x800dp"
  supported_font_scales: [1.0, 1.3]
colors:
  source: "TravelGoLightColorScheme / TravelGoDarkColorScheme & semantic map/favorite tokens defined centrally in core/designsystem/theme/Color.kt"
  static_hex_allowed: false
  static_hex_exception: "app/src/main/java/com/travelgo/app/core/designsystem/theme/Color.kt"
  light:
    primary: "#0CA656"
    onPrimary: "#FFFFFF"
    primaryContainer: "#34D37B"
    onPrimaryContainer: "#003317"
    secondary: "#3A6846"
    secondaryContainer: "#BBEFC4"
    tertiary: "#944A00"
    tertiaryContainer: "#DD771A"
    surface: "#F4FCF1"
    surfaceContainerLowest: "#FFFFFF"
    surfaceContainerLow: "#EEF6EB"
    surfaceContainer: "#E8F0E6"
    surfaceContainerHigh: "#E3EAE0"
    surfaceContainerHighest: "#DDE5DB"
    outline: "#6D7B6E"
    outlineVariant: "#BCCABC"
    error: "#BA1A1A"
    errorContainer: "#FFDAD6"
  dark:
    primary: "#59DF89"
    onPrimary: "#00391A"
    primaryContainer: "#0CA656"
    onPrimaryContainer: "#BBEFC4"
    secondary: "#A0D3A9"
    secondaryContainer: "#215030"
    tertiary: "#FFB783"
    tertiaryContainer: "#944A00"
    surface: "#0E150F"
    surfaceContainerLowest: "#141C15"
    surfaceContainerLow: "#182019"
    surfaceContainer: "#1C251D"
    surfaceContainerHigh: "#252E26"
    surfaceContainerHighest: "#2F3830"
    outline: "#869487"
    outlineVariant: "#3D4A3F"
    error: "#FFB4AB"
    errorContainer: "#93000A"
  semantic_map_and_accent:
    RouteOutboundBlue: "#1E88E5"
    RouteReturnYellow: "#F59E0B"
    FavoriteYellow: "#F5C000"
    UserLocationBlue: "#1976D2"
    MapBusBadgeBorder: "#FFFFFF"
    MapBusOutboundGlyph: "#FFFFFF"
    MapBusReturnGlyph: "#1F1600"
    MapBadgeShadow: "#3D161D17"
typography:
  fontFamily: "Be Vietnam Pro (bundled offline in res/font/)"
  scale:
    headlineSmall:
      fontSize: "24sp"
      lineHeight: "32sp"
      weight: 600
      letterSpacing: "-0.25sp"
    titleMedium:
      fontSize: "16sp"
      lineHeight: "24sp"
      weight: 600
      letterSpacing: "0sp"
    bodyLarge:
      fontSize: "16sp"
      lineHeight: "24sp"
      weight: 400
      letterSpacing: "0.25sp"
    bodyMedium:
      fontSize: "14sp"
      lineHeight: "20sp"
      weight: 400
      letterSpacing: "0.15sp"
    labelSmall:
      fontSize: "12sp"
      lineHeight: "16sp"
      weight: 500
      letterSpacing: "0.25sp"
rounded:
  control: "12dp"
  card: "16dp"
  sheet: "28dp"
  dialog: "28dp"
  header_bottom: "28dp"
  chip: "full"
spacing:
  base_unit: "4dp"
  xxs: "4dp"
  xs: "8dp"
  sm: "12dp"
  md: "16dp"
  lg: "24dp"
  xl: "32dp"
  touch_target_min: "48dp"
states:
  mandatory: ["Loading", "Empty", "Error", "Success"]
---

## Overview

TravelGo là ứng dụng tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM trên Android 8.0+ (`minSdk = 26`), thiết kế cho thao tác một tay và nhìn rõ ngoài trời nắng tại trạm xe buýt theo hệ thiết kế Stitch.

Giao diện bám theo ba nguyên tắc:
1. Đọc nhanh ngoài đường: nền xanh nhạt dịu mắt (`#F4FCF1` sáng / `#0E150F` tối), thẻ trắng/nền nổi viền mảnh `1.dp` (`outlineVariant`), phần đầu màn hình bo tròn dưới `28.dp` mang màu thương hiệu `primary`, chữ nội dung tối thiểu `14sp`.
2. Hệ màu thương hiệu xanh–hổ phách thống nhất Light/Dark kèm tuỳ chọn `Giao diện` (`Theo hệ thống` / `Sáng` / `Tối`) lưu cục bộ (`ADR-0005`).
3. Ngôn ngữ tiếng Việt súc tích, dễ quét theo `GLOSSARY.md` (dùng font **Be Vietnam Pro** nhúng offline, hiển thị nhất quán giá vé đã chuẩn hoá, chọn `Số tuyến tối đa` `1 tuyến` / `2 tuyến` với thứ tự xếp hạng cố định `Ít chuyển`, và tách bạch các nhánh không có lộ trình / lỗi dịch vụ đi bộ).

## Colors

Bảng màu thương hiệu được khai báo duy nhất tại `com.travelgo.app.core.designsystem.theme.Color` (`core/designsystem/theme/Color.kt`) và cung cấp qua `TravelGoTheme`. Mọi file UI khác trong `core/designsystem/**`, `navigation/**` và `feature/*/ui/**` chỉ lấy màu qua `MaterialTheme.colorScheme.<role>` hoặc các semantic token khai báo trong `Color.kt`:

- `primary` / `onPrimary`: Phần đầu màn hình bo góc (`AppHeader` / `AppSubHeader`), nút hành động chính (Primary CTA), lối tắt `Tìm đường` trên `Trang chủ`, viên thuốc tab đang chọn trên `TravelGoBottomBar`, bộ chọn đang hoạt động, nét liền của chặng xe buýt và chip tuyến chính.
- `primaryContainer` / `onPrimaryContainer`: Biểu tượng nổi trên phần đầu màn hình và chip nhấn phụ.
- `secondaryContainer` / `onSecondaryContainer`: Lối tắt `Trạm gần` trên `Trang chủ`, nút đảo điểm, nhãn `Đi thẳng`, nhãn phiên bản / nguồn dữ liệu (`Đã đồng bộ`, `Offline`).
- `tertiary` / `tertiaryContainer`: Đường đi bộ thực tế (nét đứt), biểu tượng điểm đến / chặng đi bộ, pin trạm đang chọn trên bản đồ, chip tuyến xen kẽ, lối tắt `Hướng dẫn` trên `Trang chủ` và biểu tượng `Lịch sử tìm đường`.
- `surface` / `surfaceContainerLowest` / `surfaceContainerLow` / `surfaceContainer` / `surfaceContainerHigh` / `surfaceContainerHighest`: Nền màn hình gốc (`surface`), thẻ nội dung/ô tìm kiếm/bottom sheet/NavigationBar (`surfaceContainerLowest`), thẻ tuyến đi qua và nền bản đồ khi lỗi tile (`surfaceContainerLow`), thanh phân đoạn (`surfaceContainer`), khung giữ chỗ khi đang tải (`surfaceContainerHigh`) và lối tắt `Yêu thích` trên `Trang chủ` (`surfaceContainerHighest`).
- `onSurface` / `onSurfaceVariant`: Chữ chính (`onSurface`) và chữ phụ cho địa chỉ, khoảng cách, giờ hoạt động, mô tả phụ (`onSurfaceVariant`).
- `outline` / `outlineVariant`: Viền ô nhập liệu (`outline`), viền thẻ `1.dp` và đường phân cách (`outlineVariant`).
- `error` / `errorContainer`: Banner `Chưa bật vị trí`, cảnh báo `Cập nhật thất bại` và nút xác nhận xoá.

### Semantic Map & Favorite Tokens (`Color.kt`)

Ngoài `ColorScheme` Material 3, `core/designsystem/theme/Color.kt` định nghĩa tập trung 8 semantic token cho lớp bản đồ và trạng thái yêu thích:
- `RouteOutboundBlue` (`#1E88E5`) & `RouteReturnYellow` (`#F59E0B`): Nét vẽ lộ trình và huy hiệu xe buýt mô phỏng cho `Chiều đi` và `Chiều về`.
- `FavoriteYellow` (`#F5C000`): Biểu tượng lưu (`Bookmark`) cho `Trạm yêu thích` và `Tuyến yêu thích`.
- `UserLocationBlue` (`#1976D2`): Vòng và chấm định vị GPS của người dùng trên `TravelGoMap`.
- `MapBusBadgeBorder` (`#FFFFFF`), `MapBusOutboundGlyph` (`#FFFFFF`), `MapBusReturnGlyph` (`#1F1600`), `MapBadgeShadow` (`#3D161D17`): Viền, biểu tượng và bóng cho marker xe buýt mô phỏng trong `MapPinRenderer` / `TravelGoMapOverlays`.

### Brand Vector Drawables (`res/drawable/`)

Nền thương hiệu cho hai bề mặt đặc thù được khai báo bằng XML vector drawable thay vì gọi `Brush.*Gradient` trong mã Kotlin Compose (giữ `:app:verifyUiAntiSlop` xanh tuyệt đối):
- `HomeHeroBanner` (`feature/home/ui/HomeScreen.kt`): dùng `res/drawable/bg_home_hero_banner.xml` và biểu trưng `res/drawable/ic_travelgo_splash_logo.xml`.
- `InitialSyncScreen` (`feature/dataupdate/ui/InitialSyncScreen.kt`): dùng `res/drawable/bg_splash_emerald.xml` và `res/drawable/ic_travelgo_splash_logo.xml` kết hợp nét vẽ bản đồ tối giản trên `Canvas`.

### Web Admin (`admin-web/`) `@theme` Tokens

Giao diện quản trị Web Admin đồng bộ cùng hệ màu thương hiệu trong `admin-web/src/index.css` bằng Tailwind CSS 4 `@theme`:
- Thương hiệu & trạng thái: `--color-brand` (`#0ca656`), `--color-brand-hover` (`#0a8f49`), `--color-brand-soft` (`#bbefc4`), `--color-brand-ink` (`#1a4627`), `--color-danger` (`#ba1a1a`), `--color-danger-hover` (`#991515`).
- Bề mặt & chữ: `--color-surface` (`#f4fcf1`), `--color-surface-low` (`#eef6eb`), `--color-surface-high` (`#e3eae0`), `--color-outline` (`#bccabc`), `--color-ink` (`#161d17`), `--color-ink-muted` (`#3d4a3f`), `--color-ink-subtle` (`#6d7b6e`).
- Chiều tuyến trên bản đồ Leaflet: `--color-outbound` (`#1e88e5`), `--color-return` (`#f59e0b`), `--color-return-hover` (`#d97706`).
- Thành phần dùng chung trong `admin-web/src/components/ui/` (`Card`, `FormField`, `ModalShell`, `StatusBanner`) và toàn bộ page/panel dùng lớp Tailwind ngữ nghĩa (`bg-brand`, `text-ink-muted`, `border-outline`, v.v.), không viết mã màu hex tùy ý (`-[#...]`) trong JSX/TSX.

## Typography

Ứng dụng nhúng offline bộ font **Be Vietnam Pro** (`Regular`, `Medium`, `SemiBold`, `Bold` trong `res/font/`, hỗ trợ trọn vẹn dấu tiếng Việt và `fontScale` từ `1.0` đến `1.3`). `Type.kt` định nghĩa đầy đủ cả 15 cấp chữ Material 3 với `BeVietnamProFontFamily`, trong đó tuỳ biến rõ 5 cấp chữ chính:

- `headlineSmall` (`24sp / 32sp`, SemiBold): Tiêu đề màn hình cấp cao (`Tuyến xe buýt`, `Yêu thích`, `Cài đặt`, tên trạm nổi bật, tiêu đề màn con).
- `titleMedium` (`16sp / 24sp`, SemiBold): Tên tuyến, tên trạm, thời gian ước tính trên thẻ phương án, tiêu đề mục.
- `bodyLarge` (`16sp / 24sp`, Regular): Dòng mô tả chính, nội dung ô nhập, tên điểm đi/đến.
- `bodyMedium` (`14sp / 20sp`, Regular): Giờ hoạt động, khoảng cách, giãn cách, thông tin phụ.
- `labelSmall` (`12sp / 16sp`, Medium): Nhãn chip tuyến, giá vé trên `FarePill`, giãn cách ngắn, nhãn lối tắt.

## Layout

- Khung tham chiếu: điện thoại dọc (Compact Portrait `360 × 800 dp`), một `Activity` duy nhất bật `enableEdgeToEdge()`.
- Lưới khoảng cách (`Spacing.kt`): `xxs = 4.dp`, `xs = 8.dp`, `sm = 12.dp`, `md = 16.dp`, `lg = 24.dp`, `xl = 32.dp`, `minTouchTarget = 48.dp`.
- Khung điều hướng (`MainScaffold`):
  - `NavigationBar` cố định dưới đáy gồm 5 tab theo thứ tự `Trang chủ` · `Yêu thích` · `Bản đồ` · `Tuyến` · `Cài đặt` và hiển thị xuyên suốt trên mọi màn hình (kể cả các màn con như `Tìm đường`, `Phiên bản dữ liệu`, `Chi tiết tuyến`, `Chi tiết trạm`). Mục `Bản đồ` ở chính giữa nổi bật với nút tròn biểu tượng bản đồ (không hiện nhãn chữ) đặt trong rãnh khoét lõm hình tròn.
  - `Trang chủ` gồm `HomeHeroBanner`, thanh tìm kiếm ghim đầu màn hình, hàng 4 lối tắt (`Tìm đường` · `Trạm gần` · `Hướng dẫn` · `Yêu thích`), bản đồ thu nhỏ và mục gần đây / đã lưu.
  - Tab `Yêu thích` chia 2 mục `Trạm` và `Tuyến` kèm ô tìm kiếm lọc cục bộ.
- Tối đa 1 Primary CTA: mỗi màn hình hoặc bottom sheet chỉ đặt tối đa 1 nút `Button` (filled, bo tròn `CircleShape`) cho hành động chính.

## Elevation & Depth

- Phân tầng bằng bề mặt tonal (`surface` → `surfaceContainerLowest`) kết hợp viền `1.dp` (`outlineVariant`) và viền `2.dp` (`primary`) cho thẻ đang chọn; không dùng bóng đổ dày hay hiệu ứng kính mờ.
- Chỉ mở tối đa 1 lớp phủ (`ModalBottomSheet` hoặc `AlertDialog`) tại một thời điểm.

## Shapes

Khai báo tập trung trong `core/designsystem/theme/Shape.kt` và `core/designsystem/components/`:
- Control & TextField (`Shapes.medium` = `12.dp`): ô nhập liệu, khung biểu tượng phụ.
- Card & Map Preview (`Shapes.large` = `16.dp`): thẻ nội dung, bản đồ thu nhỏ `200.dp`.
- Bottom Sheet, Dialog & Header Bottom (`Shapes.extraLarge` = `28.dp`): đỉnh `ModalBottomSheet` / `BottomSheetScaffold`, khung `AppDialog`, cạnh dưới `AppHeader`.
- Button, Search Pill, Selector & Route Badge (`CircleShape` / full-round).

## Components

### 1. Primitives & Shared Components (`core/designsystem/`)
- Dùng thành phần chuẩn từ `androidx.compose.material3` và `material-icons-extended`.
- Thành phần dùng chung (`core/designsystem/components/` & `core/designsystem/map/`): `AppHeader`, `AppSubHeader`, `AppCard`, `AppSheetDragHandle`, `AppSheetTopShape`, `AppPillSearchField`, `AppDialog`, `RouteBadgePill`, `FarePill`, `AppEmptyCard`, `AppErrorBanner`, `AppRetryCard`, `AppSkeletonCard`, `KeyboardDismissContainer`, `MapPreviewOpenButton`, `PlacePickerSheet`, `SearchResultComponents`, `VerticalScrollbar`, `TravelGoMap` (cùng `PlanCard` trong `feature/journey/ui/`).
- Thẻ thông tin trạm trên màn `Bản đồ` nổi lơ lửng (`Shapes.extraLarge`, bo tròn cả 4 góc, cách mép ngang `12.dp` và cách thanh điều hướng dưới `16.dp`), không có thanh kéo trên đỉnh; nút định vị bản thân đặt góc trên bên phải dưới thanh tìm kiếm và tự thu gọn thẻ trạm khi chạm.

### 2. Bốn trạng thái bắt buộc
Mọi màn hình hoặc bottom sheet có tải hay truy vấn dữ liệu đều xử lý đủ 4 trạng thái (`Loading`, `Empty`, `Error`, `Success`), hiển thị rõ ràng và không cắt chữ ở cả `fontScale = 1.0f` và `1.3f`.

## Do's and Don'ts

### Do's
- Lấy màu từ `MaterialTheme.colorScheme.*` hoặc semantic token trong `Color.kt`, kiểu chữ từ `MaterialTheme.typography.*` và khoảng cách từ `Spacing.*`.
- Khai báo toàn bộ mã màu thương hiệu Android duy nhất trong `core/designsystem/theme/Color.kt` (và token Web Admin trong `admin-web/src/index.css`).
- Giữ rõ thông điệp tách bạch cho các nhánh không có kết quả (`NoRoute`, `OriginTooFar`, `DestinationTooFar`, `WalkUnavailable`, `DataUnavailable`) và giữ cụm `"trên mạng tuyến nền"`.

### Don'ts
- Không hardcode mã màu hex (`Color(0x...)`, `Color.parseColor(...)`) ngoài `core/designsystem/theme/Color.kt`. Task `:app:verifyUiAntiSlop` kiểm tra tự động quy tắc này khi build.
- Không dùng gradient trang trí trong mã Kotlin Compose (`Brush.linearGradient`, `radialGradient`, `sweepGradient`), glassmorphism hoặc bóng đổ dày (các nền thương hiệu đặc thù đặt trong XML vector drawable `res/drawable/`).
- Không gắn nút hay luồng theo dõi GPS trực tiếp từ máy chủ khi chưa có dịch vụ thực tế, và không bịa dữ liệu tách rời nguồn. Ngoại lệ được phép: hiển thị vị trí xe buýt đang di chuyển mô phỏng và dự báo thời gian xe tới trạm (ETA) tính tất định hoàn toàn trên thiết bị từ chính `Bộ dữ liệu nền` (`Đoạn hình dạng`, `Lượt trạm`, `Giãn cách`, thời gian chuyến).
