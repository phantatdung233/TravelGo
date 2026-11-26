# [TASK-13A] Bộ 20 ca nghiệm thu tìm đường độc lập (oracle viết tay và fixture cases.json)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-13A`  
**GitHub Issue**: [#55](https://github.com/phantatdung233/TravelGo/issues/55)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/acceptance-oracle-cases`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `01/12/2026 – 14/12/2026` *(hoàn tất trước khi bắt đầu `TASK-09`)*  
**Labels**: `enhancement`, `qa`, `docs`, `routing`, `m2`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Xây dựng sớm **Phạm vi nghiệm thu tìm đường** độc lập ngay sau khi có bộ dữ liệu chuẩn hoá `TASK-02A` để làm thước đo chuẩn (oracle) cho vòng lặp `TDD` của thuật toán `JourneyPlanner` ở `TASK-09` và nghiệm thu cuối kỳ ở `TASK-13B`.
- Gồm **20 cặp điểm chính thức** (`12` đi thẳng, `6` một **Lần chuyển tuyến**, `2` không có đường trên mạng tuyến nền) + **2 ca biên ngoài bán kính 2 km**, tất cả được đối chiếu trực tiếp từ `stops.json`, `directions.json`, `routes.json` chứ không lấy kết quả do ứng dụng sinh ra.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Tài liệu đáp án (`docs/qa/acceptance-cases.md`)**:
  - Bảng đủ `20 + 2` ca: mã ca, tên/mô tả điểm đi & điểm đến, toạ độ `(lat, lng)` thực tế cách trạm ứng viên `≤ 800 m` (riêng 2 ca biên đặt cách mọi trạm `> 2.000 m`), loại ca (`DIRECT`, `ONE_TRANSFER`, `NO_ROUTE`, `ORIGIN_TOO_FAR`, `DESTINATION_TOO_FAR`), và tập đáp án chấp nhận được (danh sách `routeId`/`RouteNo`, `directionId`, `boardStationId`, `alightStationId`, `StationOrder` kiểm chứng `board < alight`).
  - Chỉ sử dụng các tuyến thuộc nhóm **Tuyến phổ thông** (`124` tuyến); không chọn đáp án đi qua `5` **Tuyến đặc biệt**.
  - Bao phủ cả trường hợp chuyển tuyến tại cùng một `StationId` và chuyển tuyến đi bộ sang trạm khác `≤ 200 m`.
- **Fixture kiểm thử tự động (`app/src/test/resources/acceptance/cases.json`)**:
  - Mã hoá toàn bộ `20 + 2` ca dưới dạng JSON có cấu trúc rõ ràng kèm bảng khoảng cách đi bộ giả lập ổn định (hoặc quy ước `chim bay × 1,25` khi nằm trong ngưỡng) để unit test ở `TASK-09` đọc trực tiếp.
- **Kiểm định tính hợp lệ của bộ đáp án**:
  - Viết unit test / script kiểm tra chính file `cases.json` đối chiếu với `app/src/main/assets/baseline/`: mọi `routeId` là tuyến phổ thông, mọi `directionId` và `stationId` tồn tại thật, và ở mọi chặng đáp án thì vị trí `boardStationId` luôn đứng trước `alightStationId` trên `directions.json`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `docs/qa/acceptance-cases.md` ghi đầy đủ `12` ca đi thẳng, `6` ca 1 lần chuyển tuyến, `2` ca `NoRoute` và `2` ca ngoài `2 km` kèm lập luận kiểm chứng từ dữ liệu nền.
- [ ] `app/src/test/resources/acceptance/cases.json` khớp 1–1 với tài liệu `acceptance-cases.md`.
- [ ] Test kiểm định dữ liệu fixture chạy xanh trong `./gradlew :app:testDebugUnitTest`, chứng minh 100% mã tuyến/chiều/trạm và thứ tự trạm lên < trạm xuống trong đáp án là hợp lệ trên asset thật.
- [ ] 2 ca `NoRoute` có điểm đi và điểm đến đều nằm gần trạm (`≤ 500 m`) nhưng thực sự không tồn tại hành trình hợp lệ `≤ 1` lần chuyển tuyến theo đúng chiều trên mạng tuyến nền (để không bị rơi nhầm sang `OriginTooFar`/`DestinationTooFar`).

### Ca biên cần xử lý (Edge Cases):
- Một cặp điểm ngoài thực tế có nhiều tuyến đi thẳng song song hợp lệ: liệt kê đầy đủ tập phương án chấp nhận được trong trường `acceptableRoutes` để test kiểm `"trả ít nhất một Phương án khớp đáp án và không có phương án vi phạm bất biến"`.
- Cặp chuyển tuyến khác trạm: kiểm tra khoảng cách chim bay × 1,25 giữa trạm xuống và trạm lên nằm an toàn dưới ngưỡng `200 m` (ví dụ `≤ 150 m`) để không bị nhạy cảm sai số dịch vụ đi bộ.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: JUnit test đọc `cases.json` + asset `baseline/` kiểm tra toàn bộ ràng buộc tồn tại khoá, thứ tự `StationOrder`, nhóm tuyến phổ thông và phân bố số lượng `12 / 6 / 2 / 2` ca.

---

## 5. Ngoài phạm vi (Out of Scope)
- Chưa cài đặt thuật toán `JourneyPlanner` (thuộc `TASK-09`).
- Chưa đo hiệu năng thiết bị thật và chưa chạy 4 ca lỗi dịch vụ trực tuyến / tổng duyệt demo (thuộc `TASK-13B`).

---

*Nguồn chuẩn: `docs/tasks/TASK-13A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #55.*
