# [TASK-09] Thuật toán tìm đường: Dijkstra trạng thái, xếp hạng, dedupe

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-09`  
**GitHub Issue**: [#42](https://github.com/phantatdung233/TravelGo/issues/42)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/journey-planner`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `18/12/2026 – 23/12/2026` *(bắt đầu ngay khi xong `TASK-08` và `TASK-13A`; giao diện ở `TASK-10A`/`10B`)*  
**Labels**: `enhancement`, `routing`, `business-logic`, `performance`, `m3`, `ready-for-agent`  
**Blocked by**: #51 (TASK-08), #55 (TASK-13A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Cài đặt thuật toán tìm đường A→B thuần Kotlin (không phụ thuộc UI hay Android): chạy Dijkstra có trạng thái trên đồ thị trạm và chiều tuyến (`ADR-0001`), giới hạn tối đa `1` Lần chuyển tuyến, trả về tối đa `3` Phương án đã khử trùng và xếp hạng.
- Seam công khai của task này:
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
- Bám định nghĩa Phương án, Chặng, Thời gian ước tính, Thời gian chờ và Lần chuyển tuyến trong `GLOSSARY.md`.

## 2. Hướng dẫn triển khai
- Cấu trúc đồ thị: gồm các nút `(stationId, directionId)` và trạng thái đi bộ, nối bởi 5 loại cạnh:
  - Điểm đi → trạm lên đầu tiên: chi phí bằng thời gian đi bộ thực tế, chỉ nhận khi khoảng cách đi bộ `≤ 800 m`.
  - Lên tuyến tại trạm: cộng thêm Thời gian chờ của tuyến đó.
  - Giữa hai lượt trạm liên tiếp trên cùng một Chiều tuyến theo chiều tăng `StationOrder`: chi phí bằng thời gian xe chạy trên đoạn.
  - Xuống tuyến đang đi để lên tuyến khác: nếu cùng `StationId` thì chi phí đi bộ bằng `0` và không gọi `WalkRouteProvider`; nếu khác `StationId` thì phải có Đường đi bộ thực tế `≤ 200 m`.
  - Trạm xuống cuối → điểm đến: chỉ nhận khi Đường đi bộ thực tế `≤ 800 m`.
- Chỉ đưa `124` Tuyến phổ thông vào đồ thị; loại `5` Tuyến đặc biệt.
- Lọc trạm ứng viên hai đầu: lấy các Trạm trong bán kính `2.000 m` chim bay quanh điểm đi và điểm đến, sắp tăng dần rồi giữ tối đa `topStops = 10` trạm mỗi đầu. Nếu đầu đi không có trạm nào thì trả `OriginTooFar`, đầu đến không có thì trả `DestinationTooFar`.
- Làm ấm cache trước khi chạy Dijkstra: gọi `walk.warm(origin, originCandidates)` và `walk.warm(destination, destCandidates)`; cặp lỗi bị bỏ qua ở bước làm ấm nhưng nếu phương án cần đoạn đi bộ mà không lấy được thì trả `WalkUnavailable` (PRD 8.4.1).
- Tham số trong `PlanningConfig` (đặt hằng có tên rõ ràng để hiển thị lại ở màn Giới thiệu):
  - `speedKmh = 18.0`, `missingShapeFactor = 1.3`, `defaultWaitMinutes = 3`, `topStops = 10`, `maxTransferWalkMeters = 200`, `maxEndWalkMeters = 800`, `candidateRadiusMeters = 2000`, `transferPenaltyWalkDedupeMeters = 50`, `maxPlans = 3`.
  - Thời gian xe chạy = tổng `độDàiĐoạn / speedKmh`; độ dài đoạn lấy theo Đoạn hình dạng nếu có, nếu rỗng thì lấy `Khoảng cách chim bay × 1,3` và đánh cờ `estimated = true`.
  - Thời gian chờ = một nửa giá trị trung bình của Giãn cách (nếu tuyến thiếu giãn cách thì lấy `3` phút), cộng vào mỗi lần lên tuyến (kể cả tuyến thứ hai sau khi chuyển).
- Ràng buộc hành trình: không lặp lại cùng một Chiều tuyến hai lần trong một Phương án; cho phép lên hoặc xuống ở cả trạm đầu lẫn trạm cuối của chiều; tổng số Lần chuyển tuyến `≤ 1`.
- Khử trùng (dedupe): gom theo khoá `(danh sách trạm lên/xuống theo thứ tự, danh sách tuyến theo thứ tự)`, loại tiếp các phương án chỉ chênh dưới `50 m` tổng quãng đường đi bộ so với phương án tốt hơn, sau đó giữ tối đa `3` phương án.
- Hai chế độ xếp hạng (chỉ đổi hàm so sánh trên tập kết quả đã dựng, không chạy lại Dijkstra):
  - `FEWEST_TRANSFERS` (mặc định): ưu tiên ít Lần chuyển tuyến hơn, sau đó xét Thời gian ước tính.
  - `FASTEST` (`"Ưu tiên nhanh"`): sắp tăng dần theo Thời gian ước tính.
