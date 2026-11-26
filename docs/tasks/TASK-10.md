# [TASK-10] Màn tìm đường A→B và vẽ phương án trên bản đồ

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-10`  
**GitHub Issue**: [#43](https://github.com/phantatdung233/TravelGo/issues/43)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-search-ui`  
**Milestone**: Mốc 3: Tìm Đường & Nghiệm Thu (22/12 – 31/12)  
**Khung thời gian dự kiến**: `23/12/2026 – 28/12/2026`  
**Labels**: `routing`, `ui`, `map`, `m3`, `ready-for-agent`  
**Blocked by**: #42 (TASK-09), #41 (TASK-03)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Màn tìm đường đầy đủ dùng `JourneyPlanner` của `TASK-09`: chọn điểm đi/đến bằng 4 cách, đảo điểm một chạm, tối đa 3 **Phương án** với bộ chọn xếp hạng, chi tiết từng **Chặng**, và bản đồ vẽ phương án đã chọn.
- Trạng thái màn hình bằng `StateFlow` trong `ViewModel` (không framework MVI):
  ```
  Idle → Resolving → Ready(plans) | NoRoute | OriginTooFar | DestinationTooFar
                                  | WalkUnavailable | LocationPermissionDenied
  ```
- Bốn nhánh lỗi + nhánh quyền vị trí, mỗi nhánh có thông điệp và hành động riêng, theo thứ tự ưu tiên: quyền vị trí → không có tuyến → quá xa → thiếu đường đi bộ.
- Mọi thông điệp "không có lộ trình" kèm cụm `"trên mạng tuyến nền"` (PRD, tránh hiểu nhầm là mạng hiện hành).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **`RouteSearchScreen`**:
  1. Hai ô điểm đi / điểm đến (hiện tên + icon nguồn: vị trí / trạm / yêu thích / ghim / địa chỉ).
  2. Nút đảo (hoán đổi hai `PlacePoint` bao gồm cả nguồn).
  3. Nút `Tìm` (khoá khi thiếu điểm, có spinner khi `Resolving`, có nút `Huỷ`).
  4. `SegmentedButton` xếp hạng: "Ưu tiên ít chuyển tuyến" (mặc định) / "Ưu tiên nhanh".
  5. Danh sách tối đa 3 thẻ phương án: `"≈ {n} phút (ước tính)"`, số **Lần chuyển tuyến**, tổng đi bộ, giá vé (3 nhánh của `TASK-04`).
- **Chi tiết phương án** (`PlanDetailSheet`): từng **Chặng** với
  - đi bộ: `"Đi bộ {m} m · ≈ {s} giây"`,
  - xe buýt: số tuyến, trạm lên, trạm xuống, số trạm, tên chiều tuyến,
  - chuyển tuyến: `"Chuyển tuyến tại {trạm}"` hoặc `"Đi bộ {m} m sang trạm {tên}"`,
  - cờ `estimated` → thêm `"(ước tính)"` sau thời gian.
- **Bản đồ phương án**: `TravelGoMap(mode = Full)`; chặng đi bộ dùng geometry từ `WalkRouteProvider` (màu/kiểu riêng, ví dụ nét liền màu xanh), chặng xe buýt dùng **Đoạn hình dạng** (nét đậm), thiếu hình dạng → **Đoạn minh hoạ** + chú thích; marker trạm lên/xuống/chuyển tuyến; camera fit bounds của phương án.
- **Chọn điểm trên bản đồ**: chế độ ghim, **ghim hồng cố định ở tâm**, kéo bản đồ, nút `Xác nhận` ghi toạ độ tâm.
- **Vị trí hiện tại**: dùng `FusedLocation`/`LocationManager` lấy fix cuối; hết hạn > 5 phút → xin fix mới kèm spinner.
- **Nhánh lỗi** — nội dung chốt:
  - `LocationPermissionDenied`: `"Chưa có quyền vị trí. Chọn điểm đi bằng cách chạm bản đồ, chọn trạm, hoặc chọn địa điểm yêu thích."` + nút `Mở cài đặt`.
  - `NoRoute`: `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."`
  - `OriginTooFar` / `DestinationTooFar`: `"Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền."` (tương ứng điểm đến) + nút `Chọn lại`.
  - `WalkUnavailable`: `"Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại."` + nút `Thử lại` (chạy lại `plan()`).
