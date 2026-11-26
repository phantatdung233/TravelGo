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

## 1. Bối cảnh & mục tiêu kỹ thuật
- Thay `PlaceholderScreen` ở tab `Trang chính` bằng `HomeScreen` cuộn dọc (`LazyColumn`), nhúng `TravelGoMap(mode = Preview)` cao `200.dp` từ `TASK-03A`.
- Chừa sẵn các vùng giao diện (slots) cho ô tìm kiếm hợp nhất (`TASK-07`), hàng chip Lộ trình quen thuộc & Địa điểm yêu thích (`TASK-06`) và lối tắt sang trạm gần (`TASK-05`).

## 2. Hướng dẫn triển khai
- Pha 1 (Logic & state):
  - `HomeUiState` và `HomeViewModel` giữ toạ độ xem trước cho bản đồ thu nhỏ (vị trí hiện tại nếu đã có quyền, ngược lại lấy tâm TP.HCM mặc định) cùng các callback điều hướng (`onOpenMapTab`, `onOpenRouteSearch`, `onOpenFavorites`).
- Pha 2 (`HomeScreen`):
  - Dựng `LazyColumn` theo các giá trị `Spacing` trong `DESIGN.md`:
    1. Tiêu đề `TravelGo` (`headlineSmall`) và thanh tìm kiếm ở trạng thái chờ để `TASK-07` nối tìm kiếm tức thời.
    2. Khung `Card` (`Shapes.large` = `16.dp`, cao `200.dp`) bọc `TravelGoMap(mode = Preview)` đã khoá cử chỉ kéo/zoom nội bộ để không giữ sự kiện vuốt dọc của `LazyColumn`; chạm vào khung bản đồ sẽ chuyển sang tab `Bản đồ`.
    3. Khu vực lối tắt gồm lời nhắc thiết lập `Nhà` / `Nơi làm việc` (sẽ nối Room ở `TASK-06`) và chip `"Trạm gần tôi"` mở tab `Bản đồ`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Tab `Trang chính` hiển thị `HomeScreen` với bản đồ thu nhỏ cao `200.dp` (`Shapes.large`) và dòng ghi công `© OpenStreetMap contributors`.
- [ ] Thao tác vuốt dọc bắt đầu ngay trên khung bản đồ thu nhỏ vẫn cuộn được `LazyColumn` mà không bị bản đồ giữ sự kiện chạm.
- [ ] Chạm vào bản đồ thu nhỏ hoặc chip `"Trạm gần tôi"` chuyển sang tab `Bản đồ` và cập nhật trạng thái chọn trên `NavigationBar`.
- [ ] Vượt qua `:app:verifyUiAntiSlop` và không cắt chữ ở `fontScale = 1.3f`.

### Ca biên
- Chưa cấp quyền vị trí: `HomeScreen` hiển thị bản đồ thu nhỏ ở tâm TP.HCM mặc định và không tự bật hộp thoại xin quyền ngay lúc mở ứng dụng (chỉ xin quyền khi mở tab `Bản đồ` hoặc chọn `"Vị trí hiện tại"`).
- Màn hình nhỏ hoặc `fontScale = 1.3f`: mọi phần tử trong `LazyColumn` cuộn được tới cuối danh sách, không bị `NavigationBar` che.

## 4. Kiểm thử
- Tự động: unit test cho `HomeViewModel` (trạng thái có và chưa có vị trí); host Compose UI test kiểm tra bố cục `HomeScreen`, thao tác chạm mở tab `Bản đồ`, cuộn dọc và hiển thị ở `fontScale = 1.3f`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `HomeScreen` (tab `Trang chính`).
- Dữ liệu hiển thị: tiêu đề màn hình, ô tìm kiếm lối vào, khung bản đồ thu nhỏ `200.dp` kèm ghi công OSM, khu vực lối tắt lộ trình quen thuộc và trạm gần.
- Material 3 primitives & CTA: `LazyColumn`, `SearchBar` / `OutlinedTextField`, `Card` (`surfaceContainerLow`, `Shapes.large`), `AssistChip`, `TextButton`. Primary CTA: tối đa 1 `Button` filled `"Tìm đường"` mở luồng tìm đường (hoặc `0` nếu đi qua ô tìm kiếm).
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` khi đang khởi tạo trạng thái màn chính.
  - `Empty`: khi chưa có địa điểm yêu thích, hiển thị dòng `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."`.
  - `Error`: khi không tải được tile trên bản đồ thu nhỏ, khung `200.dp` hiển thị nền `surfaceContainerHigh` kèm thông báo ngắn, các khối còn lại trên `HomeScreen` vẫn hoạt động.
  - `Success`: hiển thị đầy đủ bản đồ thu nhỏ và các lối tắt, không xung đột cử chỉ cuộn.

## 6. Ngoài phạm vi
- Chưa nối bộ chỉ mục tìm kiếm hợp nhất khi gõ ký tự (`TASK-07`).
- Chưa nối cơ sở dữ liệu Room của Địa điểm yêu thích và hộp thoại chuyển nhãn dành riêng (`TASK-06`).

---

*Nguồn chuẩn: `docs/tasks/TASK-03B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #53.*
