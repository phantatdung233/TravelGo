# [TASK-08] Đường đi bộ thực tế và cache đường đi bộ

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-08`  
**GitHub Issue**: [#51](https://github.com/phantatdung233/TravelGo/issues/51)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/walking-route-cache`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 14/12/2026`  
**Labels**: `enhancement`, `walking`, `network`, `database`, `performance`, `m2`, `ready-for-agent`  
**Blocked by**: #41 (TASK-03A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Lấy Đường đi bộ thực tế từ dịch vụ trực tuyến (OSRM demo server hoặc Valhalla, chốt sau khi đo spike) và lưu Cache đường đi bộ trên thiết bị trước khi nối vào thuật toán tìm đường.
- Đóng gói sau một interface duy nhất `WalkRouteProvider` trả về chuỗi toạ độ hình dạng, khoảng cách (mét) và thời gian đi bộ (giây) theo cơ chế cache-aside.
- Cấu hình cache theo `ADR-0002`: khoá toạ độ làm tròn 4 chữ số thập phân, dùng lại khi điểm tra cứu lệch không quá 8 m, thời hạn 30 ngày, lưu kèm hình dạng, tên dịch vụ và thời điểm lấy.
- Cài đặt luôn hàm làm ấm cache (`warm-cache`, gọi song song tối đa 10 cặp điểm ↔ trạm ứng viên) để `TASK-09` gọi trực tiếp.
- Kèm một màn kiểm thử nội bộ ở bản `debug` để chạy thử và ghi số đo độc lập trước khi có màn tìm đường.

## 2. Hướng dẫn triển khai
- Đo spike chọn nhà cung cấp (tối đa 1 ngày): chạy thử 5 cặp toạ độ tại TP.HCM trên OSRM demo và Valhalla, đo độ trễ `p50`/`p95` trên 4G, đối chiếu điều khoản sử dụng công khai rồi ghi quyết định vào `ADR-0009`.
- Interface trong `domain/`:
  ```
  interface WalkRouteProvider {
    suspend fun route(from: LatLng, to: LatLng): WalkResult
    // WalkResult = Ok(geometry, distanceMeters, durationSeconds, source, retrievedAt)
    //            | Error(kind: Network | Server | NoRoute | Timeout)
  }
  ```
  Chỉ trả `Ok` khi có hình dạng đường thật, không lấy đoạn thẳng nối hai điểm thay thế.
- Room entity `WalkRouteCache`: `fromLat4`, `fromLng4`, `toLat4`, `toLng4`, `geometry`, `distanceMeters`, `durationSeconds`, `service`, `retrievedAt`, đánh chỉ mục trên bộ khoá 4 chữ số.
  - Tra cứu cache: tìm bản ghi trùng cặp khoá 4 chữ số hoặc có khoảng cách haversine ở cả hai đầu mút `≤ 8 m` và còn trong hạn 30 ngày; nếu có nhiều bản ghi đạt điều kiện thì lấy bản mới nhất.
  - Hết hạn 30 ngày tính từ `retrievedAt` thì coi là cache miss và dọn nền sau, không trả dữ liệu quá hạn khi mất mạng.
- Luồng cache-aside: `route()` kiểm tra cache trước, trúng thì trả `source = Cache`; trượt thì gọi dịch vụ mạng, nếu thành công thì ghi vào Room và trả `source = Network`; nếu lỗi mạng thì trả `Error`.
- Hàm làm ấm cache:
  ```
  suspend fun warm(origin: LatLng, stops: List<LatLng>, limit: Int = 10): WarmReport
  // Chạy song song tối đa `limit` cặp (mặc định 10 để tránh chạm giới hạn tần suất);
  // lưu các cặp thành công và gom các cặp thất bại vào WarmReport.failed, không ném ngoại lệ
  ```
- Màn kiểm thử nội bộ (`/debug/walk`, chỉ mở ở bản build `debug`): chọn hoặc nhập 2 toạ độ, bấm `"Đo"` để vẽ đường lên bản đồ kèm khoảng cách, thời gian, `source` (`Network` / `Cache`) và độ trễ (ms); có nút `"Warm 10 cặp"` để kiểm tra chạy song song.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Màn `/debug/walk` vẽ được đường đi bộ kèm khoảng cách và thời gian cho cặp toạ độ đã chọn.
- [ ] Gọi lại cùng cặp toạ độ nhận `source = Cache` và không phát sinh truy vấn mạng mới.
- [ ] Đầu mút dịch chuyển trong phạm vi `≤ 8 m` vẫn trúng cache; lệch quá `8 m` sẽ gọi lại dịch vụ.
- [ ] Khi tắt mạng: cặp còn hạn trong cache vẫn trả `Ok`, cặp chưa có trong cache trả `Error` mà không tự điền số giả.
- [ ] Bản ghi quá 30 ngày không còn được dùng lại.
- [ ] Hàm `warm()` giới hạn tối đa 10 yêu cầu đồng thời, lưu các cặp thành công và báo danh sách cặp lỗi trong `WarmReport`.
- [ ] Trạng thái `Ok` luôn có danh sách điểm hình dạng khác rỗng.
- [ ] `ADR-0009` ghi lại nhà cung cấp đã chọn, lý do và bảng độ trễ khi cache trống.
- [ ] Có unit test cho adapter mạng với `MockWebServer` (200 hợp lệ, không có đường, 5xx, timeout, JSON lỗi) và unit test cho Room cache (trúng trong 8 m, trượt ngoài 8 m, quá hạn 30 ngày).

### Ca biên
- Hai toạ độ cách nhau dưới `1 m`: trả ngay `0 m / 0 giây` tại chỗ mà không gọi mạng.
- Chuyển tuyến tại cùng một trạm ở `TASK-09`: tầng thuật toán không gọi `route()`, và nếu hàm này bị gọi với hai điểm trùng nhau thì vẫn trả nhanh không tốn request.
- Dịch vụ trả mảng hình dạng rỗng `[]`: quy về `Error(NoRoute)`.
- Gặp mã `429` từ máy chủ công cộng: trả `Error(Server)`, không tự thử lại liên tục và ghi log để theo dõi trước đợt đo `TASK-13B`.

## 4. Kiểm thử
- Tự động: kiểm thử adapter bằng `MockWebServer` với 5 dạng phản hồi; kiểm thử Room cache với `Room.inMemoryDatabaseBuilder` và `Clock` giả để tua thời hạn 30 ngày; kiểm thử `warm()` bằng provider giả có đếm số tác vụ chạy đồng thời (`≤ 10`).
- Trực quan: mở `/debug/walk` quanh khu vực Bến Thành, đối chiếu hình dạng đường đi bộ trên bản đồ và thu số liệu `p50`/`p95` đưa vào `ADR-0009`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: màn kiểm thử nội bộ `/debug/walk` (chỉ có trong bản `debug`).
- Dữ liệu hiển thị: toạ độ đầu/cuối, đường đi bộ vẽ trên `TravelGoMap` (nét đứt màu `tertiary`), khoảng cách (m), thời gian (giây), nguồn (`Network` / `Cache`), độ trễ (ms) và `WarmReport`.
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar`, `OutlinedTextField`, `Card`, `Button` (`"Đo"` làm Primary CTA), `OutlinedButton` (`"Warm 10 cặp"`).
- 4 trạng thái bắt buộc: `Loading` (`LinearProgressIndicator` khi đang gọi mạng hoặc làm ấm cache), `Empty` (khoá nút `"Đo"` khi chưa nhập đủ toạ độ), `Error` (hiển thị loại lỗi `Network | Server | NoRoute | Timeout`), `Success` (vẽ đường và hiện thông số đo).

## 6. Ngoài phạm vi
- Chưa ghép vào thuật toán `JourneyPlanner` (`TASK-09`) hay màn tìm đường người dùng cuối (`TASK-10A`).
- Không hỗ trợ dẫn đường đi bộ từng ngã rẽ theo thời gian thực.

---

*Nguồn chuẩn: `docs/tasks/TASK-08.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #51.*
