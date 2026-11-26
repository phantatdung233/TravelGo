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

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Thực hiện spike kỹ thuật chọn thư viện bản đồ OpenStreetMap trên Compose: thử **MapLibre GL** trước (≤ 1 ngày) → nếu không đạt ngưỡng hiệu năng thì chuyển sang **osmdroid** trong `AndroidView`.
- Ghi kết quả đo đạc và quyết định vào `docs/adr/0008-...`, đồng thời gỡ bỏ phụ thuộc của thư viện bị loại khỏi `gradle/libs.versions.toml` và `app/build.gradle.kts` (không để cả hai thư viện tồn tại song song sau khi chốt).
- Xây dựng component dùng chung `TravelGoMap(mode = Preview | Full)` kèm toán học tính khung nhìn camera (`CameraBounds`) thuần Kotlin trong `domain/`, xử lý 3 trạng thái quyền vị trí và đưa `MapScreen` (chế độ `Full`) vào tab `Bản đồ`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Spike bắt buộc (ghi số đo vào `ADR-0008`)**:
  1. Dựng bản đồ với nguồn tile `tile.openstreetmap.org` (kèm `User-Agent` định danh ứng dụng đúng chính sách OSM, không tải trước/cache vượt điều kiện cho phép), vẽ thử 1 polyline 100 điểm + 3 marker.
  2. Đo: thời gian tile đầu tiên hiển thị (ngưỡng `≤ 3 giây` trên 4G/Wi-Fi), độ mượt khi zoom liên tục 3 giây, thời gian vẽ polyline 100 điểm (`< 100 ms`).
- **Pha 1 — Logic & State**:
  - Hàm tính `computeCameraBounds(points: List<LatLng>)` và máy trạng thái quyền vị trí (`Granted`, `Denied`, `PermanentlyDenied`) thuần Kotlin trong `domain/`.
  - `MapViewModel` quản lý vị trí hiện tại và trạng thái quyền.
- **Pha 2 — `TravelGoMap` & `MapScreen`**:
  - Tham số `TravelGoMap`: `points`, `polylines` (vai trò màu + nét liền/nét đứt), `myLocation`, `mode = Preview | Full`, `onTap`.
  - `Preview`: khoá toàn bộ cử chỉ kéo/zoom trên bản đồ, dòng ghi công gọn ở góc dưới.
  - `Full` (trên `MapScreen`): đủ cử chỉ kéo/zoom, `FloatingActionButton` `"Về vị trí của tôi"`, camera mặc định trung tâm TP.HCM (`10.7769, 106.7009`, zoom `12`) khi chưa có vị trí.
  - Quyền vị trí: xin quyền lần đầu khi mở tab `Bản đồ`; nếu từ chối → hiện banner `"Chưa có quyền vị trí — chọn điểm bằng cách chạm bản đồ hoặc tìm theo tên"` kèm nút `"Mở cài đặt"`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `docs/adr/0008-...` ghi rõ thư viện được chọn, lý do, thư viện bị loại và bảng số đo thực tế; thư viện bị loại đã được xoá khỏi `app/build.gradle.kts`.
- [ ] Bản đồ OSM hiển thị kèm dòng ghi công `© OpenStreetMap contributors` ở cả hai chế độ `Preview` và `Full`.
- [ ] Khi đã cấp quyền: hiển thị chấm vị trí hiện tại và nút `"Về vị trí của tôi"` đưa camera về đúng toạ độ đó.
- [ ] Khi từ chối quyền: ứng dụng không chặn sử dụng, hiện banner hướng dẫn và nút `"Mở cài đặt"`.
- [ ] Unit test đầy đủ cho `computeCameraBounds` và chuyển trạng thái quyền vị trí (`:app:verifyDomainPurity` xanh).

### Ca biên cần xử lý (Edge Cases):
- Mất mạng không tải được tile: hiển thị nền `surfaceContainerHigh` + vẫn giữ dòng ghi công & chấm vị trí, không crash, không treo vòng xoay tải vô hạn.
- `points` rỗng: giữ nguyên camera mặc định/hiện tại, không nhảy về toạ độ `(0.0, 0.0)`.
- Danh sách điểm suy biến (1 điểm duy nhất hoặc nhiều điểm trùng toạ độ): đặt mức zoom cố định `16` thay vì chia cho `0` / zoom vô cực.
- Xoay màn hình ở tab `Bản đồ`: giữ nguyên vị trí tâm camera và mức zoom.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1): unit test thuần Kotlin cho `computeCameraBounds` (0 điểm, 1 điểm, nhiều điểm trùng toạ độ, tập điểm trải rộng) và `LocationPermissionState`.
- Tự động & Trực quan (Pha 2): Compose UI test cho banner từ chối quyền & trạng thái `MapScreen`; kiểm tra trực quan trên máy ảo/thiết bị thật ở chế độ sáng/tối và khi tắt mạng.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Component `TravelGoMap` và màn hình `MapScreen` (tab `Bản đồ`).
- **Dữ liệu hiển thị**: Lớp tile OSM, chấm vị trí hiện tại (`primary`), dòng ghi công `© OpenStreetMap contributors` (`labelSmall`), banner trạng thái quyền vị trí.
- **Material 3 Primitives & CTA**: `Scaffold` / `Box`, `FloatingActionButton` (`"Về vị trí của tôi"`), `Card` (`surfaceContainerLow` cho banner quyền), `FilledTonalButton` (`"Mở cài đặt"`), `AlertDialog`. **Primary CTA**: Không có `Button` filled.
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` `4.dp` khi đang lấy toạ độ GPS lần đầu.
  - `Empty`: Chưa có marker truyền vào → hiển thị bản đồ khu vực TP.HCM mặc định (`10.7769, 106.7009`, zoom `12`).
  - `Error`: Từ chối quyền vị trí (banner + `"Mở cài đặt"`) hoặc lỗi tải tile khi mất mạng (nền `surfaceContainerHigh`, không treo).
  - `Success`: Bản đồ toàn màn hình tương tác mượt, đạt kiểm tra ở cả `fontScale = 1.0f` và `1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa dựng bố cục màn hình chính `HomeScreen` (thuộc `TASK-03B`).
- Chưa hiển thị bottom sheet danh sách trạm gần 500 m trên `MapScreen` (thuộc `TASK-05`).
- Chưa vẽ lộ trình tìm đường đa chặng (thuộc `TASK-10B`).

---

*Nguồn chuẩn: `docs/tasks/TASK-03A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #41.*
