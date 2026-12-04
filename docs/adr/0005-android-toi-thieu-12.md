# Android tối thiểu 8.0 (API 26)

Cập nhật ngày 03/12/2026 theo yêu cầu hỗ trợ Android 8.0. TravelGo đặt `minSdk = 26`. Android 12+ dùng màu động theo hình nền, Android 8–11 dùng `lightColorScheme()` và `darkColorScheme()` mặc định của Material 3. Các thành phần vẫn lấy màu qua `MaterialTheme.colorScheme`.

Quyết định này thay thế mức tối thiểu Android 12 trước đây. `compileSdk` và `targetSdk` được quản lý độc lập với `minSdk`. Tương thích dependency cần được xác minh bằng manifest merger, AAR metadata, lint và chạy thử trên thiết bị API 26.
