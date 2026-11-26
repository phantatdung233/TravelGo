# [TASK-10A] Màn tìm đường A→B (RouteSearchScreen): chọn điểm 4 nguồn, xếp hạng và 5 nhánh trạng thái

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-10A`  
**GitHub Issue**: [#43](https://github.com/phantatdung233/TravelGo/issues/43)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-search-screen`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `23/12/2026 – 26/12/2026`  
**Labels**: `enhancement`, `routing`, `ui`, `map`, `m3`, `ready-for-agent`  
**Blocked by**: #42 (TASK-09), #50 (TASK-07)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Dựng `RouteSearchViewModel` và `RouteSearchScreen` nối vào `JourneyPlanner` (`TASK-09`): cho chọn điểm đi và điểm đến từ 4 nguồn (vị trí hiện tại, ghim tâm bản đồ, chọn trạm, chọn địa điểm yêu thích), đảo điểm một chạm, nút `Tìm` và `Huỷ`, bộ đổi 2 chế độ xếp hạng cùng danh sách tối đa `3` thẻ Phương án.
- Xử lý đủ 5 nhánh rỗng và lỗi theo thứ tự ưu tiên: quyền vị trí → không có tuyến → quá xa trạm → chưa tính được đường đi bộ. Các câu báo không tìm thấy hành trình đều giữ cụm `"trên mạng tuyến nền"`.

## 2. Hướng dẫn triển khai
- Pha 1 (`RouteSearchViewModel` với `StateFlow`):
  - Chuỗi trạng thái:
    ```
    Idle → Resolving → Ready(plans, selectedIndex, rankingMode)
                     | NoRoute | OriginTooFar | DestinationTooFar
                     | WalkUnavailable | LocationPermissionDenied
    ```
  - Đổi `rankingMode` (`FEWEST_TRANSFERS` / `FASTEST`) chỉ sắp xếp lại danh sách `plans` đang có trong bộ nhớ, không gọi lại `JourneyPlanner.plan()`.
  - Đảo điểm hoán đổi cả toạ độ lẫn nguồn của hai `PlacePoint`; nếu người dùng đổi điểm trong lúc đang `Resolving` thì huỷ ngay job tìm đường trước đó.
  - Nhận tham số điều hướng `routeSearch?from=&to=` từ chip Lộ trình quen thuộc (`TASK-06`) và tự kích hoạt `plan()` ngay khi vào màn.
  - Khi nguồn là vị trí hiện tại: dùng toạ độ cuối nếu mới lấy trong vòng `5` phút, quá `5` phút thì lấy toạ độ mới kèm trạng thái chờ.
- Pha 2 (`RouteSearchScreen` & chế độ ghim bản đồ):
  - Hai ô chọn điểm đi và điểm đến, nút `Đảo điểm`, nút `Tìm` (`Button` filled) và nút `Huỷ` khi đang `Resolving`.
  - Chế độ `"Bấm trên bản đồ"`: đặt ghim cố định ở tâm khung bản đồ, người dùng kéo bản đồ đưa điểm cần chọn vào tâm rồi bấm `"Xác nhận"`.
  - Thanh `SingleChoiceSegmentedButtonRow` gồm 2 mục: `"Ưu tiên ít chuyển tuyến"` (mặc định) và `"Ưu tiên nhanh"`.
  - Danh sách tối đa `3` thẻ phương án hiển thị `"≈ {n} phút (ước tính)"`, số Lần chuyển tuyến, tổng số mét đi bộ và giá vé 3 nhánh.
  - Câu thông báo cho 5 nhánh rỗng/lỗi:
    - `LocationPermissionDenied`: `"Chưa có quyền vị trí. Chọn điểm đi bằng cách chạm bản đồ, chọn trạm, hoặc chọn địa điểm yêu thích."` kèm nút `"Mở cài đặt"`.
    - `NoRoute`: `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."`
    - `OriginTooFar` / `DestinationTooFar`: `"Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền."` (hoặc điểm đến) kèm nút `"Chọn lại"`.
    - `WalkUnavailable`: `"Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại."` kèm nút `"Thử lại"`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Chọn được điểm đi và điểm đến từ cả 4 nguồn: vị trí hiện tại, ghim tâm bản đồ, chọn trạm, chọn địa điểm yêu thích.
