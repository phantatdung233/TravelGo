# [TASK-06] Địa điểm yêu thích và lộ trình quen thuộc một chạm

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-06`  
**GitHub Issue**: [#23](https://github.com/phantatdung233/TravelGo/issues/23)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/favorites-home-work`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ & Yêu Thích (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 12/12/2026`  
**Labels**: `favorites`, `database`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #19 (TASK-02), #20 (TASK-03)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Lưu **Địa điểm yêu thích** trên máy bằng Room, gắn **Nhãn dành riêng** ("Nhà", "Nơi làm việc") và nhãn tuỳ chỉnh, và hiện **Lộ trình quen thuộc** một chạm trên màn hình chính.
- Mỗi **Nhãn dành riêng** chỉ gắn cho **một** địa điểm tại một thời điểm: gán cho địa điểm khác thì **chuyển nhãn** kèm xác nhận, không nhân bản.
- Nhãn tuỳ chỉnh được phép trùng nhau.
- Không đồng bộ giữa thiết bị (PRD #15, FR-43, FR-51) — chỉ lưu cục bộ.
- Chip "Nhà → Nơi làm việc" / "Nơi làm việc → Nhà" chỉ hiện khi đủ cả hai nhãn; chạm chip mở thẳng luồng tìm đường với đúng hai điểm.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Room entity `FavoritePlace`**: `id`, `name`, `label` (nullable), `group` (nullable), `lat`, `lng`, `createdAt`.
  - `label` là chuỗi tự do nhưng so sánh với hai hằng `HOME_LABEL = "Nhà"` và `WORK_LABEL = "Nơi làm việc"` (không dùng enum để cho phép nhãn tuỳ chỉnh).
  - Index unique từng phần (`WHERE label = 'Nhà'`) **không** dùng; thay bằng `assignReservedLabel()` chạy trong transaction.
- **Seam `domain/FavoriteLabels`** (thuần Kotlin, test độc lập):
  ```
  assignReservedLabel(places, placeId, label) -> List<FavoritePlace>
  // Nếu label ∈ {Nhà, Nơi làm việc} và đã có địa điểm khác mang label đó
  // -> bỏ label khỏi địa điểm cũ, gán cho placeId (không tạo bản ghi mới)
  ```
- **Luồng lưu**: từ kết quả tìm kiếm / chi tiết trạm / chọn trên bản đồ → sheet "Lưu địa điểm" (tên mặc định = tên trạm/địa chỉ, sửa được) → chọn nhãn (không có / Nhà / Nơi làm việc / nhãn tuỳ chỉnh) → Lưu.
- **Màn danh sách yêu thích**: nhóm theo nhãn (Nhà, Nơi làm việc, rồi nhãn tuỳ chỉnh theo alphabet, cuối cùng "Khác"); thao tác đổi tên, đổi nhãn, chuyển nhóm, xoá (có xác nhận).
- **Xác nhận chuyển nhãn dành riêng**: dialog `"Nhãn 'Nhà' đang gắn cho <tên cũ>. Chuyển sang <tên mới>?"`, chỉ thực hiện khi bấm xác nhận.
- **Chip lộ trình quen thuộc** trên màn hình chính:
  - Cả hai nhãn đã gán: hiện 2 chip; chạm → `navController.navigate("routeSearch?from=<id>&to=<id>")`.
  - Thiếu 1 hoặc 2 nhãn: hiện dòng gợi ý `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."` + nút mở màn yêu thích.
  - Chip **không** điền vào ô tìm kiếm.
- **Picker địa điểm** (`PlacePicker`, dùng lại ở `TASK-10`): trả `PlacePoint(name, lat, lng, source)` cho một trong các nguồn: trạm, yêu thích, vị trí hiện tại, ghim bản đồ, địa chỉ (`TASK-11`).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Lưu **Địa điểm yêu thích** được từ kết quả tìm kiếm và từ chọn trên bản đồ.
- [ ] Địa điểm còn nguyên sau khi kill app và mở lại.
- [ ] Gán/xoá nhãn Nhà và Nơi làm việc; gán Nhà cho địa điểm thứ hai → có xác nhận, nhãn chuyển, địa điểm cũ mất nhãn, **không** sinh bản ghi mới.
- [ ] Tạo nhãn tuỳ chỉnh; nhiều địa điểm cùng một nhãn tuỳ chỉnh.
- [ ] Đổi tên, chuyển nhóm, xoá địa điểm đều hoạt động.
- [ ] Chip Nhà ↔ Nơi làm việc chỉ hiện khi đủ hai nhãn; thiếu thì có lời giải thích + nút mở màn yêu thích.
- [ ] Chạm chip mở thẳng luồng tìm đường với đúng hai điểm (không điền ô tìm kiếm).
- [ ] **Địa điểm yêu thích** chọn được làm điểm đi hoặc điểm đến qua `PlacePicker`.
- [ ] Unit test cho `domain/FavoriteLabels`: gán Nhà cho địa điểm thứ hai, gán cùng nhãn cho chính nó (no-op), nhãn tuỳ chỉnh trùng nhau, xoá địa điểm đang mang Nhà.

### Ca biên cần xử lý (Edge Cases):
- Tên địa điểm để trống → lưu bằng tên mặc định (tên trạm/địa chỉ), không chặn lưu.
- Xoá địa điểm đang mang nhãn "Nhà" → chip Nhà→Nơi làm việc ẩn ngay lập tức, không còn chặn khác.
- Hai địa điểm tuỳ chỉnh trùng tên và trùng nhãn → cho phép (khác với **Nhãn dành riêng**), hiện phân biệt bằng địa chỉ/toạ độ dưới tên.
- Nhập tay nhãn `"nhà"` chữ thường → chuẩn hoá về **Nhãn dành riêng** `"Nhà"` để không tạo nhãn tuỳ chỉnh giả mạo.
- Toạ độ nằm ngoài TP.HCM: cho lưu, nhưng `TASK-09` sẽ trả lỗi "quá xa trạm" khi tìm đường.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `domain/FavoriteLabels`): bảng ca cho luật **Nhãn dành riêng**; test Room DAO với `Room.inMemoryDatabaseBuilder` cho CRUD và tính bền vững.
- Trực quan: lưu 2 địa điểm, gán Nhà/Nơi làm việc, kiểm chip; gán Nhà cho địa điểm thứ ba → xác nhận chuyển; kill app, mở lại, chip vẫn đúng.

---

*Nguồn chuẩn: `docs/tasks/TASK-06.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #23.*
