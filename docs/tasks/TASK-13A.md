# [TASK-13A] Bộ 20 ca nghiệm thu tìm đường độc lập (oracle viết tay và fixture cases.json)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-13A`  
**GitHub Issue**: [#55](https://github.com/phantatdung233/TravelGo/issues/55)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/acceptance-oracle-cases`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `01/12/2026 – 14/12/2026` *(hoàn tất trước khi bắt đầu `TASK-09`)*  
**Labels**: `enhancement`, `qa`, `docs`, `routing`, `m2`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Xây dựng sớm Phạm vi nghiệm thu tìm đường ngay sau khi có dữ liệu chuẩn hoá `TASK-02A`, dùng làm bộ đáp án chuẩn (oracle) độc lập cho quá trình viết test của `JourneyPlanner` ở `TASK-09` và đợt nghiệm thu cuối kỳ ở `TASK-13B`.
- Bộ ca gồm `20` cặp điểm chính thức (`12` ca đi thẳng, `6` ca một Lần chuyển tuyến, `2` ca không có đường trên mạng tuyến nền) cộng thêm `2` ca biên nằm ngoài bán kính `2 km`. Toàn bộ đáp án được tra cứu và kiểm chứng trực tiếp trên `stops.json`, `directions.json`, `routes.json`, không lấy từ kết quả chạy thử của ứng dụng.

## 2. Hướng dẫn triển khai
- Tài liệu đáp án (`docs/qa/acceptance-cases.md`):
  - Lập bảng đủ `20 + 2` ca gồm: mã ca, tên/mô tả điểm đi và điểm đến, toạ độ `(lat, lng)` thực tế cách trạm ứng viên `≤ 800 m` (riêng 2 ca biên đặt cách mọi trạm `> 2.000 m`), phân loại (`DIRECT`, `ONE_TRANSFER`, `NO_ROUTE`, `ORIGIN_TOO_FAR`, `DESTINATION_TOO_FAR`) và tập đáp án hợp lệ (`routeId`/`RouteNo`, `directionId`, `boardStationId`, `alightStationId`, kèm `StationOrder` chứng minh `board < alight`).
  - Chỉ chọn đáp án trên `124` Tuyến phổ thông, không đi qua `5` Tuyến đặc biệt.
  - Trong `6` ca chuyển tuyến, có đủ cả trường hợp chuyển tại cùng một `StationId` và trường hợp đi bộ sang trạm khác trong ngưỡng `≤ 200 m`.
- Tệp dữ liệu kiểm thử (`app/src/test/resources/acceptance/cases.json`):
  - Biểu diễn toàn bộ `20 + 2` ca dưới dạng JSON có schema rõ ràng kèm bảng khoảng cách đi bộ giả lập cố định (hoặc quy tắc `chim bay × 1,25` trong ngưỡng) để unit test ở `TASK-09` nạp trực tiếp.
- Tự kiểm định bộ đáp án:
  - Viết JUnit test đối chiếu `cases.json` với `app/src/main/assets/baseline/`: xác nhận mọi `routeId` thuộc nhóm tuyến phổ thông, mọi `directionId` và `stationId` tồn tại thật, và ở từng chặng đáp án thì thứ tự `StationOrder` của trạm lên luôn nhỏ hơn trạm xuống trên `directions.json`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `docs/qa/acceptance-cases.md` mô tả đủ `12` ca đi thẳng, `6` ca 1 lần chuyển tuyến, `2` ca `NoRoute` và `2` ca ngoài `2 km` kèm căn cứ đối chiếu từ dữ liệu nền.
- [ ] `app/src/test/resources/acceptance/cases.json` khớp từng ca với `acceptance-cases.md`.
- [ ] Bài test kiểm định fixture chạy pass trong `./gradlew :app:testDebugUnitTest`, xác nhận mọi mã tuyến, chiều, trạm và điều kiện `board < alight` đều hợp lệ trên asset thật.
- [ ] Hai ca `NoRoute` có điểm đi và điểm đến đều nằm gần trạm (`≤ 500 m`) nhưng thực sự không có hành trình `≤ 1` lần chuyển tuyến theo đúng chiều trên mạng tuyến nền (tránh rơi nhầm vào `OriginTooFar` hoặc `DestinationTooFar`).

### Ca biên
- Một cặp điểm có nhiều tuyến đi thẳng song song cùng hợp lệ: liệt kê đầy đủ các phương án hợp lệ trong `acceptableRoutes` để bài test kiểm tra rằng kết quả trả về khớp ít nhất một đáp án đã xác minh và mọi phương án còn lại đều giữ đúng bất biến đồ thị.
- Cặp chuyển tuyến giữa hai trạm khác nhau: chọn cặp trạm có `chim bay × 1,25` nằm gọn dưới ngưỡng `200 m` (ví dụ `≤ 150 m`) để kết quả không bị chênh lệch giữa dịch vụ đi bộ giả lập và dịch vụ thật.

## 4. Kiểm thử
- Tự động: JUnit test đọc `cases.json` và thư mục `baseline/` để kiểm tra tồn tại khoá ngoại, thứ tự `StationOrder`, nhóm tuyến phổ thông và số lượng phân bố `12 / 6 / 2 / 2` ca.

## 5. Ngoài phạm vi
- Chưa viết thuật toán `JourneyPlanner` (`TASK-09`).
- Chưa đo hiệu năng trên thiết bị thật và chưa chạy 4 ca lỗi dịch vụ trực tuyến hay tổng duyệt demo (`TASK-13B`).

---

*Nguồn chuẩn: `docs/tasks/TASK-13A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #55.*
