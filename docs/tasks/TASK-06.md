# [TASK-06] Địa điểm yêu thích và lộ trình quen thuộc một chạm

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-06`  
**GitHub Issue**: [#49](https://github.com/phantatdung233/TravelGo/issues/49)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/favorites-home-work`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 12/12/2026`  
**Labels**: `enhancement`, `favorites`, `database`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #53 (TASK-03B)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Lưu Địa điểm yêu thích cục bộ bằng Room, hỗ trợ hai Nhãn dành riêng (`"Nhà"`, `"Nơi làm việc"`) cùng nhãn tuỳ chỉnh và hiển thị Lộ trình quen thuộc một chạm trên màn hình chính.
- Mỗi Nhãn dành riêng chỉ gắn cho một địa điểm tại một thời điểm: khi gán cho địa điểm khác, ứng dụng hỏi xác nhận rồi chuyển nhãn sang địa điểm mới, không nhân bản bản ghi.
- Nhãn tuỳ chỉnh được phép trùng nhau giữa nhiều địa điểm.
- Chỉ lưu cục bộ trên thiết bị, không đồng bộ qua mạng (PRD #15, FR-43, FR-51).
- Hai chip `"Nhà → Nơi làm việc"` và `"Nơi làm việc → Nhà"` chỉ hiện khi cả hai nhãn đã được gán; chạm vào chip sẽ mở thẳng luồng tìm đường với hai điểm đó.

## 2. Hướng dẫn triển khai
- Room entity `FavoritePlace`: `id`, `name`, `label` (nullable), `group` (nullable), `lat`, `lng`, `createdAt`.
  - `label` lưu dạng chuỗi tự do và đối chiếu với hai hằng `HOME_LABEL = "Nhà"`, `WORK_LABEL = "Nơi làm việc"` để vừa khoá nhãn dành riêng vừa cho phép người dùng đặt nhãn tuỳ chỉnh.
  - Thực hiện chuyển nhãn dành riêng bằng hàm `assignReservedLabel()` chạy trong một transaction Room.
- Seam `domain/FavoriteLabels` (thuần Kotlin):
  ```
  assignReservedLabel(places, placeId, label) -> List<FavoritePlace>
  // Nếu label thuộc {Nhà, Nơi làm việc} và đã có địa điểm khác mang label đó
  // -> gỡ label khỏi địa điểm cũ rồi gán cho placeId, không tạo bản ghi mới
  ```
- Luồng lưu: từ kết quả tìm kiếm, chi tiết trạm hoặc điểm chọn trên bản đồ → mở sheet `"Lưu địa điểm"` (điền sẵn tên trạm/địa chỉ, cho sửa lại) → chọn nhãn (không gắn / `Nhà` / `Nơi làm việc` / nhãn tuỳ chỉnh) → bấm `Lưu`.
- Màn danh sách yêu thích: gom nhóm theo thứ tự `Nhà`, `Nơi làm việc`, các nhãn tuỳ chỉnh theo bảng chữ cái, cuối cùng là `Khác`; hỗ trợ đổi tên, đổi nhãn, chuyển nhóm và xoá (có hộp thoại xác nhận).
- Xác nhận chuyển nhãn dành riêng: hiện hộp thoại `"Nhãn 'Nhà' đang gắn cho <tên cũ>. Chuyển sang <tên mới>?"`, chỉ đổi khi người dùng xác nhận.
- Hàng chip lộ trình quen thuộc trên `HomeScreen`:
  - Khi đủ cả hai nhãn: hiện 2 chip; chạm vào gọi `navController.navigate("routeSearch?from=<id>&to=<id>")`.
  - Khi thiếu một hoặc cả hai nhãn: hiện dòng `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."` kèm nút mở màn yêu thích.
  - Chạm chip không điền chữ vào ô tìm kiếm.
- Bộ chọn địa điểm (`PlacePicker`, dùng lại ở `TASK-10A`): trả `PlacePoint(name, lat, lng, source)` từ một trong các nguồn: trạm, địa điểm yêu thích, vị trí hiện tại, ghim bản đồ hoặc địa chỉ (`TASK-11`).

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Lưu được Địa điểm yêu thích từ kết quả tìm kiếm và từ thao tác chọn trên bản đồ.
- [ ] Dữ liệu đã lưu còn nguyên sau khi tắt hẳn và mở lại ứng dụng.
- [ ] Gán và gỡ được nhãn `Nhà`, `Nơi làm việc`; khi gán `Nhà` sang địa điểm thứ hai thì có hộp thoại xác nhận, địa điểm cũ mất nhãn và không sinh bản ghi mới.
- [ ] Tạo được nhãn tuỳ chỉnh và gắn cùng một nhãn tuỳ chỉnh cho nhiều địa điểm.
- [ ] Đổi tên, chuyển nhóm và xoá địa điểm hoạt động đúng.
- [ ] Hai chip `Nhà ↔ Nơi làm việc` chỉ hiện khi đủ cả hai nhãn; khi thiếu hiện câu hướng dẫn kèm nút mở màn yêu thích.
- [ ] Chạm chip mở thẳng luồng tìm đường với hai toạ độ tương ứng mà không điền vào ô tìm kiếm.
- [ ] Chọn được Địa điểm yêu thích làm điểm đi hoặc điểm đến qua `PlacePicker`.
- [ ] Có unit test cho `domain/FavoriteLabels`: chuyển nhãn `Nhà` sang địa điểm thứ hai, gán lại cùng nhãn cho chính nó (no-op), trùng nhãn tuỳ chỉnh và xoá địa điểm đang mang nhãn `Nhà`.

