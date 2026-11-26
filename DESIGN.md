---
name: "TravelGo Transit M3"
slug: "travelgo-transit-m3"
schema: "v2"
platform:
  target: "android-mobile-portrait"
  language: "Kotlin"
  ui_framework: "Jetpack Compose Material 3"
  min_sdk: 31
  color_mode: "material3-dynamic-wallpaper"
  locale: "vi-VN"
  reference_viewport: "360x800dp"
  supported_font_scales: [1.0, 1.3]
colors:
  source: "dynamicLightColorScheme(context) / dynamicDarkColorScheme(context)"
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

TravelGo là ứng dụng tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM trên Android 12+ (`minSdk = 31`). Phong cách chủ đạo là **Utilitarian High-Contrast Transit** (thực dụng, tương phản cao ngoài trời nắng, thao tác một tay tại trạm xe buýt).

Mọi quyết định thị giác phục vụ ba ưu tiên cứng:
1. **Đọc nhanh ngoài đường**: chữ nội dung tối thiểu `14sp`, phân cấp bằng trọng lượng chữ và bề mặt container thay vì mảng màu trang trí.
2. **100% Material You Dynamic Color**: đồng bộ hoàn toàn với bảng màu rút trích từ hình nền thiết bị người dùng ở cả chế độ sáng và tối (`ADR-0005`).
3. **Trung thực dữ liệu nghiệp vụ**: giao diện tiếng Việt có dấu 100%, bám chặt thuật ngữ trong `GLOSSARY.md` (ghi rõ `(ước tính)` cho thời gian, phân biệt `(chim bay)` với `Đi bộ`, tách bạch 3 trạng thái giá vé và 3 nhánh rỗng/lỗi khi tìm đường).

## Colors

TravelGo **không sử dụng bảng mã màu hex tĩnh**. Mọi màu trên giao diện bắt buộc truy xuất qua `MaterialTheme.colorScheme.<role>` do `TravelGoTheme` cấp phát từ `dynamicLightColorScheme(context)` và `dynamicDarkColorScheme(context)`:

- **`primary` / `onPrimary`**: Nút hành động chính (Primary CTA) duy nhất trên màn hình, icon/nhãn tab đang chọn, nét vẽ **Chặng** xe buýt (nét liền) và marker trạm tiêu chuẩn.
- **`primaryContainer` / `onPrimaryContainer`**: Chỉ báo pill của tab đang chọn trên `NavigationBar`, `FilterChip` đang bật, và chip **Lộ trình quen thuộc** (`Nhà ↔ Nơi làm việc`).
- **`secondaryContainer` / `onSecondaryContainer`**: Nền thẻ **Phương án** đang được chọn (kết hợp viền `primary` `2.dp` và icon dấu kiểm để không chỉ phân biệt bằng màu).
- **`tertiary` / `tertiaryContainer`**: Dành riêng cho **Đường đi bộ thực tế** trên bản đồ (nét đứt) và chỉ báo chặng đi bộ trong timeline phương án, tách biệt thị giác với chặng xe buýt (`primary`).
- **`surface` / `surfaceContainerLow` / `surfaceContainer` / `surfaceContainerHigh`**: Nền màn hình gốc (`surface`), thẻ danh sách/phương án (`surfaceContainerLow`), thanh `NavigationBar` (`surfaceContainer`), và `ModalBottomSheet` / khối bản đồ lỗi (`surfaceContainerHigh`).
- **`onSurface` / `onSurfaceVariant`**: Chữ chính tiêu đề/tên trạm (`onSurface`) và chữ phụ khoảng cách/địa chỉ/ghi công (`onSurfaceVariant`).
- **`outline` / `outlineVariant`**: Viền `OutlinedTextField` (`outline`), đường phân cách danh sách và nét đứt của **Đoạn minh hoạ** thiếu hình dạng đường (`outlineVariant`).
- **`error` / `errorContainer`**: Nhãn cảnh báo dữ liệu giá vé mâu thuẫn (`fareConflict`), thông điệp lỗi dịch vụ và nút xác nhận hành động xoá.

