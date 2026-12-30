# Android tối thiểu 8.0 (API 26) và bảng màu thương hiệu

Cập nhật ngày 29/12/2026 theo Spec #74 (Stitch Design Redesign) và Spec #75 (Package-by-Feature). TravelGo giữ `minSdk = 26` (`compileSdk` và `targetSdk` quản lý độc lập) và sử dụng bảng màu thương hiệu xanh lá–hổ phách thống nhất cho cả chế độ Sáng và Tối (`TravelGoLightColorScheme` / `TravelGoDarkColorScheme` khai báo tập trung tại `core/designsystem/theme/Color.kt`) kèm tuỳ chọn người dùng (`Theo hệ thống` / `Sáng` / `Tối`) lưu bằng DataStore Preferences.

Quyết định này thay thế quy ước dùng Material You Dynamic Color mặc định trên Android 12+ trước đây để đảm bảo nhận diện thương hiệu và độ tương phản đồng nhất ngoài trời trên mọi phiên bản Android 8.0+. Toàn bộ màn hình và thành phần UI ngoài `core/designsystem/theme/Color.kt` tiếp tục chỉ lấy màu qua `MaterialTheme.colorScheme` và được bảo vệ tự động bởi `:app:verifyUiAntiSlop`.
