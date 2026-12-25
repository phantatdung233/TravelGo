---
name: "TravelGo Transit M3"
slug: "travelgo-transit-m3"
schema: "v2"
platform:
  target: "android-mobile-portrait"
  language: "Kotlin"
  ui_framework: "Jetpack Compose Material 3"
  min_sdk: 26
  color_mode: "material3-dynamic-wallpaper-with-legacy-fallback"
  locale: "vi-VN"
  reference_viewport: "360x800dp"
  supported_font_scales: [1.0, 1.3]
colors:
  source: "API 31+ dynamicLightColorScheme / dynamicDarkColorScheme, API 26–30 lightColorScheme / darkColorScheme"
  static_hex_allowed: false
  roles:
    primary: "MaterialTheme.colorScheme.primary"
    onPrimary: "MaterialTheme.colorScheme.onPrimary"
    primaryContainer: "MaterialTheme.colorScheme.primaryContainer"
    onPrimaryContainer: "MaterialTheme.colorScheme.onPrimaryContainer"
    secondaryContainer: "MaterialTheme.colorScheme.secondaryContainer"
    onSecondaryContainer: "MaterialTheme.colorScheme.onSecondaryContainer"
    tertiary: "MaterialTheme.colorScheme.tertiary"
    tertiaryContainer: "MaterialTheme.colorScheme.tertiaryContainer"
    surface: "MaterialTheme.colorScheme.surface"
    surfaceContainerLow: "MaterialTheme.colorScheme.surfaceContainerLow"
    surfaceContainer: "MaterialTheme.colorScheme.surfaceContainer"
    surfaceContainerHigh: "MaterialTheme.colorScheme.surfaceContainerHigh"
    onSurface: "MaterialTheme.colorScheme.onSurface"
    onSurfaceVariant: "MaterialTheme.colorScheme.onSurfaceVariant"
    outline: "MaterialTheme.colorScheme.outline"
    outlineVariant: "MaterialTheme.colorScheme.outlineVariant"
    error: "MaterialTheme.colorScheme.error"
    onError: "MaterialTheme.colorScheme.onError"
    errorContainer: "MaterialTheme.colorScheme.errorContainer"
    onErrorContainer: "MaterialTheme.colorScheme.onErrorContainer"
typography:
  fontFamily: "Roboto (FontFamily.Default)"
  scale:
    headlineSmall:
      fontSize: "24sp"
      lineHeight: "32sp"
      weight: 400
      letterSpacing: "0sp"
    titleMedium:
      fontSize: "16sp"
      lineHeight: "24sp"
      weight: 500
      letterSpacing: "0.15sp"
    bodyLarge:
      fontSize: "16sp"
      lineHeight: "24sp"
      weight: 400
      letterSpacing: "0.5sp"
    bodyMedium:
      fontSize: "14sp"
      lineHeight: "20sp"
      weight: 400
      letterSpacing: "0.25sp"
    labelSmall:
      fontSize: "11sp"
      lineHeight: "16sp"
      weight: 500
      letterSpacing: "0.5sp"
rounded:
  control: "12dp"
  card: "16dp"
  sheet: "28dp"
  dialog: "28dp"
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

TravelGo là ứng dụng tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM trên Android 8.0+ (`minSdk = 26`), thiết kế cho thao tác một tay và nhìn rõ ngoài trời nắng tại trạm xe buýt.

Giao diện bám theo ba nguyên tắc:
1. Đọc nhanh ngoài đường: chữ nội dung tối thiểu `14sp`, phân cấp bằng độ đậm chữ và bề mặt container thay vì mảng màu trang trí.
2. Material You Dynamic Color trên Android 12+, bảng màu Material 3 mặc định trên Android 8–11 (`ADR-0005`).
3. Đúng thuật ngữ nghiệp vụ: giao diện tiếng Việt có dấu, dùng thuật ngữ trong `GLOSSARY.md` (ghi rõ `(ước tính)` cho thời gian, phân biệt `(chim bay)` với `Đi bộ`, tách riêng 3 trạng thái giá vé và 3 nhánh rỗng/lỗi khi tìm đường).

## Colors

