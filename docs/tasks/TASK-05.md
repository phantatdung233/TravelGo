# [TASK-05] Tra cứu trạm và trạm gần vị trí (500 m chim bay)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-05`  
**GitHub Issue**: [#48](https://github.com/phantatdung233/TravelGo/issues/48)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/station-lookup-nearby`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `10/12/2026 – 13/12/2026`  
**Labels**: `enhancement`, `station`, `search`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04A), #41 (TASK-03A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Hiển thị trên tab `Bản đồ` danh sách các Trạm nằm trong bán kính Khoảng cách chim bay (mặc định 500 m) quanh vị trí hiện tại, sắp xếp tăng dần theo khoảng cách và đồng bộ với marker trên bản đồ.
- Màn chi tiết trạm hiển thị tên, địa chỉ (ẩn hẳn dòng nếu rỗng) và các Tuyến cùng Chiều tuyến đi qua.
- Ô tìm trạm đối chiếu cả `StationName` và `Address` không dấu, gộp theo `StationId`, kích hoạt từ 2 ký tự trở lên.
- Cho phép đổi bán kính và lưu lại bằng DataStore qua các lần đóng mở ứng dụng.
- Danh sách trạm gần ghi rõ khoảng cách là chim bay và nhắc rằng khi đưa trạm vào hành trình, ứng dụng sẽ tính lại bằng Đường đi bộ thực tế (`TASK-09`, `TASK-10A`).
- Đặt hàm tính khoảng cách và lọc bán kính trong `domain/` để `TASK-09` dùng lại.

## 2. Hướng dẫn triển khai
- Hàm `haversineMeters(a, b)` thuần Kotlin, sai số dưới 1 m trong phạm vi 500 m; lọc các trạm có khoảng cách `<= radius` (điểm nằm đúng trên biên vẫn tính), sắp tăng dần và lấy `StationId` làm khoá phụ khi bằng khoảng cách.
- Danh sách trạm gần (bottom sheet ở tab `Bản đồ`):
  - Mỗi dòng gồm tên trạm, số tuyến đi qua và `"Cách {m} m (chim bay)"`.
  - Đầu sheet hiển thị bán kính đang chọn kèm bộ đổi bán kính (`100 / 300 / 500 / 1000 m`).
  - Cuối sheet có dòng ghi chú: `"Khoảng cách là chim bay; khi đưa vào hành trình, app sẽ kiểm tra lại bằng đường đi bộ thực tế."`
- Marker trên bản đồ: dùng chung tập trạm và thứ tự với danh sách; chạm marker thì cuộn danh sách tới dòng tương ứng và ngược lại.
- Chi tiết trạm: tên, địa chỉ (bỏ hẳn dòng nếu chuỗi rỗng), danh sách tuyến đi qua gom theo Tuyến, mỗi tuyến liệt kê các Chiều tuyến có trạm này kèm thứ tự lượt trạm trên tổng số trạm của chiều. Chạm vào tuyến sẽ mở màn chi tiết tuyến (`TASK-04B`).
- Tìm trạm: dùng lại bộ chuẩn hoá chuỗi của `TASK-04A`, khớp tiền tố trên tên hoặc địa chỉ và gộp theo `StationId` để mỗi Trạm chỉ xuất hiện một lần.
- DataStore: lưu khoá `searchRadiusMeters` (mặc định `500`), đọc xong trước khi dựng danh sách lần đầu để không bị nháy số liệu.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Danh sách trạm trong phạm vi ≤ 500 m sắp tăng dần; mỗi dòng ghi `"Cách {m} m (chim bay)"`.
- [ ] Marker trên bản đồ khớp tập trạm và thứ tự của danh sách.
- [ ] Trạm `35` ("Bến xe buýt Sài Gòn") chỉ hiện 1 dòng dù xuất hiện trong 46 Lượt trạm.
- [ ] Chi tiết trạm hiển thị tên, địa chỉ, các tuyến/chiều đi qua và vị trí lượt trạm khớp `docs/data-report.md`.
- [ ] Chín trạm có `Address` rỗng không để lại dòng địa chỉ trống.
- [ ] Tìm theo tên trạm và theo tên đường đều trả kết quả từ mốc 2 ký tự trở lên.
- [ ] Đổi bán kính cập nhật lại danh sách và giữ nguyên giá trị sau khi tắt mở lại ứng dụng.
- [ ] Cuối danh sách có ghi chú phân biệt khoảng cách chim bay với đường đi bộ thực tế.
- [ ] Có unit test cho `haversineMeters`, lọc bán kính (gồm ca nằm đúng trên biên), gộp theo `StationId` và khớp không dấu trên tên/địa chỉ.

