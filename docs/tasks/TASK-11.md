# [TASK-11] Tìm địa chỉ bằng nút Tìm (Nominatim)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-11`  
**GitHub Issue**: [#44](https://github.com/phantatdung233/TravelGo/issues/44)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/place-search-nominatim`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `26/12/2026 – 29/12/2026`  
**Labels**: `enhancement`, `search`, `network`, `ui`, `m3`, `ready-for-agent`  
**Blocked by**: #50 (TASK-07), #43 (TASK-10A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Tra cứu địa điểm theo tên hoặc địa chỉ qua dịch vụ Nominatim công cộng (`ADR-0006`) để người dùng chọn làm điểm đi hoặc điểm đến khi tìm đường.
- Chỉ gửi truy vấn mạng khi người dùng bấm nút `Tìm`, không tự gọi theo từng ký tự đang gõ.
- Áp dụng bộ giới hạn tần suất `1 yêu cầu/giây` dùng chung cho toàn ứng dụng, gắn header `User-Agent` định danh ứng dụng, lưu đệm kết quả đã tra và hiển thị ghi công OpenStreetMap.
- Khi mất mạng, báo rõ cần kết nối mạng để tìm địa chỉ, không treo giao diện và không báo nhầm thành không có kết quả.
- Nối vào dòng hành động `"Tìm địa chỉ"` đã đặt ở `TASK-07` và trả kết quả về luồng chọn điểm của `TASK-10A`.

## 2. Hướng dẫn triển khai
- Interface trong `domain/`:
  ```
  interface GeocodingProvider {
    suspend fun search(query: String, near: LatLng?): GeocodeResult
    // GeocodeResult = Ok(items) | Empty | Error(kind: Network | Server | Timeout)
  }
  ```
- Adapter Nominatim:
  - Gọi `GET https://nominatim.openstreetmap.org/search?q=<query>&format=jsonv2&limit=5&accept-language=vi&viewbox=<bbox TP.HCM>&bounded=0`.
  - Gửi header `User-Agent: TravelGo/<versionName> (android; contact <email nhóm>)` và `Accept: application/json`.
  - Đọc `display_name`, `lat`, `lon`, `type`; gắn cờ cảnh báo cho các điểm rơi ra ngoài khung toạ độ TP.HCM mở rộng (bán kính 25 km quanh trung tâm).
- Bộ giới hạn `1 yêu cầu/giây` toàn cục: dùng `Mutex` kèm mốc thời gian của lần gọi gần nhất; nếu có yêu cầu mới đến sớm hơn 1 giây thì tạm chờ tới đủ 1 giây rồi mới gửi đi (singleton dùng chung cho mọi màn hình, không tạo riêng theo từng `ViewModel`).
- Lưu đệm kết quả: lưu theo khoá `(normalizedQuery, nearRound1km)` vào Room hoặc DataStore kèm `retrievedAt` với thời hạn `7` ngày; nếu còn hạn thì trả ngay mà không gọi mạng.
- Giao diện sheet `"Tìm địa chỉ"`:
  - Ô nhập địa chỉ kèm nút `Tìm` (khoá nút khi chuỗi ngắn hơn `3` ký tự).
  - Danh sách tối đa `5` kết quả gồm tên rút gọn và phần địa chỉ phụ bên dưới.
  - Hiện `"Không tìm thấy địa chỉ phù hợp"` khi `Empty`, `"Tìm địa chỉ cần kết nối mạng"` khi lỗi `Network`.
  - Đặt dòng ghi chú `"Địa chỉ từ OpenStreetMap"` ngay dưới danh sách.
- Khi người dùng chạm chọn một dòng, trả `PlacePoint(name, lat, lng, source = Address)` về màn đang mở sheet.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Thao tác gõ chữ trong ô địa chỉ không sinh bất kỳ request mạng nào.
- [ ] Bấm nút `Tìm` trả về danh sách địa chỉ; chạm một mục đưa được toạ độ đó vào điểm đi hoặc điểm đến để tìm đường.
- [ ] Bấm `Tìm` hai lần cách nhau dưới 1 giây thì lượt thứ hai tự động đợi đủ 1 giây mới gửi request (kiểm chứng qua timestamp trên `MockWebServer`).
- [ ] Mọi request đều mang header `User-Agent` của ứng dụng.
- [ ] Tra lại cùng từ khoá trong hạn 7 ngày đọc thẳng từ bộ đệm, không gọi mạng.
- [ ] Khi tắt mạng, hiện thông báo cần kết nối mạng, tách biệt với trường hợp không có địa chỉ khớp.
- [ ] Cả màn Giới thiệu và sheet `"Tìm địa chỉ"` đều có dòng ghi công OpenStreetMap.
- [ ] Có unit test với `MockWebServer` cho 6 trường hợp: trả kết quả hợp lệ, rỗng, lỗi `5xx`, timeout, JSON hỏng và kiểm tra khoảng cách tối thiểu 1 giây giữa hai request.

### Ca biên
- Địa chỉ trả về nằm ngoài TP.HCM (ví dụ `"Hà Nội"`): vẫn hiển thị kèm nhãn `"Ngoài phạm vi dữ liệu tuyến"`; nếu chọn để tìm đường thì `TASK-09` sẽ trả `OriginTooFar` hoặc `DestinationTooFar`.
- Chuỗi nhập không dấu hoặc có ký tự số nhà/ngõ (`"268 ly thuong kiet"`): gửi nguyên chuỗi người dùng nhập cho Nominatim xử lý.
- Đang có danh sách kết quả cũ rồi bị rớt mạng ở lần bấm tiếp theo: giữ danh sách cũ kèm thông báo `"Đang dùng kết quả đã lưu"` hoặc báo lỗi mạng mà không làm mất ngữ cảnh đang nhập.
- Gặp mã `429` từ Nominatim: hiển thị `"Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây"`, không tự gửi lặp lại.

## 4. Kiểm thử
- Tự động: `MockWebServer` cho 6 dạng phản hồi HTTP; kiểm thử bộ giới hạn `1 req/giây` và thời hạn cache 7 ngày với `Clock` giả; kiểm thử phân tích toạ độ và kiểm tra khung TP.HCM.
- Trực quan: tìm `"Chợ Bến Thành"` và `"Đại học Bách Khoa"` từ màn tìm đường `TASK-10A`, chọn làm điểm đến để chạy thử hành trình; tắt Wi-Fi/4G để kiểm tra nhánh báo mất mạng.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `PlaceSearchSheet` (mở từ dòng `"Tìm địa chỉ"` của `TASK-07` và từ bộ chọn điểm ở `TASK-10A`).
- Dữ liệu hiển thị: ô nhập địa chỉ (từ 3 ký tự trở lên), tối đa 5 kết quả Nominatim (tên rút gọn `titleMedium`, phần địa chỉ còn lại `bodyMedium`), nhãn `"Ngoài phạm vi dữ liệu tuyến"` nếu ngoài vùng phục vụ và dòng `"Địa chỉ từ OpenStreetMap"` (`labelSmall`).
- Material 3 primitives & CTA: `ModalBottomSheet` (`Shapes.extraLarge`), `OutlinedTextField`, `Button` (`"Tìm"` làm Primary CTA, khoá khi `< 3` ký tự), `LinearProgressIndicator`, `LazyColumn`, `ListItem`.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` `4.dp` trong lúc chờ bộ giới hạn `1 req/giây` và phản hồi mạng.
  - `Empty`: (a) chưa bấm `Tìm` → hiện dòng nhắc `"Nhập địa chỉ rồi bấm Tìm (không tự động tìm khi gõ)."`; (b) `GeocodeResult.Empty` → `"Không tìm thấy địa chỉ phù hợp"`.
  - `Error`: lỗi `Network` → `"Tìm địa chỉ cần kết nối mạng"`; lỗi `429` hoặc `Server` → `"Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây"` kèm nút `"Thử lại"`.
  - `Success`: hiển thị danh sách địa chỉ, chạm một mục trả `PlacePoint` về màn gọi.

## 6. Ngoài phạm vi
- Không gợi ý tự động (autocomplete) theo từng ký tự khi đang gõ (`ADR-0006`).
- Không tính đường đi bộ ở màn này (đường đi bộ tới trạm do `JourneyPlanner` gọi khi tìm đường).

---

*Nguồn chuẩn: `docs/tasks/TASK-11.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #44.*