## Typography

Sử dụng font hệ thống **Roboto** (`FontFamily.Default`, hỗ trợ đầy đủ dấu tiếng Việt `ễ, ẩ, ổ` và `fontScale` từ `1.0` đến `1.3`). Toàn ứng dụng khoá cứng **5 cấp chữ** trong `com.example.travelgo.ui.theme.Typography` (`Type.kt`):

- **`headlineSmall` (`24sp / 32sp`, Regular)**: Tiêu đề màn hình cấp cao (`Trang chính`, `Tuyến`, `Thêm`, tiêu đề màn con).
- **`titleMedium` (`16sp / 24sp`, Medium)**: Mã số hiệu **Tuyến** (`RouteNo`), tên **Trạm**, tổng **Thời gian ước tính** trên thẻ phương án, tiêu đề mục.
- **`bodyLarge` (`16sp / 24sp`, Regular)**: Tên tuyến đầy đủ, câu thông điệp trạng thái chính, nội dung ô nhập.
- **`bodyMedium` (`14sp / 20sp`, Regular)**: Dòng thông tin phụ (địa chỉ trạm, khoảng cách, giãn cách, giá vé).
- **`labelSmall` (`11sp / 16sp`, Medium)**: Chỉ dùng cho huy hiệu phụ (nhãn `* Bổ sung từ chiều ngược`, chú thích `Đoạn minh hoạ`, dòng ghi công `© OpenStreetMap contributors`). Không dùng cho văn bản nội dung chính.

**Quy ước định dạng chuỗi hiển thị**:
- **Giá vé**: `7.000đ`, `15.000đ` (dấu chấm phân tách hàng nghìn, chữ `đ` viết liền không khoảng trắng). Ba trạng thái bắt buộc: đủ dữ liệu, `Chưa có dữ liệu giá vé` (`fareMissing`), và `<giá gốc> · Dữ liệu giá vé chưa thống nhất` (`fareConflict`).
- **Thời gian**: luôn ghi `≈ {n} phút (ước tính)` hoặc `Đi bộ {m} m · ≈ {s} giây`.
- **Khoảng cách**: luôn ghi rõ `Cách {m} m (chim bay)` hoặc `Đi bộ {m} m`.

## Layout

- **Khung tham chiếu**: Điện thoại dọc (Compact Portrait `360 × 800 dp`), một `Activity` duy nhất bật `enableEdgeToEdge()`.
- **Hệ lưới khoảng cách (`Spacing.kt`)**: Mọi `padding`, `Arrangement.spacedBy` và `Spacer` chỉ dùng bội số chuẩn từ đối tượng `Spacing`:
  - `Spacing.xxs` = `4.dp` (khoảng cách giữa icon nhỏ và nhãn trong badge).
  - `Spacing.xs` = `8.dp` (nhịp cách giữa các thẻ hoặc dòng thông tin liên quan).
  - `Spacing.sm` = `12.dp` (khoảng cách giữa các ô nhập liệu / nhóm chip).
  - `Spacing.md` = `16.dp` (lề ngang tiêu chuẩn của màn hình và nội dung thẻ).
  - `Spacing.lg` = `24.dp` (khoảng tách giữa các khu vực nội dung lớn).
  - `Spacing.xl` = `32.dp` (khoảng đệm cho trạng thái rỗng/lỗi).
