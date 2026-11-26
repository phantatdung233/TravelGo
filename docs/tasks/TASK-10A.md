# [TASK-10A] Màn tìm đường A→B (RouteSearchScreen): chọn điểm 4 nguồn, xếp hạng và 5 nhánh trạng thái

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-10A`  
**GitHub Issue**: [#43](https://github.com/phantatdung233/TravelGo/issues/43)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-search-screen`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `23/12/2026 – 26/12/2026`  
**Labels**: `enhancement`, `routing`, `ui`, `map`, `m3`, `ready-for-agent`  
**Blocked by**: #42 (TASK-09), #50 (TASK-07)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Xây dựng `RouteSearchViewModel` và màn hình `RouteSearchScreen` nối vào `JourneyPlanner` (`TASK-09`): chọn điểm đi / điểm đến bằng 4 nguồn (vị trí hiện tại, ghim tâm bản đồ, chọn trạm, chọn địa điểm yêu thích), đảo điểm một chạm, nút `Tìm` + `Huỷ`, bộ chọn 2 chế độ xếp hạng và danh sách tối đa `3` thẻ **Phương án**.
- Xử lý đầy đủ 5 nhánh rỗng/lỗi theo thứ tự ưu tiên: quyền vị trí → không có tuyến → quá xa → thiếu đường đi bộ. Mọi thông điệp không có lộ trình đều kèm cụm `"trên mạng tuyến nền"`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — `RouteSearchViewModel` (`StateFlow`)**:
  - Máy trạng thái:
    ```
    Idle → Resolving → Ready(plans, selectedIndex, rankingMode)
                     | NoRoute | OriginTooFar | DestinationTooFar
                     | WalkUnavailable | LocationPermissionDenied
    ```
  - Đổi `rankingMode` (`FEWEST_TRANSFERS` / `FASTEST`) chỉ sắp xếp lại danh sách `plans` đã có, **không** gọi lại `JourneyPlanner.plan()`.
  - Đảo điểm hoán đổi cả toạ độ lẫn nguồn của hai `PlacePoint`; đổi điểm trong lúc `Resolving` huỷ ngay coroutine cũ.
  - Nhận tham số điều hướng `routeSearch?from=&to=` từ chip **Lộ trình quen thuộc** (`TASK-06`) và tự kích hoạt `plan()` ngay khi mở.
  - Vị trí hiện tại: lấy fix cuối nếu còn hạn `≤ 5 phút`, quá hạn thì yêu cầu fix mới kèm trạng thái chờ.
- **Pha 2 — `RouteSearchScreen` & Chọn điểm trên bản đồ**:
  - Hai ô điểm đi / điểm đến + nút `Đảo điểm` + nút `Tìm` (`Button` filled duy nhất) + nút `Huỷ` khi `Resolving`.
  - Chế độ `"Bấm trên bản đồ"`: ghim hồng cố định ở tâm khung bản đồ, người dùng kéo bản đồ và bấm `"Xác nhận"` để chốt toạ độ tâm.
  - `SingleChoiceSegmentedButtonRow` với 2 mục: `"Ưu tiên ít chuyển tuyến"` (mặc định) và `"Ưu tiên nhanh"`.
  - Danh sách tối đa `3` thẻ phương án: `"≈ {n} phút (ước tính)"`, số **Lần chuyển tuyến**, tổng mét đi bộ và giá vé 3 nhánh.
  - Nội dung 5 nhánh lỗi/rỗng:
    - `LocationPermissionDenied`: `"Chưa có quyền vị trí. Chọn điểm đi bằng cách chạm bản đồ, chọn trạm, hoặc chọn địa điểm yêu thích."` + nút `"Mở cài đặt"`.
    - `NoRoute`: `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."`
    - `OriginTooFar` / `DestinationTooFar`: `"Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền."` (hoặc điểm đến) + nút `"Chọn lại"`.
    - `WalkUnavailable`: `"Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại."` + nút `"Thử lại"`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Chọn điểm đi/đến hoạt động đủ 4 nguồn: vị trí hiện tại, ghim tâm bản đồ, chọn trạm, chọn địa điểm yêu thích.
