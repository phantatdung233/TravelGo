# [TASK-01] Khung dự án: thư viện, package, theme Material 3 động

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-01`  
**GitHub Issue**: [#39](https://github.com/phantatdung233/TravelGo/issues/39)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/core-project-setup`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `24/11/2026 – 26/11/2026` (Sprint 0 — mở khoá toàn nhóm)  
**Labels**: `enhancement`, `core`, `architecture`, `theme`, `m1`, `ready-for-agent`  
**Blocked by**: None (Bắt đầu ngay)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Dựng khung cho toàn bộ 12 task sau trên repo TravelGo hiện chỉ có Compose scaffold `MainActivity.kt` ("Hello Android"): version catalog đủ thư viện, cấu trúc package, single Activity + Navigation, theme Material 3 **bắt buộc màu động**.
- Bổ sung vào `gradle/libs.versions.toml` (hiện chỉ có composeBom `2026.02.01`, kotlin `2.2.10`, agp `9.4.1`):
  - Room: `androidx.room:room-runtime`, `room-ktx`, `room-compiler` (KSP) — dùng cho **Cache đường đi bộ** (`TASK-08`) và **Địa điểm yêu thích** (`TASK-06`).
  - DataStore Preferences — lưu bán kính trạm gần (`TASK-05`) và chế độ xếp hạng (`TASK-09`).
  - Navigation-Compose — 4 đích Trang chính / Bản đồ / Tuyến / Thêm.
  - HTTP client + JSON (chọn một: Ktor client hoặc Retrofit + Moshi/kotlinx.serialization) — dùng cho `WalkRouteProvider` (`TASK-08`), Nominatim (`TASK-11`), Firebase download (`TASK-12`).
  - Firebase BoM + `firebase-storage` + `firebase-firestore` (chưa bật Auth, chưa dùng thật đến `TASK-12`).
  - Thư viện bản đồ: khai báo cả MapLibre GL và osmdroid ở dạng `debugImplementation`/`implementation` tuỳ chọn — `TASK-03A` chốt cái nào sau spike và ghi **ADR-0008**.
- Tổ chức package dưới `com.example.travelgo`:
  - `domain/`: model và thuật toán **thuần Kotlin**, không import `android.*` (Dijkstra ở `TASK-09`, công thức **Thời gian ước tính**, chuẩn hoá tìm kiếm).
  - `data/`: nguồn dữ liệu (asset, Room, network), model DTO.
  - `ui/`: theme, navigation, feature (mỗi tab một package).
- `minSdk = 31` đã đặt trong `app/build.gradle.kts`; giữ nguyên.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Version catalog**: khai báo mọi phiên bản bằng `[versions]` ref, không hardcode trong `app/build.gradle.kts`. Thêm plugin KSP cho Room.
- **Rule `domain/` thuần Kotlin**: task Gradle `verifyDomainPurity` quét `app/src/main/java/com/example/travelgo/domain/**` và fail nếu có `import android.` — chạy trong `check`.
- **Theme**:
  - `TravelGoTheme` dùng `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)`, **không** viết nhánh fallback bảng màu tĩnh (ADR-0005 + PRD #18/FR-72).
  - `isSystemInDarkTheme()` để theo hệ thống; cấu hình `configChanges` không cần vì Compose tự recompose.
- **Navigation**: `NavHost` với route `home`, `map`, `routes`, `more`; mỗi đích có `PlaceholderScreen(title)` để các task sau thay dần bằng màn thật. Bottom bar bám `NavigationBar` Material 3.
- **Single Activity**: `MainActivity` gọi `enableEdgeToEdge()` và `setContent { TravelGoTheme { TravelGoNavHost() } }`.
- **Firebase**: thêm file `google-services.json` rỗng/placeholder và ghi chú trong `docs/` chỗ đặt file thật; không bật plugin `google-services` nếu chưa có file (tránh build fail).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `./gradlew :app:assembleDebug` xanh trên Android 12+ (máy ảo hoặc thiết bị thật).
- [ ] Màu giao diện lấy từ hình nền (Dynamic Color); đổi hình nền → màu app đổi theo.
- [ ] Chuyển sáng/tối của hệ thống → app đổi theo, không cần khởi động lại.
- [ ] Có đủ package `domain/`, `data/`, `ui/`; task `verifyDomainPurity` fail khi thêm `import android.*` vào `domain/` (đã thử cố ý gây fail).
- [ ] Version catalog chứa Room, DataStore, Navigation-Compose, HTTP client, Firebase, thư viện bản đồ; build không lỗi phụ thuộc.
- [ ] `NavHost` có 4 đích `home`/`map`/`routes`/`more`; chuyển tab giữ trạng thái scroll/back stack.
- [ ] `./gradlew :app:testDebugUnitTest` xanh (có thể chỉ là test khung).
- [ ] `AGENTS.md` có mục "Task implementation guides" trỏ tới `docs/tasks/TASK-*.md`.

### Ca biên cần xử lý (Edge Cases):
- Máy Android 12 chưa hỗ trợ dynamic color theo dự kiến: thử trên 2 thiết bị khác nhau trước khi kết luận; không thêm bảng màu tĩnh làm fallback ngầm.
- Chưa có `google-services.json`: build vẫn phải xanh (Firebase chỉ được khởi tạo ở `TASK-12`).

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: `./gradlew :app:testDebugUnitTest :app:assembleDebug` và `./gradlew check` (bao gồm `verifyDomainPurity`).
- Trực quan: mở app, chụp màn hình sáng + tối; đổi hình nền trên thiết bị và xác nhận accent color đổi; bấm đủ 4 tab và xoay màn hình không mất trạng thái tab.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Khung điều hướng gốc `MainScaffold` (4 tab cố định `Trang chính · Bản đồ · Tuyến · Thêm`) và `PlaceholderScreen` cho từng tab.
- **Material 3 Primitives & CTA**: `Scaffold`, `NavigationBar`, `NavigationBarItem`, `LazyColumn`, `Text` (dùng đúng `TravelGoTheme` Dynamic Color, `Typography`, `Shapes`, `Spacing`). **Primary CTA**: Không có (`0` `Button` filled ở cấp khung).
- **Trạng thái bắt buộc**: Là khung điều hướng không tải dữ liệu từ ngoài (stateless shell), đảm bảo khởi tạo mặc định ở `Trang chính`, giữ nguyên trạng thái cuộn/back stack khi chuyển qua lại hoặc xoay màn hình, và đạt kiểm tra `:app:verifyUiAntiSlop`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa chuẩn hoá hay nạp dữ liệu tuyến/trạm (`TASK-02A`, `TASK-02B`).
- Chưa khởi tạo bản đồ OSM thật (`TASK-03A`) hay bật plugin `google-services` (`TASK-12`).

---

*Nguồn chuẩn: `docs/tasks/TASK-01.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #39.*