- **Vùng chạm tối thiểu**: Mọi phần tử tương tác (nút, chip, dòng chọn, icon hành động) phải đạt tối thiểu `Spacing.minTouchTarget` (`48.dp × 48.dp`).
- **Khung điều hướng (`MainScaffold`)**: `NavigationBar` cố định dưới đáy gồm đúng **4 tab theo thứ tự bất biến**: `Trang chính` · `Bản đồ` · `Tuyến` · `Thêm`. Không đặt `TopAppBar` chung ở cấp `MainScaffold`; màn con đi sâu mới gắn `TopAppBar` có nút quay lại.
- **Quy tắc 1 Primary CTA**: Mỗi màn hình hoặc bottom sheet chỉ được có **tối đa 1 `Button` (filled)** đại diện cho hành động chính (ví dụ nút `Tìm` trên màn tìm đường). Mọi hành động phụ (`Đảo điểm`, `Mở cài đặt`, `Huỷ`, `Mở yêu thích`) phải dùng `FilledTonalButton`, `OutlinedButton`, `TextButton` hoặc `AssistChip`.

## Elevation & Depth

- Phân tầng chiều sâu bằng **màu bề mặt ngữ nghĩa (tonal surface containers)** và đường viền mảnh `1.dp` (`outlineVariant`), không dùng bóng đổ dày (`shadowElevation` mặc định `0.dp`–`1.dp` của Material 3).
- Tối đa **1 lớp phủ (`ModalBottomSheet` hoặc `AlertDialog`)** tại một thời điểm; không bao giờ mở bottom sheet chồng lên một bottom sheet khác.

## Shapes

Khoá trong `com.example.travelgo.ui.theme.Shapes` (`Shape.kt`):
- **Control & TextField (`Shapes.medium` = `12.dp`)**: Ô nhập liệu, khối thông báo nhỏ.
- **Card & Map Preview (`Shapes.large` = `16.dp`)**: Thẻ phương án, bản đồ thu nhỏ `200.dp` trên màn hình chính.
- **Bottom Sheet & Dialog (`Shapes.extraLarge` = `28.dp`)**: Cạnh trên của `ModalBottomSheet` và khung `AlertDialog`.
- **Chip & Navigation Indicator (`CircleShape` / full-round)**: `AssistChip`, `FilterChip`, chỉ báo tab.

## Components

### 1. Primitives bắt buộc (`androidx.compose.material3`)
Chỉ sử dụng các thành phần chuẩn của thư viện Material 3 và bộ icon `androidx.compose.material:material-icons-extended`:
- **Điều hướng & Khung**: `Scaffold`, `TopAppBar`, `NavigationBar`, `NavigationBarItem`, `TabRow`, `Tab`.
- **Hành động**: `Button` (duy nhất cho Primary CTA), `FilledTonalButton`, `OutlinedButton`, `TextButton`, `IconButton`, `FloatingActionButton` (chỉ dùng cho nút về vị trí hiện tại trên bản đồ toàn màn hình), `SegmentedButton` (`SingleChoiceSegmentedButtonRow`).
- **Nhập liệu & Lọc**: `OutlinedTextField`, `SearchBar`, `AssistChip`, `FilterChip`, `Switch`.
- **Hiển thị danh sách & Khối**: `LazyColumn`, `ListItem`, `Card`, `OutlinedCard`, `HorizontalDivider`.
- **Lớp phủ & Phản hồi**: `ModalBottomSheet`, `BottomSheetScaffold`, `AlertDialog`, `SnackbarHost`, `LinearProgressIndicator`, `CircularProgressIndicator`.

### 2. Quy tắc lắp ghép thành phần nghiệp vụ (`ui/components/`)
Các thành phần đặc thù của TravelGo (như `PlanCard`, `StopListItem`, `StatusBadge`, `TravelGoMap`) phải được **tổ hợp từ các M3 primitives ở trên**, không tự vẽ lại nền/viền/ripple bằng `Canvas` hay `Box + Modifier.clickable` thô:
- Mọi trạng thái cảnh báo hoặc phân loại (`fareConflict`, `Đoạn minh hoạ`, `* Bổ sung từ chiều ngược`, `Tuyến đặc biệt — không tham gia tìm đường`) phải hiển thị **nhãn chữ rõ ràng**, không bao giờ chỉ đổi màu.
- Mọi khung bản đồ OpenStreetMap (cả chế độ thu nhỏ `200.dp` và toàn màn hình) phải luôn hiển thị dòng ghi công `© OpenStreetMap contributors`.