TravelGo lấy mọi màu giao diện qua `MaterialTheme.colorScheme.<role>` do `TravelGoTheme` cấp từ màu động trên API 31+ hoặc bảng màu Material 3 mặc định trên API 26–30, không khai báo mã màu hex tĩnh:

- `primary` / `onPrimary`: Nút hành động chính (Primary CTA) trên màn hình, icon và nhãn tab đang chọn, nét liền của chặng xe buýt và marker trạm tiêu chuẩn.
- `primaryContainer` / `onPrimaryContainer`: Khung pill của tab đang chọn trên `NavigationBar`, `FilterChip` đang bật và chip Lộ trình quen thuộc (`Nhà ↔ Nơi làm việc`).
- `secondaryContainer` / `onSecondaryContainer`: Nền thẻ phương án đang chọn, kết hợp viền `primary` `2.dp` và icon dấu kiểm để người dùng không chỉ dựa vào màu.
- `tertiary` / `tertiaryContainer`: Đường đi bộ thực tế trên bản đồ (nét đứt) và chỉ báo chặng đi bộ trong timeline phương án, tách khỏi chặng xe buýt (`primary`).
- `surface` / `surfaceContainerLow` / `surfaceContainer` / `surfaceContainerHigh`: Nền màn hình gốc (`surface`), thẻ danh sách và phương án (`surfaceContainerLow`), thanh `NavigationBar` (`surfaceContainer`), `ModalBottomSheet` và khung bản đồ khi lỗi (`surfaceContainerHigh`).
- `onSurface` / `onSurfaceVariant`: Chữ chính cho tiêu đề, tên trạm (`onSurface`) và chữ phụ cho khoảng cách, địa chỉ, ghi công (`onSurfaceVariant`).
- `outline` / `outlineVariant`: Viền `OutlinedTextField` (`outline`), đường phân cách danh sách và nét đứt của Đoạn minh hoạ khi thiếu hình dạng đường (`outlineVariant`).
- `error` / `errorContainer`: Nhãn cảnh báo dữ liệu giá vé mâu thuẫn (`fareConflict`), thông báo lỗi dịch vụ và nút xác nhận xoá.

## Typography

Ứng dụng dùng font hệ thống Roboto (`FontFamily.Default`, hỗ trợ dấu tiếng Việt `ễ, ẩ, ổ` và `fontScale` từ `1.0` đến `1.3`) với đúng 5 cấp chữ trong `com.example.travelgo.ui.theme.Typography` (`Type.kt`):

- `headlineSmall` (`24sp / 32sp`, Regular): Tiêu đề màn hình cấp cao (`Trang chính`, `Tuyến`, `Thêm`, tiêu đề màn con).
- `titleMedium` (`16sp / 24sp`, Medium): Mã số hiệu tuyến (`RouteNo`), tên trạm, tổng thời gian ước tính trên thẻ phương án, tiêu đề mục.
- `bodyLarge` (`16sp / 24sp`, Regular): Tên tuyến đầy đủ, thông điệp trạng thái chính, nội dung ô nhập.
- `bodyMedium` (`14sp / 20sp`, Regular): Dòng thông tin phụ (địa chỉ trạm, khoảng cách, giãn cách, giá vé).
- `labelSmall` (`11sp / 16sp`, Medium): Chỉ dùng cho nhãn phụ (`* Bổ sung từ chiều ngược`, chú thích `Đoạn minh hoạ`, dòng ghi công `© OpenStreetMap contributors`), không dùng cho nội dung chính.

Quy ước định dạng chuỗi hiển thị:
- Giá vé: `7.000đ`, `15.000đ` (dấu chấm phân tách hàng nghìn, chữ `đ` viết liền không khoảng trắng). Ba trạng thái: đủ dữ liệu, `Chưa có dữ liệu giá vé` (`fareMissing`), và `<giá gốc> · Dữ liệu giá vé chưa thống nhất` (`fareConflict`).
- Thời gian: ghi `≈ {n} phút (ước tính)` hoặc `Đi bộ {m} m · ≈ {s} giây`.
- Khoảng cách: ghi rõ `Cách {m} m (chim bay)` hoặc `Đi bộ {m} m`.

## Layout

