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

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- **Đường đi bộ thực tế** lấy từ dịch vụ trực tuyến (OSRM demo server và/hoặc Valhalla — chốt sau spike) và **Cache đường đi bộ** lưu trên máy, chưa nối vào màn tìm đường.
- Một adapter sau interface duy nhất `WalkRouteProvider` trả hình dạng, khoảng cách mét, thời gian giây; phía sau có cache-aside.
- Cache: khoá toạ độ làm tròn 4 chữ số, chấp nhận lệch ≤ 8 m, TTL 30 ngày, lưu cả hình dạng, tên dịch vụ, thời điểm lấy.
- Bước **warm-cache** (gọi song song tối đa 10 cặp điểm ↔ trạm ứng viên) cũng nằm ở task này; `TASK-09` chỉ gọi lại.
- Verify bằng một màn debug nội bộ để demo độc lập trước khi có UI tìm đường.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Spike nhà cung cấp (≤ 1 ngày)**: gọi 5 cặp toạ độ TP.HCM trên OSRM demo và Valhalla, đo p50/p95 độ trễ trên 4G, kiểm điều khoản dùng công khai; chốt → **ADR-0009** (nhà cung cấp, lý do, độ trễ đo được khi cache trống).
- **Interface**:
  ```
  interface WalkRouteProvider {
    suspend fun route(from: LatLng, to: LatLng): WalkResult
    // WalkResult = Ok(geometry, distanceMeters, durationSeconds, source, retrievedAt)
    //            | Error(kind: Network | Server | NoRoute | Timeout)
  }
  ```
  Không trả `Ok` khi chưa có hình dạng thật — **không** thay bằng đường thẳng.
- **Room entity `WalkRouteCache`**: `fromLat4`, `fromLng4`, `toLat4`, `toLng4`, `geometry`, `distanceMeters`, `durationSeconds`, `service`, `retrievedAt`; index trên khoá 4 chữ số.
  - Truy vấn "gần nhất": tìm bản ghi cùng cặp khoá 4 chữ số; nếu không có, tìm bản ghi có khoảng cách hai đầu ≤ 8 m (haversine) và còn hạn, chọn bản ghi mới nhất.
  - TTL 30 ngày tính từ `retrievedAt`; hết hạn → coi như miss, **không** xoá ngay (dọn ở background).
- **Cache-aside**: `route()` → tra cache → hit thì trả `source = Cache`; miss thì gọi adapter → thành công thì ghi cache → trả `source = Network`; lỗi mạng mà cache cũ quá hạn → `Error`, không dùng số liệu hết hạn.
- **Warm-cache**:
  ```
  suspend fun warm(origin: LatLng, stops: List<LatLng>, limit: Int = 10): WarmReport
  // Chạy song song tối đa `limit` cặp; lưu mọi kết quả thành công;
  // cặp lỗi -> được liệt kê trong WarmReport.failed (không ném exception)
  ```
  Giới hạn concurrency = 10 để không đốt rate limit.
- **Màn debug** (`/debug/walk`, chỉ hiện ở build debug): chọn/nhập 2 toạ độ, bấm "Đo" → hiện đường trên bản đồ, khoảng cách, thời gian, `source` (Network/Cache), độ trễ ms; nút "Warm 10 cặp" để thử warm-cache.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Màn debug: chọn 2 toạ độ → hiện đường đi bộ, khoảng cách và thời gian từ dịch vụ.
- [ ] Gọi lại cùng cặp điểm → `source = Cache`, không có request mạng (kiểm bằng log/inspector).
- [ ] Một đầu mút lệch ≤ 8 m → vẫn dùng cache; lệch > 8 m → gọi dịch vụ mới.
- [ ] Mất mạng + cache còn hạn → trả từ cache; mất mạng + cache miss → trả lỗi, không bịa số.
- [ ] Cache cũ hơn 30 ngày bị coi là hết hạn.
- [ ] Warm-cache chạy song song tối đa 10 cặp, lưu mọi kết quả thành công, liệt kê cặp lỗi.
- [ ] `WalkRouteProvider` không bao giờ trả dữ liệu hình dạng rỗng ở trạng thái `Ok`.
- [ ] **ADR-0009** ghi nhà cung cấp, lý do, độ trễ cache trống.
- [ ] Unit test adapter với HTTP fake: 200 hợp lệ, không có đường, 5xx, timeout, JSON hỏng.
- [ ] Unit test cache (in-memory Room): hit trong 8 m, miss ngoài 8 m, hết hạn TTL 30 ngày.

### Ca biên cần xử lý (Edge Cases):
- Hai toạ độ cách nhau < 1 m: trả kết quả 0 m/0 giây tại chỗ, không gọi dịch vụ (tiết kiệm quota).
- Cùng trạm (khoảng cách 0) ở `TASK-09`: không được gọi `route()` — xử lý ở tầng cache `TASK-09`, task này chỉ đảm bảo hàm trả nhanh nếu bị gọi.
- Phản hồi dịch vụ trả 0 điểm hình dạng → coi là lỗi `NoRoute`.
- Hạn mức (429) từ demo server: trả `Error(Server)`, không retry vô hạn; ghi log để phát hiện sớm trước khi đo ở `TASK-13B`.
- Toạ độ trùng từng chữ số 4 nhưng thực tế cách > 8 m ở vùng cực (không có ở TP.HCM): chấp nhận sai số, ghi chú trong ADR.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: adapter với `MockWebServer` cho 5 loại phản hồi; cache test với `Room.inMemoryDatabaseBuilder` + `Clock` giả để test TTL; test warm-cache với fake provider đếm concurrency (<= 10) và tập kết quả.
- Trực quan: dùng màn debug ở khu vực Bến Thành để so đường đi bộ với Google Maps và ghi bảng p50/p95 cho ADR-0009.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Màn kiểm thử nội bộ `/debug/walk` (chỉ hiển thị ở bản `debug`).
- **Dữ liệu hiển thị**: Toạ độ đi/đến, đường đi bộ vẽ trên `TravelGoMap` (màu `tertiary`), khoảng cách (m), thời gian (giây), nguồn (`Network` / `Cache`), độ trễ (ms) và kết quả `WarmReport`.
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `OutlinedTextField`, `Card`, `Button` (`"Đo"` — **1 Primary CTA duy nhất**), `OutlinedButton` (`"Warm 10 cặp"`).
- **4 Trạng thái bắt buộc**: `Loading` (`LinearProgressIndicator` khi đang gọi mạng/warm), `Empty` (chưa nhập đủ toạ độ → khoá nút `"Đo"`), `Error` (hiển thị rõ loại `Network | Server | NoRoute | Timeout`), `Success` (vẽ đường + thông số đo).

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa tích hợp vào thuật toán Dijkstra `JourneyPlanner` (`TASK-09`) hay màn tìm đường người dùng cuối (`TASK-10A`).
- Không dẫn đường đi bộ từng ngã rẽ theo thời gian thực.

---

*Nguồn chuẩn: `docs/tasks/TASK-08.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #51.*