### 3. Bốn trạng thái bắt buộc (4 Mandatory States)
Mọi màn hình hoặc bottom sheet có tải/truy vấn dữ liệu bắt buộc mô hình hoá trạng thái qua `sealed interface` trong `ViewModel` và hiển thị đủ **4 trạng thái**:
1. **`Loading`**: Hiển thị `LinearProgressIndicator` (cao `4.dp` ở đầu vùng nội dung/sheet) hoặc khung giữ chỗ nhẹ, kèm nút `Huỷ` nếu tác vụ gọi mạng; không treo `CircularProgressIndicator` đơn độc giữa màn hình trắng.
2. **`Empty`**: Câu thông báo tiếng Việt nêu rõ nguyên nhân nghiệp vụ (ví dụ danh sách yêu thích trống, không có trạm trong bán kính `500 m`, không tìm thấy kết quả khớp từ khoá, hoặc `Không tìm thấy lộ trình phù hợp trên mạng tuyến nền`) kèm gợi ý bước tiếp theo.
3. **`Error`**: Phân biệt rạch ròi từng loại lỗi (từ chối quyền vị trí, điểm đi/đến cách trạm > `800 m`, lỗi mạng/dịch vụ đi bộ, lỗi tìm địa chỉ) và luôn đi kèm nút hành động khôi phục (`Thử lại`, `Chọn lại`, `Mở cài đặt`).
4. **`Success`**: Hiển thị dữ liệu thật với bố cục không tràn chữ, không cắt mất mã số tuyến hay thời gian khi hệ thống đặt cỡ chữ lớn (`fontScale = 1.3f`).

## Do's and Don'ts

### Do's (Bắt buộc thực hiện)
- **Do** lấy toàn bộ màu từ `MaterialTheme.colorScheme.*`, toàn bộ kiểu chữ từ `MaterialTheme.typography.*`, và khoảng cách từ `Spacing.*`.
- **Do** hoàn tất và kiểm thử xong tầng `domain/`, `data/` và `UiState` / `ViewModel` trước khi lắp ghép giao diện Compose.
- **Do** dùng tên chiều tuyến dựng từ trạm đầu → trạm cuối thật (`Bến Thành → Suối Tiên`) theo đúng `GLOSSARY.md`.
- **Do** tách riêng 3 thông điệp không có kết quả trên màn tìm đường (`NoRoute`, `OriginTooFar` / `DestinationTooFar`, `WalkUnavailable`) và luôn kèm cụm `"trên mạng tuyến nền"` khi báo không có lộ trình.

### Don'ts (Anti-Slop Guardrails — Cấm tuyệt đối)
- **Don't** hardcode bất kỳ mã màu hex nào (`Color(0x...)`, `Color.parseColor(...)`, hay `<color>` tĩnh) trong tầng `ui/**` — được kiểm tra tự động bởi `:app:verifyUiAntiSlop`.
- **Don't** sử dụng dải màu chuyển sắc (`Brush.linearGradient`, `radialGradient`, `sweepGradient`), hiệu ứng kính mờ (glassmorphism / blur), bóng đổ dày hoặc animation trang trí thừa.
- **Don't** tự dựng lại button, text field, modal, bottom sheet hay dropdown từ `Box` + `clickable` khi `androidx.compose.material3` đã có sẵn.
- **Don't** đặt quá 1 nút `Button` (filled Primary CTA) trên cùng một màn hình, hoặc đặt kích thước `sp`/`dp` lẻ ngoài hệ token.
- **Don't** dùng từ `"nhanh nhất"`, không dùng nhãn `"Chiều đi"` / `"Chiều về"`, không gộp chung khoảng cách chim bay với khoảng cách đi bộ, và không để chữ tiếng Anh xuất hiện trên giao diện người dùng.