### Ca biên
- Người dùng xoá trắng ô tên khi lưu: tự lấy lại tên mặc định (tên trạm hoặc địa chỉ), không chặn thao tác lưu.
- Xoá địa điểm đang mang nhãn `"Nhà"`: hàng chip `Nhà ↔ Nơi làm việc` ẩn ngay trên `HomeScreen`.
- Hai địa điểm cùng tên và cùng nhãn tuỳ chỉnh: cho phép lưu và hiển thị thêm dòng địa chỉ/toạ độ bên dưới để phân biệt.
- Người dùng tự gõ nhãn `"nhà"` viết thường: chuẩn hoá về Nhãn dành riêng `"Nhà"` để tránh lách luật duy nhất.
- Toạ độ nằm ngoài khu vực TP.HCM: vẫn cho phép lưu; khi dùng để tìm đường ở `TASK-09` sẽ nhận thông báo cách quá xa trạm.

## 4. Kiểm thử
- Tự động (`domain/FavoriteLabels` & Room): bảng ca cho quy tắc Nhãn dành riêng; kiểm thử Room DAO bằng `Room.inMemoryDatabaseBuilder` cho các thao tác thêm, sửa, xoá và chuyển nhãn.
- Trực quan: lưu 2 địa điểm, gắn `Nhà` và `Nơi làm việc`, kiểm tra 2 chip trên `HomeScreen`; gắn `Nhà` cho địa điểm thứ ba để kiểm tra hộp thoại chuyển nhãn; đóng mở lại ứng dụng để kiểm tra dữ liệu còn giữ.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `FavoritesScreen`, sheet `"Lưu địa điểm"`, cụm chip Lộ trình quen thuộc trên `HomeScreen` (kèm mục `"Địa điểm yêu thích"` cố định trong `MoreScreen` và nút quản lý cạnh hàng chip để người dùng vẫn vào sửa/xoá được sau khi đã gán đủ hai nhãn).
- Dữ liệu hiển thị: tên địa điểm (`titleMedium`), nhãn (`Nhà`, `Nơi làm việc` hoặc nhãn tuỳ chỉnh), địa chỉ/toạ độ phụ (`bodyMedium`), 2 chip `Nhà → Nơi làm việc` và `Nơi làm việc → Nhà`.
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar`, `LazyColumn`, `ListItem`, `AssistChip`, `FilterChip`, `ModalBottomSheet`, `OutlinedTextField`, `AlertDialog` (xác nhận chuyển nhãn dành riêng và xác nhận xoá). Primary CTA: 1 nút `Button` `"Lưu"` trong sheet `"Lưu địa điểm"`; trên `FavoritesScreen` dùng nút trên `TopAppBar` hoặc `FilledTonalButton`.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` khi đang đọc danh sách từ Room.
  - `Empty`: `"Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại."` trên `FavoritesScreen`; trên `HomeScreen` khi thiếu nhãn dành riêng thì hiện `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."` kèm `TextButton` mở `FavoritesScreen`.
  - `Error`: khi gán Nhãn dành riêng đã tồn tại ở địa điểm khác, bật `AlertDialog` xác nhận chuyển nhãn; nút xác nhận xoá địa điểm dùng màu `error`.
  - `Success`: danh sách gom nhóm theo thứ tự `Nhà`, `Nơi làm việc`, nhãn tuỳ chỉnh A→Z, `Khác` và đồng bộ lên `HomeScreen` ngay khi thay đổi.

## 6. Ngoài phạm vi
- Không có đăng nhập và không đồng bộ địa điểm yêu thích giữa các thiết bị (`PRD #15`).
- Khi chạm chip `Nhà ↔ Nơi làm việc`, chỉ điều hướng kèm cặp tham số sang `routeSearch?from=&to=`; việc chạy thuật toán và hiển thị phương án thuộc `TASK-10A`.

---

*Nguồn chuẩn: `docs/tasks/TASK-06.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #49.*
