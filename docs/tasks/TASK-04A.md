# [TASK-04A] Danh sách 129 tuyến, sắp xếp tự nhiên và chuẩn hoá tìm kiếm không dấu (RoutesScreen)

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-04A`  
**GitHub Issue**: [#47](https://github.com/phantatdung233/TravelGo/issues/47)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/routes-list-search`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 10/12/2026`  
**Labels**: `enhancement`, `route`, `search`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #52 (TASK-02B)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Xây dựng hai hàm dùng chung trong `domain/`:
  1. **Sắp xếp tự nhiên** (`naturalCompare` cho `RouteNo`) đảm bảo `D2 < D3 < D4 < DL01 < DL02` và `04 < 60-1 < 101` không phụ thuộc locale thiết bị.
  2. **Chuẩn hoá chuỗi tìm kiếm không dấu** (`TextNormalizer`: chữ thường → bỏ dấu tiếng Việt `đ→d` → gộp khoảng trắng → khớp tiền tố từ `≥ 2` ký tự) để tái sử dụng cho tìm trạm (`TASK-05`) và tìm kiếm hợp nhất (`TASK-07`).
- Dựng `RoutesScreen` ở tab `Tuyến`: liệt kê đủ `129` **Tuyến**, tìm kiếm tức thời theo số hiệu và tên tuyến không dấu, điều hướng sang `RouteDetailScreen` (ở task này dẫn vào màn giữ chỗ chi tiết tuyến, hoàn thiện ở `TASK-04B`).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — Logic & State (`domain/` & `ui/routes/`)**:
  - `naturalCompare(a: String, b: String): Int`: tách `RouteNo` thành chuỗi token chữ và số (`"60-1"` → `["60", "-", "1"]`), so sánh phần số theo giá trị nguyên (giữ nguyên chuỗi hiển thị gốc như `"04"`), phần chữ theo từ điển.
  - `normalizeQuery(input: String): String`: bỏ dấu Unicode kết hợp + đổi `đ/Đ → d`, gộp khoảng trắng thừa.
  - `RoutesViewModel`: nạp `BaselineData` từ `DataRepository`, lọc khi chuỗi chuẩn hoá `≥ 2` ký tự (khớp tiền tố trên `RouteNo` hoặc từ trong tên tuyến/điểm đầu–cuối). Dưới 2 ký tự hiển thị toàn bộ `129` tuyến.
- **Pha 2 — `RoutesScreen`**:
  - Ô tìm kiếm có nút xoá nhanh.
  - Mỗi dòng hiển thị `RouteNo` (`titleMedium`), tên tuyến (`bodyLarge`), dòng phụ `"<trạm đầu> → <trạm cuối>"` của chiều đầu tiên (`bodyMedium`); nếu thuộc nhóm **Tuyến đặc biệt** thì hiển thị nhãn `"Tuyến đặc biệt — không tham gia tìm đường"`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Tab `Tuyến` hiển thị đủ `129` **Tuyến** đúng thứ tự tự nhiên (`D2 < D3 < D4 < DL01 < DL02` và `04 < 60-1 < 101`).
- [ ] Gõ `"60"` ra `60` cùng `60-1`…`60-7`; gõ `"62-4"`, `"D2"`, `"DL01"` khớp chính xác; gõ `"ben thanh"` khớp các tuyến có tên/điểm đầu Bến Thành.
- [ ] Gõ `1` ký tự chưa lọc (giữ danh sách đầy đủ); từ `2` ký tự mới lọc.
- [ ] Không có kết quả → hiển thị `"Không tìm thấy tuyến — thử số khác"` kèm nút xoá từ khoá.
- [ ] `5` **Tuyến đặc biệt** hiển thị rõ nhãn `"Tuyến đặc biệt — không tham gia tìm đường"`.
- [ ] Unit test đầy đủ cho `naturalCompare` và `TextNormalizer` (`:app:verifyDomainPurity` xanh).

### Ca biên cần xử lý (Edge Cases):
- `RouteNo` có số `0` ở đầu (`"03"`, `"04"`): so sánh theo giá trị số nhưng hiển thị giữ nguyên số `0`.
- Mã có khoảng trắng (`"Water Bus 01"`): chuẩn hoá khi tìm nhưng tiêu đề hiển thị nguyên văn.
- Gõ toàn khoảng trắng: coi như chuỗi rỗng.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1 — `TDD` seam `domain/RouteSearch`): bảng ca cho `naturalCompare` và khớp tiền tố tiếng Việt có dấu / không dấu / chữ `đ`.
- Tự động (Pha 2 — Compose UI test): kiểm tra hiển thị danh sách, lọc `"60"` / `"ben thanh"`, trạng thái rỗng và `fontScale = 1.3f`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `RoutesScreen` (tab `Tuyến`).
- **Dữ liệu hiển thị**: `RouteNo` (`titleMedium`), tên tuyến (`bodyLarge`), điểm đầu → điểm cuối (`bodyMedium`), huy hiệu `Tuyến đặc biệt — không tham gia tìm đường` (`labelSmall`).
- **Material 3 Primitives & CTA**: `Scaffold`, `OutlinedTextField` / `SearchBar` (kèm `IconButton` xoá), `LazyColumn`, `ListItem`, `HorizontalDivider`. **Primary CTA**: Không có (`0` `Button` filled).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` mỏng khi đang nạp danh sách 129 tuyến.
  - `Empty`: Khi từ khoá `≥ 2` ký tự không khớp tuyến nào → `"Không tìm thấy tuyến — thử số khác"` + nút xoá từ khoá.
  - `Error`: Không nạp được dữ liệu nền → thông báo lỗi kèm nút `"Thử lại"`.
  - `Success`: Danh sách 129 tuyến cuộn mượt, phân biệt rõ tuyến đặc biệt, không tràn chữ ở `fontScale = 1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa dựng nội dung màn chi tiết tuyến `RouteDetailScreen` và bản đồ hình dạng tuyến (thuộc `TASK-04B`).
- Chưa gộp chung tìm trạm và yêu thích vào một ô (thuộc `TASK-07`).

---

*Nguồn chuẩn: `docs/tasks/TASK-04A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #47.*
