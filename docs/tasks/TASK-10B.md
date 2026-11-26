# [TASK-10B] Chi tiết phương án (PlanDetailSheet) và vẽ lộ trình đa chặng trên bản đồ

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-10B`  
**GitHub Issue**: [#56](https://github.com/phantatdung233/TravelGo/issues/56)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/plan-detail-map-overlay`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `26/12/2026 – 28/12/2026`  
**Labels**: `enhancement`, `routing`, `map`, `ui`, `m3`, `ready-for-agent`  
**Blocked by**: #43 (TASK-10A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Bổ sung phần hiển thị bản đồ và chi tiết chặng cho kết quả tìm đường từ `TASK-10A`:
  1. Vẽ Phương án đang chọn lên `TravelGoMap` (tách biệt chặng đi bộ, chặng xe buýt, Đoạn minh hoạ, marker trạm lên/xuống/chuyển tuyến và căn khung nhìn bằng `computeCameraBounds`).
  2. Mở `PlanDetailSheet` (`ModalBottomSheet`) liệt kê từng Chặng theo thứ tự thời gian cho cả 4 dạng phương án: đi thẳng, chuyển tuyến tại cùng trạm, chuyển tuyến đi bộ sang trạm khác và phương án có đoạn thiếu hình dạng.

## 2. Hướng dẫn triển khai
- Pha 1 (Ánh xạ dữ liệu hiển thị qua `PlanOverlayMapper` và `PlanTimelineMapper`):
  - Chuyển `Plan` sang danh sách lớp vẽ bản đồ:
    - Chặng `Walk`: polyline nét đứt màu `tertiary` lấy từ hình dạng của `WalkRouteProvider`.
    - Chặng `Ride`: các đoạn có `pathPoints` vẽ nét liền màu `primary`; đoạn rỗng vẽ Đoạn minh hoạ nét đứt màu `outlineVariant` kèm cờ bật chú thích.
    - Marker: điểm đi, trạm lên (`primary`), trạm chuyển tuyến, trạm xuống (`error`), điểm đến; gọi `computeCameraBounds` ôm trọn phương án.
  - Chuyển `Plan` sang danh sách dòng trong timeline:
    - Chặng đi bộ: `"Đi bộ {m} m · ≈ {s} giây"`.
    - Chặng xe buýt: `RouteNo`, tên chiều thật, trạm lên, trạm xuống, số trạm đi qua và thời gian chặng (gắn thêm `"(ước tính)"` khi `estimated = true`).
    - Điểm chuyển tuyến: nếu cùng `StationId` thì ghi `"Chuyển tuyến tại {tên trạm}"` (không hiện dòng đi bộ `0 m`); nếu khác `StationId` thì ghi `"Đi bộ {m} m sang trạm {tên trạm} · ≈ {s} giây"`.
- Pha 2 (Bản đồ phương án & `PlanDetailSheet`):
  - Nhúng `TravelGoMap` vào màn kết quả tìm đường để vẽ phương án đang chọn; khi người dùng bấm sang thẻ phương án khác thì cập nhật lại các lớp polyline, marker và khung nhìn camera.
  - Khi bấm xem chi tiết phương án thì mở `PlanDetailSheet` (`ModalBottomSheet` bo góc `Shapes.extraLarge` = `28.dp`, không mở chồng sheet thứ hai).

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Bản đồ phân biệt rõ chặng đi bộ (nét đứt `tertiary`), chặng xe buýt (nét liền `primary`) và Đoạn minh hoạ (nét đứt `outlineVariant` kèm chú thích).
- [ ] Chọn thẻ phương án khác sẽ đổi đúng đường vẽ, marker trạm lên/xuống/chuyển tuyến và khung nhìn camera.
- [ ] `PlanDetailSheet` liệt kê đủ từng Chặng: đi bộ đầu, tuyến/chiều/trạm lên/trạm xuống/số trạm, bước chuyển tuyến (cùng trạm so với khác trạm), đi bộ cuối và nhãn `"(ước tính)"`.
- [ ] Trường hợp chuyển tuyến tại cùng `StationId` hiển thị `"Chuyển tuyến tại {trạm}"`, không in dòng đi bộ `0 m`.
- [ ] Có unit test cho `PlanTimelineMapper` và `PlanOverlayMapper` trên cả 4 dạng phương án cùng Compose UI test cho `PlanDetailSheet`.

### Ca biên
- Chặng đi bộ đầu hoặc cuối ngắn dưới `1 m` (người dùng đứng ngay tại trạm): ghi `"Tại trạm {tên}"` và bỏ qua việc vẽ polyline suy biến 1 điểm.
- Phương án đi qua đoạn thiếu hình dạng: hiện chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"` trên khung bản đồ và tại dòng chặng tương ứng.
- Ở `fontScale = 1.3f`: nội dung trong `PlanDetailSheet` cuộn dọc hết danh sách, không cắt mất tên trạm dài.

## 4. Kiểm thử
- Tự động (Pha 1): unit test ánh xạ timeline và lớp vẽ bản đồ cho 4 dạng phương án (đi thẳng, chuyển cùng trạm, chuyển khác trạm, thiếu hình dạng).
- Tự động & trực quan (Pha 2): host Compose UI test cho `PlanDetailSheet` trên 4 dạng phương án ở `fontScale = 1.3f`; kiểm tra trực tiếp hình vẽ trên bản đồ OSM thật với cặp điểm Bến Thành → Suối Tiên.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: khung bản đồ phương án và `PlanDetailSheet` (`ModalBottomSheet`).
- Dữ liệu hiển thị: dòng tóm tắt phương án (`"≈ {n} phút (ước tính)"`, giá vé), danh sách chặng theo trình tự di chuyển, đường vẽ đa chặng và chú thích `Đoạn minh hoạ`.
- Material 3 primitives & CTA: `ModalBottomSheet` (`Shapes.extraLarge`, `surfaceContainerHigh`), `LazyColumn`, `ListItem`, `Card`, `HorizontalDivider`, `OutlinedButton` / `TextButton` (`"Đóng"` / `"Xem trên bản đồ"`). Primary CTA: `0` nút `Button` filled trong sheet để không trùng với màn tìm đường bên dưới.
- 4 trạng thái bắt buộc:
  - `Loading`: khung giữ chỗ nhẹ khi đang dựng lớp vẽ lần đầu.
  - `Empty`: khi chưa có phương án nào được chọn, ẩn `PlanDetailSheet` và giữ bản đồ tại điểm đi/đến.
  - `Error`: chặng thiếu hình dạng hoặc thiếu giãn cách gắn nhãn `Đoạn minh hoạ` và `(ước tính)`.
  - `Success`: danh sách chặng trong sheet khớp với các đoạn vẽ trên bản đồ, chỉ mở 1 tầng bottom sheet.

## 6. Ngoài phạm vi
- Không dẫn đường đi bộ từng ngã rẽ theo thời gian thực và không gửi thông báo nhắc xuống trạm.

---

*Nguồn chuẩn: `docs/tasks/TASK-10B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #56.*
