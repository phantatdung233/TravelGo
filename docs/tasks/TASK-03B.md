# [TASK-03B] Khung màn hình chính (HomeScreen): bản đồ thu nhỏ 200 dp và lối tắt

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-03B`  
**GitHub Issue**: [#53](https://github.com/phantatdung233/TravelGo/issues/53)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/home-screen-shell`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `05/12/2026 – 07/12/2026`  
**Labels**: `enhancement`, `ui`, `map`, `m1`, `ready-for-agent`  
**Blocked by**: #41 (TASK-03A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Thay thế `PlaceholderScreen` ở tab `Trang chính` bằng màn hình `HomeScreen` dạng danh sách cuộn dọc (`LazyColumn`), tích hợp `TravelGoMap(mode = Preview)` cao cố định `200.dp` đã xây dựng ở `TASK-03A`.
- Chuẩn bị các khe giao diện (slots) sạch sẽ cho ô tìm kiếm hợp nhất (`TASK-07`), cụm chip **Lộ trình quen thuộc** & **Địa điểm yêu thích** (`TASK-06`) và lối tắt sang trạm gần (`TASK-05`).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — Logic & State**:
  - `HomeUiState` + `HomeViewModel` quản lý toạ độ xem trước trên bản đồ thu nhỏ (vị trí hiện tại nếu đã cấp quyền, hoặc trung tâm TP.HCM mặc định) và các callback điều hướng (`onOpenMapTab`, `onOpenRouteSearch`, `onOpenFavorites`).
- **Pha 2 — `HomeScreen`**:
  - Bố cục `LazyColumn` sử dụng `Spacing` tokens của `DESIGN.md`:
    1. Tiêu đề `TravelGo` (`headlineSmall`) và thanh tìm kiếm ở trạng thái chờ (sẵn sàng để `TASK-07` nối tìm kiếm tức thời).
    2. Khung `Card` (`Shapes.large` = `16.dp`, cao `200.dp`) chứa `TravelGoMap(mode = Preview)` khoá cử chỉ kéo/zoom nội bộ để không chặn thao tác cuộn dọc của `LazyColumn`; chạm vào khung bản đồ thu nhỏ chuyển sang tab `Bản đồ`.
    3. Cụm lối tắt: dòng gợi ý thiết lập `Nhà` / `Nơi làm việc` (sẽ được `TASK-06` nạp dữ liệu thật từ Room) và chip `"Trạm gần tôi"` chuyển sang tab `Bản đồ`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Tab `Trang chính` hiển thị `HomeScreen` với bản đồ thu nhỏ đúng `200.dp` (`Shapes.large`) và dòng ghi công `© OpenStreetMap contributors`.
- [ ] Thao tác vuốt dọc bắt đầu ngay bên trên vùng bản đồ thu nhỏ vẫn cuộn mượt `LazyColumn` (bản đồ preview không nuốt sự kiện touch).
- [ ] Chạm vào bản đồ thu nhỏ hoặc chip `"Trạm gần tôi"` chuyển sang tab `Bản đồ` và đồng bộ trạng thái chọn trên `NavigationBar`.
- [ ] Đạt kiểm tra `:app:verifyUiAntiSlop` và không cắt chữ ở `fontScale = 1.3f`.

### Ca biên cần xử lý (Edge Cases):
- Chưa cấp quyền vị trí: `HomeScreen` vẫn hiển thị bình thường với bản đồ thu nhỏ ở tâm TP.HCM mặc định (không tự bật hộp thoại xin quyền ngay lúc vừa mở app — việc xin quyền thuộc lần mở tab `Bản đồ` hoặc khi chọn `"Vị trí hiện tại"`).
- Màn hình nhỏ hoặc `fontScale = 1.3f`: toàn bộ các khối trong `LazyColumn` cuộn được hết tới đáy, không bị che khuất bởi `NavigationBar`.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: unit test cho `HomeViewModel` (trạng thái có/không có vị trí) và host Compose UI test kiểm tra hiển thị các thành phần trên `HomeScreen`, thao tác chạm mở tab `Bản đồ`, cuộn dọc và `fontScale = 1.3f`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `HomeScreen` (tab `Trang chính`).
- **Dữ liệu hiển thị**: Tiêu đề màn, ô tìm kiếm lối vào, khung bản đồ thu nhỏ `200.dp` kèm ghi công OSM, khu vực lối tắt lộ trình quen thuộc & trạm gần.
- **Material 3 Primitives & CTA**: `LazyColumn`, `SearchBar` / `OutlinedTextField`, `Card` (`surfaceContainerLow`, `Shapes.large`), `AssistChip`, `TextButton`. **Primary CTA**: Tối đa 1 `Button` filled `"Tìm đường"` mở luồng tìm đường (hoặc `0` nếu đi qua ô tìm kiếm).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` mỏng khi đang khởi tạo trạng thái màn chính.
  - `Empty`: Chưa có địa điểm yêu thích → hiển thị lời mời `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."`.
  - `Error`: Không tải được tile trên bản đồ thu nhỏ → khối `200.dp` hiển thị nền `surfaceContainerHigh` + thông báo nhẹ, các phần khác trên `HomeScreen` vẫn hoạt động bình thường.
  - `Success`: Hiển thị đầy đủ bản đồ thu nhỏ + các lối tắt, cuộn mượt không xung đột cử chỉ.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa nối bộ chỉ mục tìm kiếm hợp nhất khi gõ ký tự (thuộc `TASK-07`).
- Chưa nối cơ sở dữ liệu Room của **Địa điểm yêu thích** và hộp thoại chuyển nhãn dành riêng (thuộc `TASK-06`).

---

*Nguồn chuẩn: `docs/tasks/TASK-03B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #53.*
