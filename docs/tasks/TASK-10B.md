# [TASK-10B] Chi tiết phương án (PlanDetailSheet) và vẽ lộ trình đa chặng trên bản đồ

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-10B`  
**GitHub Issue**: [#56](https://github.com/phantatdung233/TravelGo/issues/56)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/plan-detail-map-overlay`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `26/12/2026 – 28/12/2026`  
**Labels**: `enhancement`, `routing`, `map`, `ui`, `m3`, `ready-for-agent`  
**Blocked by**: #43 (TASK-10A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Hoàn thiện trải nghiệm xem kết quả tìm đường sau `TASK-10A`:
  1. Vẽ trực quan **Phương án** đang được chọn lên `TravelGoMap` (phân biệt chặng đi bộ, chặng xe buýt, **Đoạn minh hoạ**, marker trạm lên / xuống / chuyển tuyến và tự căn khung nhìn `CameraBounds`).
  2. Mở `PlanDetailSheet` (`ModalBottomSheet`) hiển thị timeline từng **Chặng** cho đủ 4 biến thể phương án (đi thẳng, chuyển tuyến tại cùng trạm, chuyển tuyến đi bộ sang trạm khác, có chặng ước tính thiếu hình dạng).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — Ánh xạ dữ liệu hiển thị (`PlanOverlayMapper` & `PlanTimelineMapper`)**:
  - Chuyển `Plan` thành danh sách lớp vẽ bản đồ:
    - Chặng `Walk`: polyline nét đứt màu `tertiary` từ geometry của `WalkRouteProvider`.
    - Chặng `Ride`: các đoạn có `pathPoints` vẽ nét liền màu `primary`; đoạn thiếu hình dạng vẽ **Đoạn minh hoạ** nét đứt màu `outlineVariant` kèm cờ hiển thị chú thích.
    - Marker: điểm đi, trạm lên (`primary`), trạm chuyển tuyến, trạm xuống (`error`), điểm đến; tính `computeCameraBounds` bao trọn phương án.
  - Chuyển `Plan` thành các mục timeline:
    - Chặng đi bộ: `"Đi bộ {m} m · ≈ {s} giây"`.
    - Chặng xe buýt: `RouteNo`, tên chiều thật, trạm lên, trạm xuống, số trạm đi qua, thời gian chặng (kèm `"(ước tính)"` nếu `estimated = true`).
    - Chuyển tuyến: cùng `StationId` → `"Chuyển tuyến tại {tên trạm}"` (không hiện `0 m` đi bộ); khác `StationId` → `"Đi bộ {m} m sang trạm {tên trạm} · ≈ {s} giây"`.
- **Pha 2 — Bản đồ phương án & `PlanDetailSheet`**:
  - Tích hợp khung `TravelGoMap` hiển thị phương án đang chọn trên màn kết quả tìm đường; đổi thẻ phương án đang chọn tự cập nhật đường vẽ và khung nhìn camera.
  - Chạm xem chi tiết thẻ phương án mở `PlanDetailSheet` (`ModalBottomSheet` bo góc `Shapes.extraLarge` = `28.dp`, không mở chồng thêm sheet thứ hai).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Bản đồ phân biệt rõ chặng đi bộ (nét đứt `tertiary`), chặng xe buýt (nét liền `primary`) và **Đoạn minh hoạ** (nét đứt `outlineVariant` + chú thích).
- [ ] Đổi giữa các thẻ phương án cập nhật đúng đường vẽ, marker trạm lên/xuống/chuyển tuyến và khung nhìn camera.
- [ ] `PlanDetailSheet` hiển thị đầy đủ từng **Chặng**: đi bộ đầu, tuyến/chiều/trạm lên/trạm xuống/số trạm, chuyển tuyến (cùng trạm vs khác trạm), đi bộ cuối và cờ `"(ước tính)"`.
- [ ] Chuyển tuyến tại cùng `StationId` hiển thị `"Chuyển tuyến tại {trạm}"`, không hiện dòng đi bộ `0 m`.
- [ ] Unit test cho `PlanTimelineMapper` / `PlanOverlayMapper` trên đủ 4 biến thể phương án và Compose UI test cho `PlanDetailSheet`.

### Ca biên cần xử lý (Edge Cases):
- Chặng đi bộ đầu hoặc cuối có khoảng cách `< 1 m` (người dùng đứng ngay tại trạm): hiển thị gọn `"Tại trạm {tên}"` và không vẽ polyline suy biến 1 điểm.
- Phương án có đoạn thiếu hình dạng: hiển thị chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"` trên cả bản đồ lẫn dòng chặng tương ứng.
- `fontScale = 1.3f`: timeline trong `PlanDetailSheet` cuộn dọc đầy đủ, không cắt chữ tên trạm dài.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1): unit test ánh xạ timeline & polyline cho 4 biến thể phương án (đi thẳng, chuyển cùng trạm, chuyển khác trạm, thiếu hình dạng).
- Tự động & Trực quan (Pha 2): host Compose UI test cho `PlanDetailSheet` ở 4 biến thể và `fontScale = 1.3f`; kiểm tra trực quan đường vẽ trên bản đồ OSM thật với cặp điểm Bến Thành → Suối Tiên.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Khung bản đồ phương án và `PlanDetailSheet` (`ModalBottomSheet`).
- **Dữ liệu hiển thị**: Tóm tắt phương án (`"≈ {n} phút (ước tính)"`, giá vé), danh sách các chặng theo thứ tự thời gian, đường vẽ đa chặng và chú thích `Đoạn minh hoạ`.
- **Material 3 Primitives & CTA**: `ModalBottomSheet` (`Shapes.extraLarge`, `surfaceContainerHigh`), `LazyColumn`, `ListItem`, `Card`, `HorizontalDivider`, `OutlinedButton` / `TextButton` (`"Đóng"` / `"Xem trên bản đồ"`). **Primary CTA**: Không thêm `Button` filled cạnh tranh với màn tìm đường bên dưới.
- **4 Trạng thái bắt buộc**:
  - `Loading`: Khung giữ chỗ nhẹ nếu đang dựng lớp vẽ lần đầu.
  - `Empty`: Chưa có phương án chọn → ẩn `PlanDetailSheet` và giữ bản đồ ở vị trí điểm đi/đến.
  - `Error`: Chặng có dữ liệu thiếu hình dạng/giãn cách → hiển thị rõ huy hiệu `Đoạn minh hoạ` và `(ước tính)`.
  - `Success`: Timeline và bản đồ khớp nhau 100%, không lồng quá 1 tầng bottom sheet.

---

## 6. Ngoài phạm vi (Out of Scope)
- Không dẫn đường đi bộ từng ngã rẽ theo thời gian thực và không gửi thông báo nhắc xuống trạm.

---

*Nguồn chuẩn: `docs/tasks/TASK-10B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #56.*
