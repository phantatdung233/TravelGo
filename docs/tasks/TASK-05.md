# [TASK-05] Tra cứu trạm và trạm gần vị trí (500 m chim bay)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-05`  
**GitHub Issue**: [#48](https://github.com/phantatdung233/TravelGo/issues/48)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/station-lookup-nearby`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ & Yêu Thích (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 12/12/2026`  
**Labels**: `station`, `search`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02), #41 (TASK-03)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Tab Bản đồ có danh sách **Trạm** trong bán kính **Khoảng cách chim bay** (mặc định 500 m) quanh vị trí hiện tại, sắp tăng dần, marker khớp danh sách.
- Chi tiết trạm: tên, địa chỉ (ẩn nếu rỗng), và các **Tuyến** + **Chiều tuyến** đi qua.
- Ô tìm trạm khớp cả `StationName` và `Address`, không dấu, **gộp theo `StationId`**, từ 2 ký tự.
- Bán kính đổi được và lưu bằng DataStore, còn sau khi tắt mở app.
- Danh sách phải ghi rõ khoảng cách là chim bay, và nhắc rằng khi đưa trạm vào hành trình sẽ kiểm tra lại bằng **Đường đi bộ thực tế** (`TASK-09`/`TASK-10`).
- Hàm khoảng cách và lọc bán kính đặt trong `domain/` để `TASK-09` dùng lại.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Hàm `haversineMeters(a, b)`** thuần Kotlin, sai số < 1 m trên 500 m; **lọc bán kính** `<= radius` (biên tính là trong), sắp tăng dần, khi bằng khoảng cách thì sắp theo `StationId` để ổn định.
- **Danh sách trạm gần** (bottom sheet ở tab Bản đồ):
  - Dòng: tên trạm (đậm), số tuyến đi qua, `"Cách {m} m (chim bay)"`.
  - Header sheet: tên bán kính đang dùng + nút đổi bán kính (100/300/500/1000 m).
  - Footer ghi chú: `"Khoảng cách là chim bay; khi đưa vào hành trình, app sẽ kiểm tra lại bằng đường đi bộ thực tế."`
- **Marker**: cùng bộ trạm, cùng thứ tự ưu tiên; chạm marker → cuộn tới dòng tương ứng và ngược lại.
- **Chi tiết trạm**: tên, địa chỉ (nếu rỗng thì bỏ hẳn dòng), danh sách tuyến đi qua nhóm theo **Tuyến**, mỗi tuyến liệt kê các **Chiều tuyến** có trạm này kèm vị trí (lượt trạm thứ mấy / tổng). Chạm tuyến → chi tiết tuyến ở `TASK-04`.
- **Tìm trạm**: dùng lại chuẩn hoá của `TASK-04`; khớp tiền tố trên tên **hoặc** địa chỉ; gộp theo `StationId` để mỗi **Trạm** chỉ ra một kết quả.
- **DataStore**: khoá `searchRadiusMeters` (mặc định 500), đọc trước khi hiển thị danh sách, không nháy số liệu khi mở.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Danh sách trạm ≤ 500 m, sắp tăng dần; mỗi dòng ghi `"Cách {m} m (chim bay)"`.
- [ ] Marker trên bản đồ khớp đúng danh sách (cùng bộ, cùng thứ tự).
- [ ] Trạm `35` ("Bến xe buýt Sài Gòn") chỉ hiện **một** dòng dù có 46 **Lượt trạm**.
- [ ] Chi tiết trạm: tên, địa chỉ, các tuyến/chiều đi qua, vị trí lượt trạm — khớp `docs/data-report.md`.
- [ ] 9 trạm có `Address` rỗng không hiện dòng địa chỉ trống.
- [ ] Tìm theo tên và theo tên đường đều ra kết quả; từ 2 ký tự mới gợi ý.
- [ ] Đổi bán kính → danh sách cập nhật; bán kính giữ nguyên sau khi kill app.
- [ ] Có ghi chú chim bay ≠ đi bộ ở danh sách.
- [ ] Unit test: `haversineMeters`, lọc bán kính (gồm ca đúng bằng bán kính), gộp theo `StationId`, khớp không dấu trên tên và địa chỉ.

### Ca biên cần xử lý (Edge Cases):
- Chưa cấp quyền vị trí: danh sách trống + lời mời bật quyền; **không** dùng toạ độ mặc định TP.HCM để bịa kết quả "gần tôi".
- Hai trạm cùng tên nhưng khác `StationId` (trạm đối diện hai chiều đường): hiện **hai** dòng, không gộp theo tên.
- Bán kính rất lớn (1000 m) ở khu trung tâm: danh sách dài → giới hạn hiển thị cuộn trong sheet, không lag bản đồ (chỉ vẽ marker trong bán kính đang xem).
- Trạm có toạ độ trùng hoàn toàn với trạm khác (nhưng khác `StationId`): cả hai vẫn hiện, marker chồng nhau thì ưu tiên trạm gần hơn theo thứ tự sắp xếp.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `domain/NearbyStops`): haversine với 3 cặp toạ độ đã biết, bảng lọc biên 499/500/501 m, gộp theo `StationId` với trạm 35, khớp tiền tố trên địa chỉ (`"le loi"`).
- Trực quan: đứng ở Bến Thành (giả lập vị trí) → kiểm danh sách trạm và marker; đổi bán kính 100→1000 m; kill app mở lại xác nhận bán kính còn giữ.

---

*Nguồn chuẩn: `docs/tasks/TASK-05.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #48.*