- Khung tham chiếu: điện thoại dọc (Compact Portrait `360 × 800 dp`), một `Activity` duy nhất bật `enableEdgeToEdge()`.
- Lưới khoảng cách (`Spacing.kt`): mọi `padding`, `Arrangement.spacedBy` và `Spacer` lấy từ đối tượng `Spacing`:
  - `Spacing.xxs` = `4.dp`: khoảng cách giữa icon nhỏ và nhãn trong badge.
  - `Spacing.xs` = `8.dp`: khoảng cách giữa các thẻ hoặc dòng thông tin liên quan.
  - `Spacing.sm` = `12.dp`: khoảng cách giữa các ô nhập liệu hoặc nhóm chip.
  - `Spacing.md` = `16.dp`: lề ngang tiêu chuẩn của màn hình và nội dung thẻ.
  - `Spacing.lg` = `24.dp`: khoảng tách giữa các khu vực nội dung lớn.
  - `Spacing.xl` = `32.dp`: khoảng đệm cho trạng thái rỗng và lỗi.
- Vùng chạm tối thiểu: mọi phần tử tương tác (nút, chip, dòng chọn, icon hành động) đạt tối thiểu `Spacing.minTouchTarget` (`48.dp × 48.dp`).
- Khung điều hướng (`MainScaffold`): `NavigationBar` cố định dưới đáy gồm 4 tab theo thứ tự `Trang chính` · `Bản đồ` · `Tuyến` · `Thêm`. Cấp `MainScaffold` không đặt `TopAppBar` chung; chỉ màn con đi sâu mới gắn `TopAppBar` có nút quay lại.
- Tối đa 1 Primary CTA: mỗi màn hình hoặc bottom sheet chỉ có tối đa 1 `Button` (filled) cho hành động chính (như nút `Tìm` trên màn tìm đường). Các hành động phụ (`Đảo điểm`, `Mở cài đặt`, `Huỷ`, `Mở yêu thích`) dùng `FilledTonalButton`, `OutlinedButton`, `TextButton` hoặc `AssistChip`.

## Elevation & Depth

- Phân tầng chiều sâu bằng màu bề mặt ngữ nghĩa (tonal surface containers) và viền mảnh `1.dp` (`outlineVariant`), giữ `shadowElevation` mặc định `0.dp` đến `1.dp` của Material 3.
- Chỉ mở tối đa 1 lớp phủ (`ModalBottomSheet` hoặc `AlertDialog`) tại một thời điểm; không mở chồng hai bottom sheet lên nhau.

## Shapes

Khai báo tập trung trong `com.example.travelgo.ui.theme.Shapes` (`Shape.kt`):
- Control & TextField (`Shapes.medium` = `12.dp`): ô nhập liệu, khối thông báo nhỏ.
- Card & Map Preview (`Shapes.large` = `16.dp`): thẻ phương án, bản đồ thu nhỏ `200.dp` trên màn hình chính.
- Bottom Sheet & Dialog (`Shapes.extraLarge` = `28.dp`): cạnh trên của `ModalBottomSheet` và khung `AlertDialog`.
- Chip & Navigation Indicator (`CircleShape` / full-round): `AssistChip`, `FilterChip`, chỉ báo tab.

## Components

### 1. Primitives chuẩn (`androidx.compose.material3`)
Chỉ dùng thành phần chuẩn của Material 3 và bộ icon `androidx.compose.material:material-icons-extended`:
- Điều hướng & khung: `Scaffold`, `TopAppBar`, `NavigationBar`, `NavigationBarItem`, `TabRow`, `Tab`.
- Hành động: `Button` (dành riêng cho Primary CTA), `FilledTonalButton`, `OutlinedButton`, `TextButton`, `IconButton`, `FloatingActionButton` (chỉ dùng cho nút về vị trí hiện tại trên bản đồ toàn màn hình), `SegmentedButton` (`SingleChoiceSegmentedButtonRow`).
- Nhập liệu & lọc: `OutlinedTextField`, `SearchBar`, `AssistChip`, `FilterChip`, `Switch`.
- Danh sách & khối: `LazyColumn`, `ListItem`, `Card`, `OutlinedCard`, `HorizontalDivider`.
- Lớp phủ & phản hồi: `ModalBottomSheet`, `BottomSheetScaffold`, `AlertDialog`, `SnackbarHost`, `LinearProgressIndicator`, `CircularProgressIndicator`.