- [ ] Nút đảo hoán đổi đúng hai điểm; bấm `Tìm` hai lần liên tiếp không sinh yêu cầu trùng.
- [ ] Hiển thị tối đa `3` thẻ phương án; đổi chế độ xếp hạng cập nhật thứ tự tức thì không chạy lại planner.
- [ ] 5 nhánh rỗng/lỗi hiển thị thông điệp riêng đúng thứ tự ưu tiên; nút `"Thử lại"` ở `WalkUnavailable` chạy lại thành công khi có mạng.
- [ ] Chạm chip `Nhà ↔ Nơi làm việc` từ `HomeScreen` mở thẳng màn tìm đường và tự chạy tìm phương án.
- [ ] Giữ nguyên điểm đi/đến và danh sách kết quả khi xoay màn hình.
- [ ] Host Compose UI test phủ luồng chính, đổi xếp hạng, đảo điểm và đủ 5 nhánh rỗng/lỗi.

### Ca biên cần xử lý (Edge Cases):
- Đổi điểm đi/đến khi lượt tìm trước chưa xong: huỷ lượt trước, kết quả đến muộn không ghi đè trạng thái mới.
- Bàn phím hệ thống đang mở khi bấm `Tìm`: tự ẩn bàn phím để không che khuất danh sách kết quả.
- `fontScale = 1.3f`: thẻ phương án không bị cắt mất mã số tuyến hay thời gian ước tính.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1): unit test `RouteSearchViewModel` với fake planner & fake location (chuyển trạng thái, huỷ lượt cũ, đổi xếp hạng không gọi lại `plan()`, tự chạy từ tham số `from`/`to`).
- Tự động (Pha 2): host Compose UI test cho luồng chọn điểm → hiển thị 3 thẻ, đảo điểm, đổi xếp hạng, 5 nhánh rỗng/lỗi và kiểm tra `fontScale = 1.3f`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `RouteSearchScreen` và chế độ chọn điểm bằng ghim tâm bản đồ.
- **Dữ liệu hiển thị**: Ô điểm đi/đến (tên + icon nguồn), 2 lựa chọn xếp hạng (`"Ưu tiên ít chuyển tuyến"` / `"Ưu tiên nhanh"` — không dùng `"nhanh nhất"`), tối đa 3 thẻ **Phương án** (`"≈ {n} phút (ước tính)"`, số lần chuyển tuyến, tổng đi bộ, giá vé 3 nhánh).
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `OutlinedTextField`, `IconButton` / `TextButton` (`Đảo điểm`, `Huỷ`), `Button` (`"Tìm"` — **1 Primary CTA duy nhất** trên màn tìm đường; ở màn ghim bản đồ là `"Xác nhận"`), `SingleChoiceSegmentedButtonRow` + `SegmentedButton`, `Card` (thẻ đang chọn dùng `secondaryContainer` + viền `primary` `2.dp` + dấu kiểm).
- **4 Trạng thái bắt buộc**:
  - `Loading` (`Resolving`): `LinearProgressIndicator` + nút `"Huỷ"`, khoá gửi trùng yêu cầu.
  - `Empty`: (a) `Idle` thiếu điểm → nút `"Tìm"` disabled; (b) `NoRoute` → thông điệp có cụm `"trên mạng tuyến nền"`.
  - `Error`: 4 nhánh riêng (`LocationPermissionDenied`, `OriginTooFar`, `DestinationTooFar`, `WalkUnavailable`), mỗi nhánh kèm nút khôi phục tương ứng.
  - `Success` (`Ready`): Hiển thị 1–3 thẻ phương án rõ ràng, chạm chọn thẻ hoạt động mượt.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa dựng `PlanDetailSheet` (timeline từng chặng) và chưa vẽ polyline đa chặng của phương án lên bản đồ (thuộc `TASK-10B`).
- Chưa nối nguồn tìm địa chỉ Nominatim (thuộc `TASK-11`).

---

*Nguồn chuẩn: `docs/tasks/TASK-10A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #43.*
