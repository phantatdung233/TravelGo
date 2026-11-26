# [TASK-06] Địa điểm yêu thích và lộ trình quen thuộc một chạm

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-06`  
**GitHub Issue**: [#49](https://github.com/phantatdung233/TravelGo/issues/49)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/favorites-home-work`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 12/12/2026`  
**Labels**: `enhancement`, `favorites`, `database`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #53 (TASK-03B)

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
- **Picker địa điểm** (`PlacePicker`, dùng lại ở `TASK-10A`): trả `PlacePoint(name, lat, lng, source)` cho một trong các nguồn: trạm, yêu thích, vị trí hiện tại, ghim bản đồ, địa chỉ (`TASK-11`).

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

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `FavoritesScreen`, sheet `"Lưu địa điểm"`, khối chip **Lộ trình quen thuộc** trên `HomeScreen` (kèm mục cố định `"Địa điểm yêu thích"` trong `MoreScreen` và nút quản lý cạnh hàng chip để luôn vào sửa/xoá được ngay cả khi đã gán đủ hai nhãn dành riêng).
- **Dữ liệu hiển thị**: Tên địa điểm (`titleMedium`), nhãn (`Nhà`, `Nơi làm việc`, hoặc nhãn tuỳ chỉnh), địa chỉ/toạ độ phụ (`bodyMedium`), 2 chip `Nhà → Nơi làm việc` và `Nơi làm việc → Nhà`.
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `LazyColumn`, `ListItem`, `AssistChip`, `FilterChip`, `ModalBottomSheet`, `OutlinedTextField`, `AlertDialog` (xác nhận chuyển nhãn dành riêng và xác nhận xoá). **Primary CTA**: Nút `Button` `"Lưu"` duy nhất trong sheet `"Lưu địa điểm"`; trên `FavoritesScreen` dùng hành động thêm trên `TopAppBar` hoặc `FilledTonalButton`.
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` khi đang đọc danh sách yêu thích từ Room.
  - `Empty`: `"Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại."` trên `FavoritesScreen`; trên `HomeScreen` khi thiếu ≥ 1 nhãn dành riêng thì hiện `"Gán Nhà và Nơi làm việc để dùng lộ trình quen thuộc."` + `TextButton` mở `FavoritesScreen`.
  - `Error`: Xung đột **Nhãn dành riêng** (`Nhà` / `Nơi làm việc` đã gắn cho địa điểm khác) → bật `AlertDialog` xác nhận chuyển nhãn rõ ràng; nút xoá địa điểm dùng màu `error`.
  - `Success`: Danh sách nhóm đúng thứ tự (`Nhà`, `Nơi làm việc`, nhãn tuỳ chỉnh A→Z, `Khác`) và cập nhật tức thì trên `HomeScreen` khi thay đổi.

---

## 6. Ngoài phạm vi (Out of Scope)
- Không đăng nhập và không đồng bộ địa điểm yêu thích giữa các thiết bị (`PRD #15`).
- Khi chạm chip `Nhà ↔ Nơi làm việc`, chỉ điều hướng truyền cặp toạ độ sang route `routeSearch?from=&to=`; phần chạy thuật toán và hiển thị phương án thuộc `TASK-10A`.

---

*Nguồn chuẩn: `docs/tasks/TASK-06.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #49.*
