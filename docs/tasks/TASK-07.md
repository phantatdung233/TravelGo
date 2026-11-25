# [TASK-07] Tìm kiếm hợp nhất một ô cho tuyến, trạm, địa điểm yêu thích

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-07`  
**GitHub Issue**: [#50](https://github.com/phantatdung233/TravelGo/issues/50)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/unified-search`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ & Yêu Thích (08/12 – 21/12)  
**Khung thời gian dự kiến**: `13/12/2026 – 14/12/2026`  
**Labels**: `search`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04), #48 (TASK-05), #49 (TASK-06)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Một ô tìm duy nhất trên màn hình chính tìm trong **Tuyến**, **Trạm** và **Địa điểm yêu thích** ngay khi gõ (từ 2 ký tự), kết quả nhóm theo loại, chạm một kết quả mở đúng màn.
- Hoàn toàn **trong bộ nhớ**, không gọi mạng. Mục "Tìm địa chỉ" là hành động riêng cuối danh sách; ở task này chỉ đăng ký hành động (chưa gọi), `TASK-11` nối thật.
- Hàm tìm kiếm đặt trong `domain/` (`SearchIndex`) để test độc lập và để `TASK-10` tái sử dụng khi chọn điểm đi/đến.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Interface `SearchSource`** (thuần Kotlin):
  ```
  search(normalizedQuery: String): List<SearchResult>
  // SearchResult = RouteResult(routeId) | StopResult(stationId) | FavoriteResult(placeId)
  ```
- **Chuẩn hoá một lần** ở đầu vào bằng hàm của `TASK-04`; mỗi nguồn nhận truy vấn đã chuẩn hoá (không tự chuẩn hoá lại).
- **Thứ tự nhóm khi hiển thị**: Tuyến → Trạm → Địa điểm yêu thích → mục "Tìm địa chỉ". Nhóm rỗng không hiện tiêu đề.
- **Hành động khi chạm**:
  - Tuyến → chi tiết tuyến (`TASK-04`).
  - Trạm → chi tiết trạm (`TASK-05`).
  - Địa điểm → bottom sheet "Dùng làm điểm đi / điểm đến" (dùng `PlacePicker` của `TASK-06`).
- **Debounce**: 150–250 ms để tránh tính lại mỗi phím; kết quả cuối cùng ghi đè kết quả cũ (bỏ qua kết quả đến trễ).
- **Trạng thái rỗng**: `"Không tìm thấy kết quả cho \"<từ khoá>\"."` + giữ mục "Tìm địa chỉ" bấm được.
- **Ô tìm ở màn chính**: `TextField` có nút xoá; khi đang gõ thì danh sách thẻ bên dưới được thay bằng kết quả nhóm; xoá hết chữ thì trở lại màn chính nguyên trạng.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Gõ `"ben thanh"` thấy trạm Bến Thành và các tuyến có tên/điểm đầu Bến Thành.
- [ ] Gõ `"60"` thấy nhóm **Tuyến** gồm `60` và các tuyến nhánh `60-*`.
- [ ] Gõ tên địa điểm yêu thích thấy nhóm **Địa điểm yêu thích**.
- [ ] Kết quả nhóm rõ ràng; chạm Tuyến / Trạm / Địa điểm mở đúng hành động ở bảng trên.
- [ ] Không có kết quả → thông báo rõ, mục "Tìm địa chỉ" vẫn bấm được.
- [ ] Không phát sinh yêu cầu mạng khi gõ (kiểm bằng network inspector / OkHttp log rỗng).
- [ ] Unit test `domain/SearchIndex`: chuẩn hoá không dấu, khớp tiền tố, gộp theo loại, thứ tự nhóm, bỏ qua truy vấn < 2 ký tự.

### Ca biên cần xử lý (Edge Cases):
- Gõ 1 ký tự: không gợi ý (tránh danh sách dài vô ích) nhưng không ẩn mục "Tìm địa chỉ".
- Gõ toàn khoảng trắng: coi như rỗng.
- Truy vấn khớp cả tuyến và trạm cùng tên (ví dụ "Bến Thành"): hiện cả hai nhóm, không lọc theo loại.
- Gõ dấu tiếng Việt sai kiểu Telex/VNI (`"ben1 thanh"`): không khớp — chấp nhận, ghi trong tài liệu là giới hạn.
- Kết quả đến trễ sau khi người dùng đã xoá ô: bỏ kết quả, không nhảy danh sách.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `domain/SearchIndex`): bảng ca truy vấn → kết quả mong đợi (dùng asset thật của `TASK-02`), kiểm cả thứ tự nhóm và việc không có nhóm rỗng.
- Trực quan: gõ lần lượt `"b"`, `"be"`, `"ben thanh"`, `"60"`, `"nha"` (địa điểm đã lưu) và kiểm nhóm + hành động; xác nhận network inspector không có request.

---

*Nguồn chuẩn: `docs/tasks/TASK-07.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #50.*