- Gắn thông tin giá vé của từng chặng từ dữ liệu `TASK-02B` (kèm trạng thái `fareConflict` / `fareMissing`).
- Cấu trúc `Plan`: danh sách Chặng (`Walk(from, to, geometry, meters, seconds)` hoặc `Ride(routeId, directionId, boardStationId, alightStationId, stopCount, geometry, estimated)`), `totalSeconds`, `transferCount`, `walkMeters`, `fare`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `JourneyPlanner` không import `android.*` và vượt qua `:app:verifyDomainPurity`.
- [ ] Vượt qua đủ `12` ca đi thẳng và `6` ca một Lần chuyển tuyến trong `cases.json` (`TASK-13A`) với đúng chiều tuyến và đúng thứ tự trạm (`board < alight`).
- [ ] Chuyển tuyến tại cùng một `StationId` được chấp nhận và không gọi `WalkRouteProvider`.
- [ ] Chuyển tuyến khác trạm: khoảng cách đi bộ `201 m` bị loại, `199 m` được nhận.
- [ ] Đi bộ đầu/cuối hành trình: `801 m` bị loại, `799 m` được nhận.
- [ ] Năm Tuyến đặc biệt không xuất hiện trong bất kỳ phương án nào.
- [ ] Khi thiếu Đường đi bộ thực tế bắt buộc do lỗi dịch vụ/mất mạng thì trả `WalkUnavailable`, phân biệt với `NoRoute` (có đường đi bộ nhưng không có tuyến phù hợp) và `OriginTooFar` / `DestinationTooFar` (ngoài bán kính `2 km`).
- [ ] Đổi giữa `FEWEST_TRANSFERS` và `FASTEST` sắp xếp lại đúng mà không gọi lại `plan()`.
- [ ] Khử trùng giữ tối đa `3` phương án và loại các phương án chỉ lệch dưới `50 m` đi bộ.
- [ ] Thời gian ước tính tính đúng công thức và có cộng Thời gian chờ cho lần lên tuyến thứ hai.
- [ ] Thời gian chạy `plan()` với `WalkRouteProvider` giả lập đạt `≤ 3 giây`.

### Ca biên
- Điểm đi và điểm đến rơi vào cùng một Trạm: trả `NoRoute` (hoặc trạng thái trùng điểm rõ ràng để tầng UI báo `"Điểm đi và điểm đến trùng nhau"`), không gây lỗi vòng lặp.
- Tuyến thiếu Giãn cách (`62-4`, `DL02`): lấy Thời gian chờ mặc định `3` phút và bật `estimated = true`.
- Đoạn thiếu `pathPoints`: tính bằng `chim bay × 1,3` và bật `estimated = true`.
- Chiều tuyến có hai Lượt trạm liên tiếp trùng `StationId` (trong bến xe): đi theo thứ tự tăng `StationOrder`, không sinh chu trình vô hạn.
- Một số cặp trong bước `warm()` bị lỗi mạng: vẫn chạy Dijkstra trên các cặp thành công; chỉ trả `WalkUnavailable` khi không còn đường đi hợp lệ nào hoàn chỉnh hoặc ứng viên cần xét bị thiếu dữ liệu đi bộ.

## 4. Kiểm thử
- Tự động (`JourneyPlanner` với fake `WalkRouteProvider` cố định): chạy bộ `20 + 2` ca của `TASK-13A`, các ca biên `199/201 m` và `799/801 m`, ca chuyển cùng trạm, ca loại Tuyến đặc biệt, 4 nhánh không ra phương án, khử trùng và đổi chế độ xếp hạng.
- Đo tốc độ: bọc `measureTimeMillis` quanh 50 lượt gọi `plan()` liên tiếp trên JVM, ghi lại `p50`/`p95` và cấu hình máy chạy test để đối chiếu ở `TASK-13B`.

## 5. Ngoài phạm vi
- Chỉ viết trong tầng `domain/` (không tạo `ViewModel` Android hay màn hình Compose).
- Giao diện nhập điểm và danh sách thẻ phương án thuộc `TASK-10A`; chi tiết từng chặng và vẽ đường lên bản đồ thuộc `TASK-10B`.
- Không xét hành trình từ `2` Lần chuyển tuyến trở lên và không chọn giờ khởi hành.

---

*Nguồn chuẩn: `docs/tasks/TASK-09.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #42.*
