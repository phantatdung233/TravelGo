# [TASK-01] Khung dự án: thư viện, package, theme Material 3 động

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-01`  
**GitHub Issue**: [#39](https://github.com/phantatdung233/TravelGo/issues/39)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/core-project-setup`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `24/11/2026 – 26/11/2026` (Sprint 0, mở khoá cho cả nhóm)  
**Labels**: `enhancement`, `core`, `architecture`, `theme`, `m1`, `ready-for-agent`  
**Blocked by**: None (Bắt đầu ngay)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Dựng khung cho các task tiếp theo từ Compose scaffold ban đầu (`MainActivity.kt` "Hello Android"): khai báo version catalog, chia cấu trúc package, dựng single Activity kèm Navigation và bật theme Material 3 màu động.
- Bổ sung vào `gradle/libs.versions.toml` (ban đầu chỉ có composeBom `2026.02.01`, kotlin `2.2.10`, agp `9.4.1`):
  - Room: `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP) cho Cache đường đi bộ (`TASK-08`) và Địa điểm yêu thích (`TASK-06`).
  - DataStore Preferences để lưu bán kính trạm gần (`TASK-05`) và chế độ xếp hạng (`TASK-09`).
  - Navigation-Compose cho 4 đích Trang chính / Bản đồ / Tuyến / Thêm.
  - HTTP client + JSON (chọn Ktor client hoặc Retrofit + Moshi/kotlinx.serialization) cho `WalkRouteProvider` (`TASK-08`), Nominatim (`TASK-11`) và tải gói Firebase (`TASK-12`).
  - Firebase BoM + `firebase-storage` + `firebase-firestore` (chưa bật Auth, chưa dùng thật đến `TASK-12`).
  - Thư viện bản đồ: khai báo cả MapLibre GL và osmdroid để `TASK-03A` đo spike, chốt một thư viện và ghi `ADR-0008`.
- Tổ chức package dưới `com.example.travelgo`:
  - `domain/`: model và thuật toán thuần Kotlin, không import `android.*` (Dijkstra ở `TASK-09`, công thức Thời gian ước tính, chuẩn hoá tìm kiếm).
  - `data/`: nguồn dữ liệu (asset, Room, network) và model DTO.
  - `ui/`: theme, navigation và từng cụm màn hình theo tab.
- Giữ nguyên `minSdk = 31` trong `app/build.gradle.kts`.

## 2. Hướng dẫn triển khai
- Version catalog: khai báo mọi phiên bản qua `[versions]` ref, không ghi số phiên bản trực tiếp trong `app/build.gradle.kts`. Thêm plugin KSP cho Room.
- Kiểm tra `domain/` thuần Kotlin: task Gradle `verifyDomainPurity` quét `app/src/main/java/com/example/travelgo/domain/**`, báo lỗi nếu gặp `import android.` và được nối vào `check`.
- Theme:
  - `TravelGoTheme` gọi `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)`, không viết bảng màu tĩnh dự phòng (`ADR-0005`, PRD #18/FR-72).
  - Dùng `isSystemInDarkTheme()` để đi theo chế độ sáng/tối của hệ thống.
- Navigation: `NavHost` với 4 route `home`, `map`, `routes`, `more`; mỗi đích tạm hiển thị `PlaceholderScreen(title)` để các task sau thay bằng màn thật. Thanh đáy dùng `NavigationBar` của Material 3.
- Single Activity: `MainActivity` bật `enableEdgeToEdge()` và đặt `TravelGoTheme` bọc khung điều hướng.
- Firebase: đặt tệp giữ chỗ `app/google-services.json` và ghi hướng dẫn thay tệp thật trong `docs/firebase-setup.md`; chưa bật plugin `google-services` để không làm gãy build cục bộ.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `./gradlew :app:assembleDebug` chạy pass trên Android 12+ (máy ảo hoặc thiết bị thật).
- [ ] Màu giao diện lấy từ hình nền (Dynamic Color); đổi hình nền thì màu ứng dụng đổi theo.
- [ ] Đổi chế độ sáng/tối của hệ thống thì ứng dụng cập nhật theo mà không cần khởi động lại.
- [ ] Có đủ package `domain/`, `data/`, `ui/`; task `verifyDomainPurity` báo lỗi khi thử thêm `import android.*` vào `domain/`.
- [ ] Version catalog có đủ Room, DataStore, Navigation-Compose, HTTP client, Firebase và thư viện bản đồ; biên dịch không xung đột phụ thuộc.
- [ ] `NavHost` có đủ 4 đích `home`/`map`/`routes`/`more`; chuyển tab giữ trạng thái cuộn và back stack.
- [ ] `./gradlew :app:testDebugUnitTest` chạy pass.
- [ ] `AGENTS.md` trỏ rõ tới `docs/tasks/TASK-*.md`.

### Ca biên
- Máy ảo Android 12 chưa phản ánh rõ màu động: kiểm tra trên 2 cấu hình thiết bị/hình nền khác nhau trước khi kết luận; không thêm bảng màu tĩnh dự phòng.
- Chưa có `google-services.json` thật: bản build debug vẫn phải biên dịch thành công (Firebase chỉ khởi tạo ở `TASK-12`).

## 4. Kiểm thử
- Tự động: `./gradlew :app:testDebugUnitTest :app:assembleDebug` và `./gradlew check` (gồm cả `verifyDomainPurity` và `verifyUiAntiSlop`).
- Trực quan: mở ứng dụng ở chế độ sáng và tối; đổi hình nền trên thiết bị để kiểm tra màu nhấn; chuyển qua cả 4 tab và xoay màn hình để kiểm tra giữ trạng thái tab.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: khung điều hướng gốc `MainScaffold` (4 tab cố định `Trang chính · Bản đồ · Tuyến · Thêm`) và `PlaceholderScreen` cho từng tab.
- Material 3 primitives & CTA: `Scaffold`, `NavigationBar`, `NavigationBarItem`, `LazyColumn`, `Text` (dùng `TravelGoTheme` Dynamic Color, `Typography`, `Shapes`, `Spacing`). Primary CTA: `0` nút `Button` filled ở cấp khung.
- Trạng thái bắt buộc: khung điều hướng không tải dữ liệu ngoài, mở mặc định ở `Trang chính`, giữ trạng thái cuộn/back stack khi đổi tab hoặc xoay màn hình, và vượt qua `:app:verifyUiAntiSlop`.

## 6. Ngoài phạm vi
- Chưa chuẩn hoá hay nạp dữ liệu tuyến/trạm (`TASK-02A`, `TASK-02B`).
- Chưa khởi tạo bản đồ OSM thật (`TASK-03A`) và chưa bật plugin `google-services` (`TASK-12`).

---

*Nguồn chuẩn: `docs/tasks/TASK-01.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #39.*
