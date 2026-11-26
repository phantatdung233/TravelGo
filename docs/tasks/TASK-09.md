# [TASK-09] Thuật toán tìm đường: Dijkstra trạng thái, xếp hạng, dedupe

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-09`  
**GitHub Issue**: [#42](https://github.com/phantatdung233/TravelGo/issues/42)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/journey-planner`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `18/12/2026 – 23/12/2026` *(chạy ngay khi xong `TASK-08` và có bộ ca `TASK-13A`; UI ở `TASK-10A`/`10B`)*  
**Labels**: `enhancement`, `routing`, `business-logic`, `performance`, `m3`, `ready-for-agent`  
**Blocked by**: #51 (TASK-08), #55 (TASK-13A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Thuật toán tìm đường A→B **thuần Kotlin, không UI**: Dijkstra trạng thái trên đồ thị trạm–chiều tuyến (**ADR-0001**), tối đa **1 Lần chuyển tuyến**, trả tối đa 3 **Phương án** đã dedupe và xếp hạng.
- Seam công khai duy nhất của task này:
  ```
  class JourneyPlanner(data: BaselineData, walk: WalkRouteProvider, config: PlanningConfig) {
      suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult
  }
  sealed interface PlanResult {
      data class Ready(val plans: List<Plan>) : PlanResult
      data object NoRoute : PlanResult
      data object OriginTooFar : PlanResult
      data object DestinationTooFar : PlanResult
      data object WalkUnavailable : PlanResult
  }
  ```
- Ràng buộc theo spec và `GLOSSARY.md` (định nghĩa **Phương án**, **Chặng**, **Thời gian ước tính**, **Thời gian chờ**, **Lần chuyển tuyến**).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Đồ thị**: nút `(stationId, directionId)` và nút `walking`. Cạnh:
  - điểm đi → trạm (chi phí = thời gian đi bộ thực tế, chỉ khi ≤ 800 m);
  - lên tuyến tại trạm (chi phí = **Thời gian chờ**);
  - giữa hai lượt trạm liên tiếp cùng **Chiều tuyến** theo `StationOrder` tăng (chi phí = thời gian trên xe);
  - xuống tuyến → lên tuyến khác: cùng `StationId` thì chi phí 0 và **không** gọi đi bộ; khác `StationId` thì phải có **Đường đi bộ thực tế** ≤ 200 m;
  - trạm cuối → điểm đến (≤ 800 m).
- **Chỉ Tuyến phổ thông** vào đồ thị (124 tuyến); **Tuyến đặc biệt** bị loại hoàn toàn.
- **Lọc ứng viên**: **Trạm** trong 2 km **chim bay** quanh điểm đi/đến, sắp tăng dần, cắt `topStops = 10`. Nếu phía nào không còn trạm → `OriginTooFar`/`DestinationTooFar`.
- **Warm-cache trước Dijkstra**: gọi `walk.warm(origin, candidates)` và `walk.warm(destination, candidates)`; cặp lỗi bị loại, không huỷ cả lượt.
- **Thời gian ước tính** (`PlanningConfig`, có tên hằng, hiển thị ở màn Giới thiệu):
  - `speedKmh = 18.0`, `missingShapeFactor = 1.3`, `defaultWaitMinutes = 3`, `topStops = 10`, `maxTransferWalkMeters = 200`, `maxEndWalkMeters = 800`, `candidateRadiusMeters = 2000`, `transferPenaltyWalkDedupeMeters = 50`, `maxPlans = 3`.
  - `t_trên_xe = Σ độDàiĐoạn / speedKmh`; độ dài đoạn = **Đoạn hình dạng** khi có, không có thì **Khoảng cách chim bay** × 1,3 + cờ `estimated = true`.
  - `Thời gian chờ` = trung bình **Giãn cách** / 2, thiếu thì 3 phút; cộng thêm mỗi lần lên tuyến (tuyến thứ hai cũng cộng).
- **Ràng buộc**: không dùng lại cùng một **Chiều tuyến** hai lần trong một **Phương án**; trạm đầu và trạm cuối của chiều được phép làm điểm lên/xuống; số **Lần chuyển tuyến** ≤ 1.
- **Không bao giờ trả `Ready`** khi thiếu một **Đường đi bộ thực tế** bắt buộc → `WalkUnavailable` (quy tắc PRD 8.4.1).
- **Dedupe**: khoá `(danh sách trạm lên/xuống theo thứ tự, danh sách tuyến theo thứ tự)`; sau dedupe loại phương án có tổng đi bộ chỉ khác phương án khác dưới 50 m; lấy tối đa 3.
- **Xếp hạng** (sắp trên kết quả đã dựng, không chạy lại Dijkstra):
  - `FEWEST_TRANSFERS`: ít **Lần chuyển tuyến** trước, rồi **Thời gian ước tính**.
  - `FASTEST` ("Ưu tiên nhanh"): chỉ theo **Thời gian ước tính**.