- [ ] Nút đảo hoán đổi đúng hai điểm; bấm `Tìm` liên tiếp không tạo hai lượt chạy trùng nhau.
- [ ] Hiển thị tối đa `3` thẻ phương án; đổi chế độ xếp hạng đổi lại thứ tự ngay mà không chạy lại thuật toán.
- [ ] Năm nhánh rỗng và lỗi hiển thị đúng thông điệp theo thứ tự ưu tiên; nút `"Thử lại"` ở `WalkUnavailable` chạy lại thành công sau khi có mạng.
- [ ] Chạm chip `Nhà ↔ Nơi làm việc` từ `HomeScreen` mở màn tìm đường và tự chạy tìm phương án.
- [ ] Xoay màn hình không làm mất hai điểm đã chọn hay danh sách kết quả.
- [ ] Có host Compose UI test cho luồng chính, đổi xếp hạng, đảo điểm và cả 5 nhánh rỗng/lỗi.

### Ca biên
- Đổi điểm đi hoặc điểm đến khi lượt tìm trước chưa xong: huỷ lượt cũ để kết quả trả trễ không ghi đè lên lựa chọn mới.
- Bàn phím ảo đang mở lúc bấm `Tìm`: đóng bàn phím để không che danh sách phương án.
- Khi bật `fontScale = 1.3f`: thẻ phương án không bị cắt mất số hiệu tuyến hay thời gian ước tính.

## 4. Kiểm thử
- Tự động (Pha 1): unit test `RouteSearchViewModel` với planner giả và nguồn vị trí giả (chuyển trạng thái, huỷ lượt cũ, đổi xếp hạng không gọi lại `plan()`, tự chạy từ tham số `from`/`to`).
- Tự động (Pha 2): host Compose UI test kiểm tra chọn điểm, hiển thị 3 thẻ, đảo điểm, đổi xếp hạng, 5 nhánh rỗng/lỗi và bố cục ở `fontScale = 1.3f`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `RouteSearchScreen` và màn chọn điểm bằng ghim tâm bản đồ.
- Dữ liệu hiển thị: ô điểm đi/đến (tên kèm icon nguồn), 2 tuỳ chọn xếp hạng (`"Ưu tiên ít chuyển tuyến"` / `"Ưu tiên nhanh"`, không dùng từ `"nhanh nhất"`), tối đa 3 thẻ Phương án (`"≈ {n} phút (ước tính)"`, số lần chuyển tuyến, tổng đi bộ, giá vé 3 nhánh).
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar`, `OutlinedTextField`, `IconButton` / `TextButton` (`Đảo điểm`, `Huỷ`), `Button` (`"Tìm"` làm Primary CTA trên màn tìm đường; `"Xác nhận"` trên màn ghim bản đồ), `SingleChoiceSegmentedButtonRow` + `SegmentedButton`, `Card` (thẻ đang chọn dùng nền `secondaryContainer`, viền `primary` `2.dp` và icon dấu kiểm).
- 4 trạng thái bắt buộc:
  - `Loading` (`Resolving`): `LinearProgressIndicator` kèm nút `"Huỷ"`, khoá gửi lặp yêu cầu.
  - `Empty`: (a) `Idle` chưa chọn đủ hai điểm → khoá nút `"Tìm"`; (b) `NoRoute` → hiện câu thông báo có cụm `"trên mạng tuyến nền"`.
  - `Error`: 4 nhánh riêng (`LocationPermissionDenied`, `OriginTooFar`, `DestinationTooFar`, `WalkUnavailable`), mỗi nhánh có nút khôi phục tương ứng.
  - `Success` (`Ready`): hiển thị từ 1 đến 3 thẻ phương án, cho phép chạm đổi thẻ đang chọn.

## 6. Ngoài phạm vi
- Chưa dựng `PlanDetailSheet` (timeline từng chặng) và chưa vẽ đường đa chặng của phương án lên bản đồ (`TASK-10B`).
- Chưa gắn nguồn tìm địa chỉ qua Nominatim (`TASK-11`).

---

*Nguồn chuẩn: `docs/tasks/TASK-10A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #43.*
