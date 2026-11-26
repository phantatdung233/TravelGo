# [TASK-05] Tra cứu trạm và trạm gần vị trí (500 m chim bay)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-05`  
**GitHub Issue**: [#48](https://github.com/phantatdung233/TravelGo/issues/48)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/station-lookup-nearby`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `10/12/2026 – 13/12/2026`  
**Labels**: `enhancement`, `station`, `search`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04A), #41 (TASK-03A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Tab Bản đồ có danh sách **Trạm** trong bán kính **Khoảng cách chim bay** (mặc định 500 m) quanh vị trí hiện tại, sắp tăng dần, marker khớp danh sách.
- Chi tiết trạm: tên, địa chỉ (ẩn nếu rỗng), và các **Tuyến** + **Chiều tuyến** đi qua.
- Ô tìm trạm khớp cả `StationName` và `Address`, không dấu, **gộp theo `StationId`**, từ 2 ký tự.
- Bán kính đổi được và lưu bằng DataStore, còn sau khi tắt mở app.
- Danh sách phải ghi rõ khoảng cách là chim bay, và nhắc rằng khi đưa trạm vào hành trình sẽ kiểm tra lại bằng **Đường đi bộ thực tế** (`TASK-09`/`TASK-10A`).
- Hàm khoảng cách và lọc bán kính đặt trong `domain/` để `TASK-09` dùng lại.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Hàm `haversineMeters(a, b)`** thuần Kotlin, sai số < 1 m trên 500 m; **lọc bán kính** `<= radius` (biên tính là trong), sắp tăng dần, khi bằng khoảng cách thì sắp theo `StationId` để ổn định.
- **Danh sách trạm gần** (bottom sheet ở tab Bản đồ):
  - Dòng: tên trạm (đậm), số tuyến đi qua, `"Cách {m} m (chim bay)"`.
  - Header sheet: tên bán kính đang dùng + nút đổi bán kính (100/300/500/1000 m).
  - Footer ghi chú: `"Khoảng cách là chim bay; khi đưa vào hành trình, app sẽ kiểm tra lại bằng đường đi bộ thực tế."`
- **Marker**: cùng bộ trạm, cùng thứ tự ưu tiên; chạm marker → cuộn tới dòng tương ứng và ngược lại.
- **Chi tiết trạm**: tên, địa chỉ (nếu rỗng thì bỏ hẳn dòng), danh sách tuyến đi qua nhóm theo **Tuyến**, mỗi tuyến liệt kê các **Chiều tuyến** có trạm này kèm vị trí (lượt trạm thứ mấy / tổng). Chạm tuyến → chi tiết tuyến ở `TASK-04B`.
- **Tìm trạm**: dùng lại chuẩn hoá của `TASK-04A`; khớp tiền tố trên tên **hoặc** địa chỉ; gộp theo `StationId` để mỗi **Trạm** chỉ ra một kết quả.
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

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Sheet danh sách trạm gần trong `MapScreen` và màn con `StationDetailScreen`.
- **Dữ liệu hiển thị**:
  - Sheet trạm gần: tên **Trạm** (`titleMedium`), số tuyến đi qua, `"Cách {m} m (chim bay)"` (`bodyMedium`), bộ chọn bán kính `100 / 300 / 500 / 1000 m`, ghi chú cuối danh sách phân biệt khoảng cách chim bay với đường đi bộ thực tế.
  - `StationDetailScreen`: tên trạm, địa chỉ (ẩn hẳn dòng nếu rỗng), danh sách **Tuyến** và **Chiều tuyến** đi qua kèm thứ tự lượt trạm.
- **Material 3 Primitives & CTA**: `BottomSheetScaffold` / `ModalBottomSheet`, `FilterChip` + `DropdownMenu` (chọn bán kính), `OutlinedTextField` (tìm trạm), `LazyColumn`, `ListItem`, `TopAppBar`. **Primary CTA**: Không có ở trạng thái thường; trong nhánh thiếu quyền chỉ hiển thị 1 nút hành động khôi phục (`FilledTonalButton` `"Mở cài đặt"`).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` `4.dp` ở đầu sheet kèm dòng `"Đang xác định vị trí…"` khi chưa nhận được toạ độ.
  - `Empty`: Có vị trí nhưng không có trạm trong bán kính đang chọn → `"Không có trạm nào trong bán kính {r} m quanh bạn."` kèm nút đổi nhanh lên mức bán kính lớn hơn.
  - `Error`: Chưa cấp quyền vị trí → danh sách trống + thông báo mời bật quyền + nút `Mở cài đặt` (tuyệt đối không lấy toạ độ mặc định để giả kết quả gần tôi).
  - `Success`: Danh sách trạm (đã gộp theo `StationId`) và marker bản đồ đồng bộ 1–1, cuộn mượt kể cả ở bán kính `1000 m` và `fontScale = 1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Không gọi dịch vụ **Đường đi bộ thực tế** ở danh sách trạm gần (chỉ tính **Khoảng cách chim bay** và ghi chú rõ; đường đi bộ thuộc `TASK-08` và `TASK-09`).
- Chưa gộp vào ô tìm kiếm hợp nhất trên `HomeScreen` (thuộc `TASK-07`).

---

*Nguồn chuẩn: `docs/tasks/TASK-05.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #48.*