- **Giá vé** gắn vào mỗi phương án từ dữ liệu `TASK-02B` (kèm `fareConflict`/`fareMissing`) để UI hiển thị đúng.
- **Kết quả `Plan`**: danh sách **Chặng** (`Walk(from, to, geometry, meters, seconds)` | `Ride(routeId, directionId, boardStationId, alightStationId, stopCount, geometry, estimated)`), `totalSeconds`, `transferCount`, `walkMeters`, `fare`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Seam `JourneyPlanner` không phụ thuộc `android.*`; `verifyDomainPurity` vẫn xanh.
- [ ] 12 ca đi thẳng và 6 ca một **Lần chuyển tuyến** trả phương án đúng chiều, đúng thứ tự trạm, không dùng trạm/tuyến ngoài dữ liệu.
- [ ] Chuyển tuyến tại cùng một **Trạm** được chấp nhận **mà không gọi** `WalkRouteProvider`.
- [ ] Chuyển tuyến giữa hai trạm khác nhau: 201 m bị loại, 199 m được chấp nhận.
- [ ] Đi bộ đến trạm 801 m bị loại; 799 m được chấp nhận.
- [ ] **Tuyến đặc biệt** không bao giờ xuất hiện trong phương án.
- [ ] Một đoạn đi bộ bắt buộc lỗi → `WalkUnavailable`, không có phương án nào được trả.
- [ ] Điểm ngoài 2 km mọi trạm → `OriginTooFar`/`DestinationTooFar`.
- [ ] Không có tuyến đúng chiều → `NoRoute` (khác với `WalkUnavailable`).
- [ ] Xếp hạng: mặc định ít chuyển tuyến; `FASTEST` sắp theo thời gian; đổi chế độ không chạy lại planner.
- [ ] Dedupe đúng, tối đa 3 phương án, không có hai phương án chỉ khác < 50 m tổng đi bộ.
- [ ] **Thời gian ước tính** khớp công thức, có cộng **Thời gian chờ** cho tuyến thứ hai.
- [ ] Đo với walk-provider fake: `plan()` toàn lượt ≤ 3 giây.
- [ ] Unit test phủ toàn bộ tiêu chí trên, và toàn bộ 12+6 ca dùng danh sách trạm thật.

### Ca biên cần xử lý (Edge Cases):
- Điểm đi và điểm đến cùng một **Trạm** → trả 1 phương án đi bộ 0 m hoặc `NoRoute` (chọn `NoRoute` kèm thông điệp "Điểm đi và điểm đến trùng nhau"), không crash.
- Tuyến thiếu **Giãn cách** (`62-4`, `DL02`): **Thời gian chờ** dùng 3 phút, cờ `estimated = true` trên chặng.
- Đoạn thiếu hình dạng: dùng chim bay × 1,3 và đánh cờ ước tính hiển thị ở UI.
- Tuyến có nhiều **Lượt trạm** trùng `StationId` liên tiếp (bến xe): không được tạo vòng lặp vô hạn; mỗi cạnh vẫn theo thứ tự tăng `StationOrder`.
- `topStops` cắt mất trạm duy nhất có tuyến đi thẳng → chấp nhận (cấu hình được), ghi trong màn Giới thiệu.
- Warm-cache đến hạn giới hạn mạng (một phần cặp lỗi): vẫn chạy Dijkstra với các cặp còn lại; nếu kết quả phụ thuộc cặp lỗi → `WalkUnavailable`.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `JourneyPlanner`, fake `WalkRouteProvider` trả theo bảng toạ độ→kết quả cố định): 12 ca đi thẳng, 6 ca chuyển tuyến, ca biên 199/201 m và 799/801 m, ca cùng trạm không gọi đi bộ, ca **Tuyến đặc biệt**, 3 nhánh lỗi, dedupe, đổi xếp hạng, và đo thời gian `plan()` < 3 giây.
- Đo thời gian: `measureTimeMillis` quanh `plan()` trên 50 lần chạy liên tiếp, báo cáo p50/p95; ghi điều kiện máy (CPU, JVM) để so với `TASK-13B`.
- Trực quan: chạy tạm qua màn debug của `TASK-08` (in chuỗi phương án ra log) trước khi có UI ở `TASK-10A`.

---

## 5. Ngoài phạm vi (Out of Scope)
- Thuần 100% tầng `domain/` (không có `ViewModel` Android, không có giao diện Compose — được kiểm tra bởi `:app:verifyDomainPurity`).
- Giao diện chọn điểm/thẻ phương án thuộc `TASK-10A`; timeline chi tiết chặng & vẽ bản đồ thuộc `TASK-10B`.
- Không hỗ trợ quá `1` **Lần chuyển tuyến** và không chọn giờ khởi hành.

---

*Nguồn chuẩn: `docs/tasks/TASK-09.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #42.*
