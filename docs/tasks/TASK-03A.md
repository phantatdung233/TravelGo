# [TASK-03A] Spike thư viện bản đồ (ADR-0008), component TravelGoMap và tab Bản đồ

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-03A`  
**GitHub Issue**: [#41](https://github.com/phantatdung233/TravelGo/issues/41)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/map-component-spike`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `01/12/2026 – 05/12/2026` (chốt `ADR-0008` trước các task bản đồ Mốc 2)  
**Labels**: `enhancement`, `map`, `ui`, `architecture`, `m1`, `ready-for-agent`  
**Blocked by**: #52 (TASK-02B)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Chạy spike chọn thư viện bản đồ OpenStreetMap trên Compose: thử MapLibre GL trước (tối đa 1 ngày), nếu không đạt ngưỡng hiệu năng thì chuyển sang osmdroid bọc trong `AndroidView`.
- Ghi số đo và quyết định vào `docs/adr/0008-...`, sau đó xoá phụ thuộc của thư viện bị loại khỏi `gradle/libs.versions.toml` và `app/build.gradle.kts`.
- Xây dựng component dùng chung `TravelGoMap(mode = Preview | Full)` kèm hàm tính khung nhìn camera (`CameraBounds`) thuần Kotlin trong `domain/`, xử lý 3 trạng thái quyền vị trí và đưa `MapScreen` (`Full`) vào tab `Bản đồ`.

## 2. Hướng dẫn triển khai
- Đo spike (ghi kết quả vào `ADR-0008`):
  1. Dựng bản đồ với nguồn tile `tile.openstreetmap.org` (gửi `User-Agent` định danh ứng dụng theo chính sách OSM, không tải trước hay lưu đệm vượt mức cho phép), vẽ thử 1 polyline 100 điểm và 3 marker.
  2. Đo thời gian hiển thị tile đầu tiên (ngưỡng `≤ 3 giây` trên 4G/Wi-Fi), độ ổn định khung hình khi zoom liên tục 3 giây và thời gian vẽ polyline 100 điểm (`< 100 ms`).
- Pha 1 (Logic & state):
  - Hàm `computeCameraBounds(points: List<LatLng>)` và trạng thái quyền vị trí (`Granted`, `Denied`, `PermanentlyDenied`) đặt trong `domain/`.
  - `MapViewModel` quản lý toạ độ hiện tại và trạng thái quyền.
- Pha 2 (`TravelGoMap` & `MapScreen`):
  - Tham số của `TravelGoMap`: `points`, `polylines` (vai trò màu + nét liền/nét đứt), `myLocation`, `mode = Preview | Full`, `onTap`.
  - Chế độ `Preview`: khoá cử chỉ kéo/zoom trên bản đồ, đặt dòng ghi công gọn ở góc dưới.
  - Chế độ `Full` (trên `MapScreen`): bật cử chỉ kéo/zoom, nút `FloatingActionButton` `"Về vị trí của tôi"`, đặt tâm camera mặc định ở trung tâm TP.HCM (`10.7769, 106.7009`, zoom `12`) khi chưa có vị trí.
  - Quyền vị trí: hỏi quyền lần đầu khi người dùng mở tab `Bản đồ`; nếu bị từ chối thì hiện banner `"Chưa có quyền vị trí — chọn điểm bằng cách chạm bản đồ hoặc tìm theo tên"` kèm nút `"Mở cài đặt"`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `docs/adr/0008-...` nêu rõ thư viện được chọn, lý do, thư viện bị loại và bảng số đo thực tế; thư viện bị loại đã được gỡ khỏi `app/build.gradle.kts`.
- [ ] Bản đồ OSM hiển thị kèm dòng ghi công `© OpenStreetMap contributors` ở cả hai chế độ `Preview` và `Full`.
- [ ] Khi có quyền vị trí: hiển thị chấm vị trí hiện tại và nút `"Về vị trí của tôi"` đưa camera về toạ độ đó.
- [ ] Khi từ chối quyền: ứng dụng vẫn dùng tiếp được, hiện banner hướng dẫn kèm nút `"Mở cài đặt"`.
- [ ] Có unit test cho `computeCameraBounds` và chuyển đổi trạng thái quyền vị trí (`:app:verifyDomainPurity` chạy pass).

### Ca biên
- Mất mạng không tải được tile: hiển thị nền `surfaceContainerHigh`, giữ dòng ghi công và chấm vị trí, không sập ứng dụng hay treo vòng xoay tải.
- Danh sách `points` rỗng: giữ nguyên camera mặc định hoặc hiện tại, không nhảy về `(0.0, 0.0)`.
- Tập điểm suy biến (chỉ 1 điểm hoặc nhiều điểm trùng toạ độ): đặt mức zoom cố định `16` thay vì chia cho `0`.
- Xoay màn hình ở tab `Bản đồ`: giữ tâm camera và mức zoom đang xem.

## 4. Kiểm thử
- Tự động (Pha 1): unit test thuần Kotlin cho `computeCameraBounds` (0 điểm, 1 điểm, nhiều điểm trùng toạ độ, tập điểm trải rộng) và `LocationPermissionState`.
- Tự động & trực quan (Pha 2): Compose UI test cho banner từ chối quyền và các trạng thái `MapScreen`; kiểm tra trực tiếp trên máy ảo/thiết bị thật ở chế độ sáng, tối và khi tắt mạng.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: component `TravelGoMap` và màn hình `MapScreen` (tab `Bản đồ`).
- Dữ liệu hiển thị: lớp tile OSM, chấm vị trí hiện tại (`primary`), dòng ghi công `© OpenStreetMap contributors` (`labelSmall`) và banner quyền vị trí.
- Material 3 primitives & CTA: `Scaffold` / `Box`, `FloatingActionButton` (`"Về vị trí của tôi"`), `Card` (`surfaceContainerLow` cho banner quyền), `FilledTonalButton` (`"Mở cài đặt"`), `AlertDialog`. Primary CTA: `0` nút `Button` filled.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` `4.dp` khi đang lấy toạ độ GPS lần đầu.
  - `Empty`: khi chưa có marker truyền vào, hiển thị bản đồ khu vực TP.HCM mặc định (`10.7769, 106.7009`, zoom `12`).
  - `Error`: từ chối quyền vị trí (banner + `"Mở cài đặt"`) hoặc lỗi tải tile khi mất mạng (nền `surfaceContainerHigh`, không treo).
  - `Success`: bản đồ toàn màn hình phản hồi cử chỉ kéo/zoom và hiển thị đúng ở `fontScale = 1.0f` lẫn `1.3f`.

## 6. Ngoài phạm vi
- Chưa dựng bố cục `HomeScreen` (`TASK-03B`).
- Chưa thêm bottom sheet danh sách trạm gần 500 m trên `MapScreen` (`TASK-05`).
- Chưa vẽ phương án tìm đường đa chặng (`TASK-10B`).

---

*Nguồn chuẩn: `docs/tasks/TASK-03A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #41.*
