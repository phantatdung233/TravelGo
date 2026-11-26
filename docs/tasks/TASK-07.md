# [TASK-07] Tìm kiếm hợp nhất một ô cho tuyến, trạm, địa điểm yêu thích

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-07`  
**GitHub Issue**: [#50](https://github.com/phantatdung233/TravelGo/issues/50)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/unified-search`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `13/12/2026 – 15/12/2026`  
**Labels**: `enhancement`, `search`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #54 (TASK-04B), #48 (TASK-05), #49 (TASK-06)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Gộp tìm kiếm Tuyến, Trạm và Địa điểm yêu thích vào một ô duy nhất trên `HomeScreen`, trả kết quả theo nhóm ngay khi gõ từ 2 ký tự trở lên và mở đúng màn đích khi chạm chọn.
- Chạy trên dữ liệu trong bộ nhớ, không phát sinh truy vấn mạng khi gõ. Dòng `"Tìm địa chỉ"` đặt cố định ở cuối danh sách dưới dạng điểm nối hành động để `TASK-11` gắn Nominatim sau.
- Đặt bộ tìm kiếm (`SearchIndex`) trong `domain/` để kiểm thử độc lập và dùng lại cho luồng chọn điểm đi/đến ở `TASK-10A`.

## 2. Hướng dẫn triển khai
- Interface `SearchSource` (thuần Kotlin):
  ```
  search(normalizedQuery: String): List<SearchResult>
  // SearchResult = RouteResult(routeId) | StopResult(stationId) | FavoriteResult(placeId)
  ```
- Chuẩn hoá chuỗi truy vấn một lần ở đầu vào bằng `TextNormalizer` của `TASK-04A`; các nguồn con nhận chuỗi đã chuẩn hoá mà không xử lý lặp lại.
- Thứ tự nhóm kết quả: Tuyến → Trạm → Địa điểm yêu thích → dòng hành động `"Tìm địa chỉ"`. Nhóm không có kết quả thì ẩn tiêu đề nhóm đó.
- Điều hướng khi chạm kết quả:
  - Tuyến → mở màn chi tiết tuyến (`TASK-04B`).
  - Trạm → mở màn chi tiết trạm (`TASK-05`).
  - Địa điểm yêu thích → mở bottom sheet `"Dùng làm điểm đi / điểm đến"` (qua `PlacePicker` của `TASK-06`).
- Debounce `150` đến `250 ms` khi người dùng đang gõ; chỉ giữ kết quả của truy vấn mới nhất, huỷ các lượt tính cũ đến trễ.
- Khi không khớp mục cục bộ nào: hiện `"Không tìm thấy kết quả cho \"<từ khoá>\"."` và vẫn để dòng `"Tìm địa chỉ"` bấm được.
- Trên `HomeScreen`: ô nhập có nút xoá nhanh; lúc đang nhập từ khoá thì vùng bên dưới hiển thị danh sách kết quả phân nhóm, khi xoá hết chữ thì trả lại bố cục màn chính.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Gõ `"ben thanh"` trả về cả trạm Bến Thành lẫn các tuyến có tên hoặc điểm đầu Bến Thành.
- [ ] Gõ `"60"` hiện nhóm Tuyến gồm `60` và các tuyến nhánh `60-*`.
- [ ] Gõ tên địa điểm đã lưu hiện nhóm Địa điểm yêu thích.
- [ ] Kết quả tách nhóm đúng thứ tự; chạm từng loại kết quả mở đúng màn hoặc bottom sheet tương ứng.
- [ ] Khi không khớp dữ liệu cục bộ, hiện thông báo rỗng và vẫn bấm được mục `"Tìm địa chỉ"`.
- [ ] Không có truy vấn mạng nào phát sinh trong lúc gõ (kiểm tra qua network inspector hoặc log OkHttp).
- [ ] Có unit test cho `domain/SearchIndex`: chuẩn hoá không dấu, khớp tiền tố, gom nhóm, ẩn nhóm rỗng và bỏ qua chuỗi dưới 2 ký tự.

### Ca biên
- Chuỗi 1 ký tự: chưa lọc danh sách cục bộ nhưng vẫn hiện dòng `"Tìm địa chỉ"`.
- Chuỗi toàn khoảng trắng: coi như chưa nhập.
- Từ khoá khớp đồng thời tuyến và trạm trùng tên (như `"Bến Thành"`): hiển thị cả hai nhóm.
- Chuỗi gõ dở dấu kiểu Telex/VNI (`"ben1 thanh"`): không khớp, ghi nhận là giới hạn của bộ bỏ dấu Unicode.
- Kết quả của từ khoá cũ trả về sau khi người dùng đã xoá ô nhập: loại bỏ để không làm nháy giao diện.

## 4. Kiểm thử
- Tự động (`domain/SearchIndex`): bảng ca từ khoá → danh sách kết quả mong đợi trên bộ asset thật của `TASK-02A`/`TASK-02B`, kiểm tra thứ tự nhóm và việc ẩn tiêu đề nhóm rỗng.
- Trực quan: nhập lần lượt `"b"`, `"be"`, `"ben thanh"`, `"60"` và tên một địa điểm yêu thích đã lưu để kiểm tra danh sách nhóm, điều hướng và xác nhận không phát sinh request mạng.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: ô tìm kiếm hợp nhất và danh sách kết quả phân nhóm trên `HomeScreen` (dùng lại ở `TASK-10A`).
- Dữ liệu hiển thị: các nhóm Tuyến → Trạm → Địa điểm yêu thích (ẩn tiêu đề nhóm trống) và dòng hành động `"Tìm địa chỉ"` ở cuối.
- Material 3 primitives & CTA: `SearchBar` hoặc `OutlinedTextField` (kèm `IconButton` xoá chữ), `LazyColumn`, `ListItem`, `HorizontalDivider`, `ModalBottomSheet` (`"Dùng làm điểm đi / điểm đến"`). Primary CTA: `0` nút `Button` filled.
- 4 trạng thái bắt buộc:
  - `Loading`: lọc trong bộ nhớ với debounce `150` đến `250 ms`, bỏ kết quả cũ đến trễ.
  - `Empty`: (a) chuỗi `< 2` ký tự hoặc toàn khoảng trắng → giữ bố cục màn chính / hiện dòng `"Tìm địa chỉ"`; (b) chuỗi `≥ 2` ký tự không khớp mục nào → hiện `"Không tìm thấy kết quả cho \"<từ khoá>\"."` và vẫn cho bấm `"Tìm địa chỉ"`.
  - `Error`: nếu dữ liệu nền chưa nạp xong, hiện thông báo ngắn và giữ lối vào `"Tìm địa chỉ"`.
  - `Success`: hiển thị danh sách phân nhóm tiếng Việt, chạm mở đúng đích, không tràn chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Không gọi mạng khi người dùng gõ tìm kiếm.
- Chưa nối adapter Nominatim thật vào dòng `"Tìm địa chỉ"` (`TASK-11`).

---

*Nguồn chuẩn: `docs/tasks/TASK-07.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #50.*