- **Chip Nhà ↔ Nơi làm việc** (từ `TASK-06`) điều hướng `routeSearch?from=&to=` → màn này tự chạy tìm ngay khi mở, không điền ô tìm kiếm.
- **Lưu trạng thái**: màn hình giữ điểm đi/đến + kết quả khi xoay hoặc quay lại từ tab khác (lưu trong ViewModel của NavBackStackEntry, không lưu qua tiến trình).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Chọn điểm đi/đến xong bằng cả 4 cách: vị trí hiện tại, ghim tâm bản đồ, chọn trạm, chọn địa điểm yêu thích.
- [ ] Nút đảo hoán đổi hai điểm đúng một chạm.
- [ ] Hiện tối đa 3 phương án; đổi chế độ xếp hạng → thứ tự cập nhật **không** chạy lại planner.
- [ ] Chi tiết phương án đủ: đi bộ đến trạm, tuyến, trạm lên, trạm xuống, số trạm, chuyển tuyến, đi bộ đến đích.
- [ ] Thời gian ghi đúng `"≈ {n} phút (ước tính)"`; đi bộ ghi `"Đi bộ {m} m · ≈ {s} giây"`.
- [ ] Bản đồ phân biệt chặng đi bộ và chặng xe buýt bằng màu/kiểu nét.
- [ ] 5 nhánh (4 lỗi + quyền) hiện thông điệp khác nhau, đúng thứ tự ưu tiên; **không** báo "không có tuyến" khi thực ra thiếu đường đi bộ.
- [ ] Nút `Thử lại` chạy lại và thành công khi mạng đã về.
- [ ] Từ chối quyền vị trí → vẫn tìm được khi chọn điểm thủ công.
- [ ] Chip Nhà ↔ Nơi làm việc mở thẳng màn kết quả đã có phương án.
- [ ] Compose UI test cho luồng chính và 4 nhánh lỗi (host test với fake provider).

### Ca biên cần xử lý (Edge Cases):
- Bấm `Tìm` hai lần liên tiếp: chỉ một lượt chạy, lượt sau không tạo request mới (debounce/idempotent).
- Đổi điểm trong khi `Resolving`: huỷ lượt cũ, trạng thái không bị ghi đè bởi kết quả cũ.
- Ghim bản đồ ở vị trí quá xa TP.HCM: vẫn cho xác nhận, kết quả sẽ là `OriginTooFar` kèm gợi ý chọn lại.
- Phương án có điểm chuyển tuyến tại cùng `StationId`: hiển thị `"Chuyển tuyến tại {trạm}"`, không hiện số mét đi bộ 0.
- Bàn phím hệ thống che nút `Tìm`: ô nhập tự thu khi bắt đầu tìm; kiểm trên màn 5–6 inch.
- Chữ lớn (font scale 1.3): thẻ phương án không bị cắt số tuyến; kiểm với TalkBack cơ bản.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Compose UI test với `createAndroidComposeRule` + fake provider): luồng chính chọn trạm → hiện 3 phương án; 5 nhánh lỗi; đổi xếp hạng; đảo điểm; chip Nhà → Nơi làm việc.
- Trực quan: chạy các cặp thật trong khu Bến Thành → Suối Tiên và một cặp cần chuyển tuyến; đối chiếu đường vẽ với bản đồ OSM; quay video cho hồ sơ `TASK-13`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `RouteSearchScreen`, `PlanDetailSheet` và chế độ chọn điểm bằng ghim tâm bản đồ.
- **Dữ liệu hiển thị**:
  - Ô điểm đi & điểm đến (tên + icon nguồn), bộ xếp hạng **2 lựa chọn** (`"Ưu tiên ít chuyển tuyến"` / `"Ưu tiên nhanh"` — không bao giờ dùng từ `"nhanh nhất"`).
  - Tối đa 3 thẻ **Phương án**: `"≈ {n} phút (ước tính)"`, số **Lần chuyển tuyến**, tổng mét đi bộ, giá vé 3 nhánh.
  - `PlanDetailSheet` & Bản đồ: từng **Chặng** đi bộ (`"Đi bộ {m} m · ≈ {s} giây"`, nét đứt màu `tertiary`) và xe buýt (số tuyến, trạm lên/xuống, số trạm, tên chiều thật, nét liền màu `primary`; đoạn thiếu hình dạng vẽ **Đoạn minh hoạ** nét đứt `outlineVariant` + chú thích).
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `OutlinedTextField`, `IconButton` / `TextButton` (`Đảo điểm`, `Huỷ`), `Button` (`"Tìm"` — **1 Primary CTA duy nhất** trên màn tìm đường; ở chế độ ghim bản đồ là nút `"Xác nhận"`), `SingleChoiceSegmentedButtonRow` + `SegmentedButton`, `Card` (thẻ đang chọn dùng `secondaryContainer` + viền `primary` `2.dp` + dấu kiểm), `ModalBottomSheet` (`Shapes.extraLarge`).
- **4 Trạng thái bắt buộc**:
  - `Loading` (`Resolving`): `LinearProgressIndicator` + nút `TextButton` `"Huỷ"`, khoá gửi trùng yêu cầu `Tìm`.
  - `Empty`: (a) `Idle` thiếu điểm → nút `"Tìm"` disabled; (b) `NoRoute` → `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."`
  - `Error`: Tách riêng 4 nhánh có nút khôi phục tương ứng — `LocationPermissionDenied` (+ `"Mở cài đặt"`), `OriginTooFar` / `DestinationTooFar` (+ `"Chọn lại"`), `WalkUnavailable` (+ `"Thử lại"`). Không bao giờ báo `"không có tuyến"` khi lỗi do thiếu đường đi bộ.
  - `Success` (`Ready(plans)`): Hiển thị tối đa 3 thẻ + vẽ phương án đang chọn lên bản đồ, đổi xếp hạng cập nhật tức thì không gọi lại planner, không cắt chữ ở `fontScale = 1.3f`.

---

*Nguồn chuẩn: `docs/tasks/TASK-10.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #43.*
