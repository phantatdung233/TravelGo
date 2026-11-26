# [TASK-04B] Chi tiết tuyến (RouteDetailScreen): chiều tuyến, 3 trạng thái giá vé, hình dạng và lượt trạm

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-04B`  
**GitHub Issue**: [#54](https://github.com/phantatdung233/TravelGo/issues/54)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-detail-screen`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `10/12/2026 – 13/12/2026`  
**Labels**: `enhancement`, `route`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04A), #41 (TASK-03A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Dựng màn hình `RouteDetailScreen` mở từ `RoutesScreen` (`TASK-04A`) hoặc từ chi tiết trạm (`TASK-05`), hiển thị thông tin vận hành, 3 trạng thái giá vé, hình dạng đường đi trên `TravelGoMap` (`TASK-03A`) và danh sách trạm theo từng Chiều tuyến có dữ liệu.
- Theo `GLOSSARY.md`, tên mỗi tab chiều ghép từ trạm đầu → trạm cuối thật (`"Bến Thành → Suối Tiên"`), không dùng nhãn `"Chiều đi"` / `"Chiều về"` và không lấy `OutBoundDescription` hay `InBoundDescription`.

## 2. Hướng dẫn triển khai
- Pha 1 (Logic & state):
  - Hàm định dạng hiển thị thuần Kotlin trong `domain/`:
    - Giá vé gồm 3 nhánh: bình thường `"7.000đ"` (`#.##0đ`, viết liền không khoảng trắng trước `đ`); `FareConflict` (`336`) hiển thị giá trị gốc kèm cảnh báo `"Dữ liệu giá vé chưa thống nhất"`; `FareMissing` (`DL02`) hiển thị `"Chưa có dữ liệu giá vé"`. Không hiển thị là `"miễn phí"`.
    - Giãn cách: cặp `(12, 18)` → `"12 - 18 phút"`, `(60, 60)` → `"60 phút"`, `null` (`62-4`, `DL02`, `Water Bus 01`) → `"Chưa có dữ liệu giãn cách"`.
    - Đoạn vẽ bản đồ: tách các đoạn có `pathPoints` thành polyline nét liền (`primary`), các đoạn thiếu `pathPoints` (hoặc nối quanh Lượt trạm suy ra) thành Đoạn minh hoạ nét đứt (`outlineVariant`), mặc định bật `showIllustrativeSegments = true`.
  - `RouteDetailViewModel` quản lý chiều đang chọn và trạng thái bật/tắt Đoạn minh hoạ.
- Pha 2 (`RouteDetailScreen`):
  - `TopAppBar` hiển thị `Tuyến <RouteNo>` và nút quay lại.
  - `TabRow` chọn Chiều tuyến: tuyến một chiều (`DL01`, `DL02`) chỉ hiển thị `1` tab, không có nút tự tạo chiều ngược.
  - Khối thông tin vận hành kèm nhãn `"Tuyến đặc biệt — không tham gia tìm đường"` nếu là tuyến đặc biệt.
  - Khối bản đồ `TravelGoMap` vẽ chiều đang chọn, kèm chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"` và `Switch` `"Hiện đoạn minh hoạ"`.
  - Danh sách lượt trạm theo thứ tự: gắn nhãn `"* Bổ sung từ chiều ngược"` cho Lượt trạm suy ra; chạm vào trạm mở route chi tiết trạm (`station/{stationId}`).

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Chi tiết tuyến hiển thị đúng tên tuyến, tên chiều thật (`trạm đầu → trạm cuối`), giờ hoạt động, Giãn cách và giá vé.
- [ ] Tuyến `336` hiện cảnh báo giá vé chưa thống nhất; `DL02` hiện `"Chưa có dữ liệu giá vé"` và chỉ có `1` tab chiều; `62-4` hiện `"Chưa có dữ liệu giãn cách"`.
- [ ] Hình dạng tuyến vẽ theo đúng thứ tự trạm; đoạn thiếu `pathPoints` vẽ nét đứt kèm chú thích; tắt `Switch` ẩn các đoạn minh hoạ.
- [ ] Ba Lượt trạm suy ra (`R8/0`, `R57/0`, `R130/1`) có nhãn `"* Bổ sung từ chiều ngược"`.
- [ ] Có unit test cho định dạng 3 nhánh giá vé, giãn cách và hàm tách đoạn thật / đoạn minh hoạ.

### Ca biên
- Chiều đang chọn có đủ `pathPoints` ở mọi đoạn: ẩn chú thích và công tắc `"Hiện đoạn minh hoạ"` để tránh gây nhầm lẫn.
- Chiều tuyến chỉ có 1 trạm: dựng tiêu đề chiều an toàn, không văng lỗi chỉ số.
- Điều hướng vào `routeId` không tồn tại: hiển thị trạng thái `Empty`/`Error` kèm nút quay lại, không sập ứng dụng.

## 4. Kiểm thử
- Tự động (Pha 1): unit test định dạng giá vé/giãn cách và hàm dựng danh sách polyline thật so với minh hoạ trên dữ liệu `R8`, `336`, `62-4`, `DL02`.
- Tự động & trực quan (Pha 2): Compose UI test cho `RouteDetailScreen` (2 chiều so với 1 chiều, 3 nhánh giá vé, bật/tắt đoạn minh hoạ, nhãn lượt trạm suy ra) ở `fontScale = 1.0f` và `1.3f`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `RouteDetailScreen`.
- Dữ liệu hiển thị: `RouteNo`, tên tuyến, tên chiều thật trên `TabRow`, giờ hoạt động, giãn cách, 3 nhánh giá vé, bản đồ hình dạng kèm chú thích đoạn minh hoạ và danh sách lượt trạm.
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar`, `TabRow` + `Tab`, `Card` (`surfaceContainerLow`), `Switch`, `LazyColumn`, `ListItem`, `HorizontalDivider`. Primary CTA: `0` nút `Button` filled.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` khi đang nạp chi tiết tuyến.
  - `Empty`: khi không tìm thấy `routeId`, hiển thị `"Không tìm thấy thông tin tuyến trên bộ dữ liệu nền"` kèm nút quay lại.
  - `Error`: gắn nhãn cảnh báo dữ liệu (`errorContainer` cho `fareConflict`, nhãn thiếu giá vé/giãn cách, nét đứt `outlineVariant` cho đoạn minh hoạ).
  - `Success`: hiển thị bản đồ và danh sách trạm theo chiều, không cắt chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Chưa dựng nội dung đầy đủ của `StationDetailScreen` (`TASK-05`; ở task này chỉ đăng ký điều hướng theo `stationId`).
- Không tự sửa giá vé tuyến `336` và không nội suy hình dạng đường từ dịch vụ bên ngoài.

---

*Nguồn chuẩn: `docs/tasks/TASK-04B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #54.*