### 2. Thành phần nghiệp vụ (`ui/components/`)
Các thành phần riêng của TravelGo (`PlanCard`, `StopListItem`, `StatusBadge`, `TravelGoMap`) được ghép từ các M3 primitives ở trên, không tự vẽ lại nền, viền hay ripple bằng `Canvas` hoặc `Box + Modifier.clickable` thô:
- Mọi trạng thái cảnh báo hoặc phân loại (`fareConflict`, `Đoạn minh hoạ`, `* Bổ sung từ chiều ngược`, `"Tuyến đặc biệt — không tham gia tìm đường"`) đều kèm nhãn chữ, không chỉ phân biệt bằng màu.
- Mọi khung bản đồ OpenStreetMap (cả chế độ thu nhỏ `200.dp` và toàn màn hình) luôn hiển thị dòng ghi công `© OpenStreetMap contributors`.

### 3. Bốn trạng thái bắt buộc
Mọi màn hình hoặc bottom sheet có tải hay truy vấn dữ liệu đều mô hình hoá trạng thái bằng `sealed interface` trong `ViewModel` và xử lý đủ 4 trạng thái:
1. `Loading`: hiển thị `LinearProgressIndicator` (cao `4.dp` ở đầu vùng nội dung/sheet) hoặc khung giữ chỗ nhẹ, kèm nút `Huỷ` nếu tác vụ gọi mạng; không treo `CircularProgressIndicator` lẻ loi giữa màn hình trắng.
2. `Empty`: thông báo tiếng Việt nêu rõ nguyên nhân (danh sách yêu thích trống, không có trạm trong bán kính `500 m`, không khớp từ khoá, hoặc `Không tìm thấy lộ trình phù hợp trên mạng tuyến nền`) kèm gợi ý bước tiếp theo.
3. `Error`: tách riêng từng loại lỗi (từ chối quyền vị trí, điểm đi/đến cách trạm quá `800 m`, lỗi mạng/dịch vụ đi bộ, lỗi tìm địa chỉ) kèm nút khôi phục (`Thử lại`, `Chọn lại`, `Mở cài đặt`).
4. `Success`: hiển thị dữ liệu thật không tràn chữ, không cắt mất mã số tuyến hay thời gian ước tính khi hệ thống đặt cỡ chữ lớn (`fontScale = 1.3f`).

## Do's and Don'ts

### Do's
- Lấy màu từ `MaterialTheme.colorScheme.*`, kiểu chữ từ `MaterialTheme.typography.*` và khoảng cách từ `Spacing.*`.
- Hoàn thiện và chạy pass test cho `domain/`, `data/` và `UiState` / `ViewModel` trước khi lắp ghép giao diện Compose.
- Dựng tên chiều tuyến từ trạm đầu → trạm cuối thật (`Bến Thành → Suối Tiên`) theo `GLOSSARY.md`.
- Tách riêng 3 thông điệp không có kết quả trên màn tìm đường (`NoRoute`, `OriginTooFar` / `DestinationTooFar`, `WalkUnavailable`) và giữ cụm `"trên mạng tuyến nền"` khi báo không có lộ trình.

### Don'ts
- Không hardcode mã màu hex (`Color(0x...)`, `Color.parseColor(...)` hoặc `<color>` tĩnh) trong `ui/**`. Task `:app:verifyUiAntiSlop` kiểm tra quy tắc này khi build.
- Không dùng dải màu chuyển sắc (`Brush.linearGradient`, `radialGradient`, `sweepGradient`), hiệu ứng kính mờ (glassmorphism / blur), bóng đổ dày hoặc animation trang trí.
- Không tự dựng lại button, text field, modal, bottom sheet hay dropdown từ `Box` + `clickable` khi `androidx.compose.material3` đã có sẵn.
- Không đặt quá 1 nút `Button` (filled Primary CTA) trên một màn hình hoặc dùng kích thước `sp`/`dp` lẻ ngoài hệ token.
- Không dùng từ `"nhanh nhất"`, không dùng nhãn `"Chiều đi"` / `"Chiều về"`, không gộp khoảng cách chim bay với khoảng cách đi bộ và không để chữ tiếng Anh trên giao diện người dùng.
