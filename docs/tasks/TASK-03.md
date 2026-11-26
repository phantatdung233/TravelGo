# [TASK-03] Màn hình chính + bản đồ OSM (spike MapLibre, fallback osmdroid)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-03`  
**GitHub Issue**: [#41](https://github.com/phantatdung233/TravelGo/issues/41)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/map-home-shell`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `01/12/2026 – 07/12/2026` (chốt ADR-0008 trước khi bắt đầu `TASK-04`)  
**Labels**: `map`, `ui`, `architecture`, `m1`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Dựng component bản đồ OpenStreetMap dùng được trên Compose và màn hình chính dạng danh sách có bản đồ thu nhỏ — đây là spike chọn thư viện bản đồ.
- Thứ tự thử: **MapLibre GL** trên Compose (≤ 1 ngày) → nếu không đạt, fallback **osmdroid** trong `AndroidView`.
- Kết quả spike ghi thành **ADR-0008** (thư viện chốt, lý do, thư viện bị loại, số đo). Không silent fallback.
- Nguồn tile: `tile.openstreetmap.org`; ghi công OpenStreetMap luôn hiển thị khi bản đồ hiển thị; không cache tile vượt điều kiện sử dụng.
- Component bản đồ có 2 chế độ: **thu nhỏ** (cao cố định ~200 dp, không kéo mở, không tương tác zoom trên màn chính) và **toàn màn hình** ở tab Bản đồ.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Spike (bắt buộc, ghi số đo)**:
  1. Dựng MapLibre GL với `Style` raster OSM, vẽ 1 polyline 100 điểm + 3 marker.
  2. Đo: thời gian tile đầu tiên hiện (từ mở màn đến tile sẵn sàng), số khung hình khi zoom liên tục 3 giây, có bị nháy/giật khi thêm polyline không.
  3. Ngưỡng chấp nhận: tile đầu ≤ 3 giây trên 4G, zoom mượt không giật thấy rõ, polyline 100 điểm vẽ < 100 ms. Không đạt → osmdroid.
- **`TravelGoMap` component** (dùng chung cho 2 chế độ):
  - Tham số: `points`, `polylines` (màu + kiểu nét), `myLocation`, `mode = Preview | Full`, `onTap`.
  - Preview: khoá gesture, `attribution` thu gọn thành dòng chữ nhỏ ở đáy.
  - Full: đủ gesture, nút FAB "về vị trí tôi", nút zoom.
- **Quyền vị trí**: xin quyền khi bản đồ toàn màn hình mở lần đầu; 3 trạng thái (đã cấp / từ chối / từ chối vĩnh viễn). Từ chối → banner "Chưa có quyền vị trí — chọn điểm bằng cách chạm bản đồ hoặc tìm theo tên" + nút mở cài đặt app.
- **Màn hình chính** (`HomeScreen`): `LazyColumn` với
  1. ô tìm kiếm (chỉ hiển thị, `TASK-07` nối logic),
  2. `TravelGoMap(mode = Preview)` cao 200 dp,
  3. vùng thẻ: placeholder chip "Nhà → Nơi làm việc", "Nơi làm việc → Nhà", "Gần tôi" (logic ở `TASK-06`/`TASK-05`).
- **Tab Bản đồ**: `TravelGoMap(mode = Full)` chiếm toàn màn, chừa chỗ cho danh sách trạm gần ở `TASK-05` (bottom sheet rỗng).
- **Target khu vực**: camera mặc định TP.HCM (10.7769, 106.7009) zoom 12 khi chưa có vị trí.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Bản đồ OSM tải và hiển thị trên thiết bị thật (không chỉ máy ảo).
- [ ] Dòng ghi công OpenStreetMap hiển thị ở cả 2 chế độ bản đồ.
- [ ] Đã cấp quyền: chấm vị trí đúng; nút "về vị trí tôi" đưa camera về chấm đó.
- [ ] Từ chối quyền: app vẫn dùng được, có banner hướng dẫn bật lại và nút mở cài đặt.
- [ ] Zoom/kéo mượt trên thiết bị thật; preview trên màn chính **không** nuốt thao tác scroll của `LazyColumn`.
- [ ] Màn hình chính dạng danh sách với bản đồ thu nhỏ đúng 200 dp; tab Bản đồ toàn màn.
- [ ] 4 tab điều hướng và giữ trạng thái khi đổi tab.
- [ ] **ADR-0008** đã ghi thư viện chốt, lý do, thư viện bị loại và các số đo ở trên.
- [ ] Unit test cho hàm tính camera bounds từ danh sách điểm (không phụ thuộc Android).

### Ca biên cần xử lý (Edge Cases):
- Mất mạng khi mở bản đồ: tile không tải được → hiển thị nền xám + ghi công + chấm vị trí vẫn hiện; không crash, không spinner vô hạn.
- `points` rỗng: camera giữ nguyên, không nhảy về 0,0.
- Danh sách điểm toàn một toạ độ (bounds suy biến): đặt zoom mặc định 16 thay vì zoom vô hạn.
- Xoay màn hình ở tab Bản đồ: camera và zoom giữ nguyên.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: unit test hàm bounds/camera và hàm chuyển trạng thái quyền vị trí (thuần Kotlin, không cần Android).
- Trực quan: chụp màn hình preview + full ở chế độ sáng/tối; bật/tắt GPS để thấy chấm xuất hiện/biến mất; tắt mạng để thử ca biên tile; quay video zoom liên tục 3 giây cho hồ sơ spike.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `HomeScreen` (tab `Trang chính`), `MapScreen` (tab `Bản đồ`) và thành phần dùng chung `TravelGoMap(mode = Preview | Full)`.
- **Dữ liệu hiển thị**: Ô tìm kiếm trên `HomeScreen`, khung bản đồ thu nhỏ `200.dp` (`Shapes.large`), hàng chip giữ chỗ (`Nhà → Nơi làm việc`, `Nơi làm việc → Nhà`, `Gần tôi`), chấm vị trí hiện tại, dòng ghi công `© OpenStreetMap contributors` bắt buộc ở cả 2 chế độ.
- **Material 3 Primitives & CTA**: `LazyColumn`, `SearchBar` / `OutlinedTextField`, `AssistChip`, `Card`, `FloatingActionButton` (nút về vị trí hiện tại ở `MapScreen`), `FilledTonalButton` (`Mở cài đặt` trên banner quyền vị trí), `AlertDialog`. **Primary CTA**: Không đặt `Button` filled cạnh tranh trên 2 màn này ở `TASK-03`.
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` `4.dp` khi đang xin vị trí lần đầu hoặc đang tải lớp bản đồ, không treo spinner vô hạn.
  - `Empty`: Khi `points` rỗng hoặc chưa có dữ liệu trạm gần ở sheet dưới `MapScreen`, giữ camera mặc định TP.HCM (`10.7769, 106.7009`, zoom `12`).
  - `Error`: (a) Từ chối quyền vị trí → banner tiếng Việt + nút `Mở cài đặt`, vẫn cho thao tác bản đồ; (b) Mất mạng không tải được tile → nền `surfaceContainerHigh` + vẫn hiện ghi công & chấm vị trí, không crash.
  - `Success`: Bản đồ hiển thị mượt, preview `200.dp` không nuốt thao tác cuộn dọc của `LazyColumn`, bố cục đạt ở cả `fontScale = 1.0f` và `1.3f`.

---

*Nguồn chuẩn: `docs/tasks/TASK-03.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #41.*
