# [TASK-11] Tìm địa chỉ bằng nút Tìm (Nominatim)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-11`  
**GitHub Issue**: [#44](https://github.com/phantatdung233/TravelGo/issues/44)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/place-search-nominatim`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `26/12/2026 – 29/12/2026`  
**Labels**: `enhancement`, `search`, `network`, `ui`, `m3`, `ready-for-agent`  
**Blocked by**: #50 (TASK-07), #43 (TASK-10A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Tìm **địa điểm theo tên/địa chỉ** qua Nominatim công cộng (**ADR-0006**), kết quả dùng được làm điểm đi hoặc điểm đến trong tìm đường.
- **Không gọi khi gõ**: chỉ gọi khi người dùng bấm nút `Tìm` (không autocomplete).
- Giới hạn **1 yêu cầu/giây cho cả app**, gửi định danh ứng dụng (`User-Agent`), lưu đệm kết quả, ghi công OpenStreetMap.
- Mất mạng → thông báo rõ "cần mạng để tìm địa chỉ", không treo, không nhầm với "không có kết quả".
- Nối vào mục "Tìm địa chỉ" đã đăng ký ở `TASK-07`, và trả kết quả về luồng chọn điểm của `TASK-10A`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Interface** (dùng chung khuôn với `TASK-08`):
  ```
  interface GeocodingProvider {
    suspend fun search(query: String, near: LatLng?): GeocodeResult
    // GeocodeResult = Ok(items) | Empty | Error(kind: Network | Server | Timeout)
  }
  ```
- **Adapter Nominatim**:
  - `GET https://nominatim.openstreetmap.org/search?q=<query>&format=jsonv2&limit=5&accept-language=vi&viewbox=<bbox TP.HCM>&bounded=0`.
  - Header `User-Agent: TravelGo/<versionName> (android; contact <email nhóm>)`, `Accept: application/json`.
  - Parse `display_name`, `lat`, `lon`, `type`; loại kết quả ngoài bbox TP.HCM mở rộng (25 km quanh trung tâm).
- **Rate limiter toàn cục**: `Mutex` + mốc thời gian lần gọi cuối; yêu cầu trong cùng 1 giây bị **hoãn** (không bỏ) tới mốc đủ 1 giây. Dùng chung cho mọi màn (không tạo limiter riêng theo ViewModel).
- **Cache kết quả**: DataStore/Room nhỏ khoá `(normalizedQuery, nearRound1km)` → danh sách kết quả + `retrievedAt`; TTL 7 ngày; hit thì không gọi mạng.
- **UI**: sheet "Tìm địa chỉ" mở từ mục cuối danh sách tìm kiếm `TASK-07`:
  - ô nhập + nút `Tìm` (chỉ gọi khi bấm; nút disabled khi chuỗi < 3 ký tự),
  - danh sách kết quả `display_name` rút gọn + dòng phụ là phần còn lại,
  - `"Không tìm thấy địa chỉ phù hợp"` khi `Empty`, `"Tìm địa chỉ cần kết nối mạng"` khi `Network`,
  - ghi chú nguồn `"Địa chỉ từ OpenStreetMap"` cạnh danh sách.
- **Chọn kết quả** → trả `PlacePoint(name, lat, lng, source = Address)` về màn đang chờ (tìm đường ở `TASK-10A` hoặc màn chính).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Gõ trong ô tìm không phát sinh request mạng nào.
- [ ] Bấm `Tìm` → có kết quả địa chỉ; chọn kết quả dùng được làm điểm đi/đến (kết quả tìm đường hiện đúng).
- [ ] Hai lần bấm `Tìm` cách nhau < 1 giây → yêu cầu thứ hai bị hoãn tới đủ 1 giây (kiểm bằng timestamp trong log/MockWebServer).
- [ ] Mọi request gửi kèm `User-Agent` định danh ứng dụng.
- [ ] Tìm lại cùng từ khoá → dùng cache, không có request mạng.
- [ ] Mất mạng → thông báo "cần mạng", không treo, không nhầm với "không có kết quả".
- [ ] Màn Giới thiệu + sheet tìm địa chỉ ghi công OpenStreetMap.
- [ ] Unit test adapter với `MockWebServer`: thành công, rỗng, 5xx, timeout, JSON hỏng, và limiter 1 req/giây.

### Ca biên cần xử lý (Edge Cases):
- Kết quả nằm ngoài TP.HCM (ví dụ "Hà Nội"): vẫn hiện nhưng có nhãn cảnh báo "Ngoài phạm vi dữ liệu tuyến" — tìm đường sẽ trả `OriginTooFar`.
- Chuỗi truy vấn chứa ký tự đặc biệt / tiếng Việt không dấu: gửi nguyên văn (Nominatim xử lý), không tự bỏ dấu để khớp đường có dấu.
- `limit=5` và không có kết quả trùng tên: giữ nguyên thứ tự Nominatim, không tự sắp lại theo khoảng cách khi `near = null`.
- Mất mạng giữa chừng sau khi đã có kết quả cũ: hiện kết quả cũ + banner "Đang dùng kết quả đã lưu" (không xoá danh sách).
- Rate limit 429 từ Nominatim: hiện `"Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây"`, không tự retry.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: `MockWebServer` cho 6 loại phản hồi; test limiter bằng clock giả; test cache hit/miss; test parser toạ độ và lọc bbox.
- Trực quan: tìm "Chợ Bến Thành", "Đại học Bách Khoa" ở `TASK-10A`, chọn làm điểm đến, đối chiếu kết quả tìm đường; tắt mạng thử nhánh `Network`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `PlaceSearchSheet` (mở từ hành động `"Tìm địa chỉ"` của `TASK-07` và luồng chọn điểm `TASK-10A`).
- **Dữ liệu hiển thị**: Ô nhập địa chỉ (tối thiểu 3 ký tự, không tự gọi mạng khi gõ), tối đa 5 kết quả Nominatim (tên rút gọn `titleMedium` + phần địa chỉ còn lại `bodyMedium`), nhãn cảnh báo `"Ngoài phạm vi dữ liệu tuyến"` nếu ngoài khu vực, dòng ghi công `"Địa chỉ từ OpenStreetMap"` (`labelSmall`).
- **Material 3 Primitives & CTA**: `ModalBottomSheet` (`Shapes.extraLarge`), `OutlinedTextField`, `Button` (`"Tìm"` — **1 Primary CTA duy nhất**, disabled khi `< 3` ký tự), `LinearProgressIndicator`, `LazyColumn`, `ListItem`.
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` `4.dp` trong lúc chờ limiter `1 req/giây` và phản hồi Nominatim.
  - `Empty`: (a) Chưa bấm `Tìm` → dòng nhắc `"Nhập địa chỉ rồi bấm Tìm (không tự động tìm khi gõ)."`; (b) `GeocodeResult.Empty` → `"Không tìm thấy địa chỉ phù hợp"`.
  - `Error`: `Network` → `"Tìm địa chỉ cần kết nối mạng"`; `429` / `Server` → `"Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây"` kèm nút `"Thử lại"` (nếu đã có kết quả lưu cũ thì giữ danh sách kèm banner `"Đang dùng kết quả đã lưu"`).
  - `Success`: Hiển thị danh sách kết quả rõ ràng, chạm 1 mục trả `PlacePoint` về màn gọi ngay lập tức.

---

## 6. Ngoài phạm vi (Out of Scope)
- Tuyệt đối không gợi ý tự động (autocomplete) khi người dùng đang gõ phím (`ADR-0006`).
- Không gọi dịch vụ định tuyến đi bộ ở màn này (việc tính đường đi bộ tới trạm diễn ra khi chạy `JourneyPlanner`).

---

*Nguồn chuẩn: `docs/tasks/TASK-11.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #44.*