### Ca biên
- Chưa cấp quyền vị trí: để danh sách trống kèm lời mời bật quyền; không lấy toạ độ mặc định trung tâm TP.HCM để giả làm kết quả gần người dùng.
- Hai trạm trùng tên nhưng khác `StationId` (hai trạm đối diện bên đường): hiển thị đủ hai dòng, không gộp theo tên.
- Bán kính lớn (`1000 m`) ở khu trung tâm có nhiều trạm: danh sách cuộn trong sheet và chỉ vẽ marker nằm trong bán kính đang chọn để giữ tốc độ khung hình.
- Hai trạm khác `StationId` nhưng trùng khít toạ độ: vẫn giữ cả hai trong danh sách, thứ tự ổn định theo `StationId`.

## 4. Kiểm thử
- Tự động (`domain/NearbyStops`): kiểm tra `haversineMeters` trên 3 cặp toạ độ mẫu, bảng lọc biên `499 / 500 / 501 m`, gộp theo `StationId` với trạm `35` và khớp tiền tố địa chỉ (`"le loi"`).
- Trực quan: giả lập vị trí ở Bến Thành để đối chiếu danh sách và marker; đổi bán kính từ `100 m` lên `1000 m`; đóng hẳn ứng dụng rồi mở lại để kiểm tra giá trị bán kính đã lưu.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: sheet danh sách trạm gần trong `MapScreen` và màn con `StationDetailScreen`.
- Dữ liệu hiển thị:
  - Sheet trạm gần: tên Trạm (`titleMedium`), số tuyến đi qua, `"Cách {m} m (chim bay)"` (`bodyMedium`), bộ chọn bán kính `100 / 300 / 500 / 1000 m` và ghi chú phân biệt chim bay với đường đi bộ.
  - `StationDetailScreen`: tên trạm, địa chỉ (ẩn dòng nếu rỗng), danh sách Tuyến và Chiều tuyến đi qua kèm thứ tự lượt trạm.
- Material 3 primitives & CTA: `BottomSheetScaffold` / `ModalBottomSheet`, `FilterChip` + `DropdownMenu` (chọn bán kính), `OutlinedTextField` (tìm trạm), `LazyColumn`, `ListItem`, `TopAppBar`. Primary CTA: `0` nút `Button` filled; ở nhánh thiếu quyền dùng `FilledTonalButton` `"Mở cài đặt"`.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` `4.dp` ở đầu sheet kèm dòng `"Đang xác định vị trí..."` khi đang chờ toạ độ.
  - `Empty`: có vị trí nhưng không có trạm trong bán kính đang chọn → `"Không có trạm nào trong bán kính {r} m quanh bạn."` kèm nút nâng lên mức bán kính lớn hơn.
  - `Error`: chưa cấp quyền vị trí → để trống danh sách, hiện thông báo mời cấp quyền và nút `Mở cài đặt` (không lấy toạ độ mặc định làm trạm gần).
  - `Success`: danh sách trạm đã gộp theo `StationId` khớp với marker trên bản đồ và không tràn chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Không gọi dịch vụ Đường đi bộ thực tế ở danh sách trạm gần (chỉ dùng Khoảng cách chim bay; đường đi bộ thuộc `TASK-08` và `TASK-09`).
- Chưa nối vào ô tìm kiếm hợp nhất trên `HomeScreen` (`TASK-07`).

---

*Nguồn chuẩn: `docs/tasks/TASK-05.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #48.*
