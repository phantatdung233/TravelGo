# [TASK-04] Tra cứu tuyến: danh sách, tìm không dấu, chi tiết tuyến và hình dạng

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-04`  
**GitHub Issue**: [#47](https://github.com/phantatdung233/TravelGo/issues/47)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-lookup`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ & Yêu Thích (08/12 – 21/12)  
**Khung thời gian dự kiến**: `08/12/2026 – 12/12/2026`  
**Labels**: `route`, `search`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02), #41 (TASK-03)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Tab Tuyến liệt kê đủ 129 **Tuyến** sắp xếp tự nhiên, tìm theo số hiệu không dấu, và chi tiết tuyến gồm thông tin vận hành, giá vé, hình dạng trên bản đồ, danh sách trạm theo từng **Chiều tuyến** có dữ liệu.
- Sắp xếp tự nhiên phải cho: `D2 < D3 < D4 < DL01 < DL02` và `04 < 60-1 < 101`.
- Hình dạng tuyến dùng **Đoạn hình dạng** từ `TASK-02`; đoạn thiếu hoặc thuộc **Lượt trạm suy ra** vẽ **Đoạn minh hoạ** nét đứt xám + chú thích, có toggle tắt để xem riêng đường thật.
- Tiêu đề chiều tuyến dựng từ trạm đầu → trạm cuối thật (theo `GLOSSARY.md`), không dùng `OutBoundDescription`/`InBoundDescription`.
- Hàm sắp xếp tự nhiên và hàm chuẩn hoá tìm kiếm đặt trong `domain/` để `TASK-07` dùng lại.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Sắp xếp tự nhiên** (`naturalCompare`): tách `RouteNo` thành token chữ/số (`"60-1"` → `["60", "-", "1"]`), so số theo giá trị số, chữ theo thứ tự từ điển; không phụ thuộc locale hệ thống.
- **Chuẩn hoá tìm kiếm**: chữ thường → bỏ dấu tiếng Việt (`đ` → `d`) → gộp khoảng trắng → so khớp **tiền tố**; tối thiểu 2 ký tự.
- **Danh sách tuyến**: mỗi dòng hiện `RouteNo` (đậm) + tên tuyến; dòng phụ "điểm đầu → điểm cuối" của chiều đầu tiên. Có trạng thái rỗng "Không tìm thấy tuyến — thử số khác".
- **Chi tiết tuyến** gồm 3 khối:
  1. **Thông tin vận hành**: giờ hoạt động (chuỗi nguyên văn nếu không parse), **Giãn cách** (hiển thị `"12 – 18 phút"` hoặc chuỗi gốc), nhóm tuyến (Phổ thông/Đặc biệt).
  2. **Bản đồ hình dạng**: `TravelGoMap(mode = Full)` vẽ từng chiều bằng `TabRow` chọn chiều; đường theo thứ tự trạm; **Đoạn minh hoạ** nét đứt, xám, có chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"`; toggle "Hiện đoạn minh hoạ" mặc định bật.
  3. **Danh sách trạm theo chiều**: `LazyColumn` số thứ tự + tên trạm; nhãn `"* Bổ sung từ chiều ngược"` cho **Lượt trạm suy ra**; chạm mở chi tiết trạm (bản tạm, hoàn thiện ở `TASK-05`).
- **Giá vé** — ba nhánh hiển thị:
  - Bình thường: `"7.000đ"` (định dạng `#.##0` + `đ`).
  - `fareConflict`: giá trị gốc + nhãn cảnh báo `"Dữ liệu giá vé chưa thống nhất"` màu cảnh báo.
  - `fareMissing`: `"Chưa có dữ liệu giá vé"`.
  - Không bao giờ áp chính sách miễn phí thị trường của PRD.
- **Tuyến một chiều** (`DL01`, `DL02`): `TabRow` chỉ 1 tab, không có nút tạo chiều ngược.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Tab Tuyến hiển thị 129 **Tuyến** đúng thứ tự tự nhiên.
- [ ] Tìm `"60"` ra `60` + `60-1`…`60-7`; tìm `"62-4"`, `"D2"`, `"DL01"` đúng; 1 ký tự chưa gợi ý, từ 2 ký tự mới gợi ý.
- [ ] Tìm không dấu (`"ben thanh"`) khớp tên tuyến có dấu.
- [ ] Không có kết quả → thông báo rõ.
- [ ] Chi tiết tuyến hiện tên, điểm đầu/cuối, giờ hoạt động, **Giãn cách**, giá vé.
- [ ] `336` hiện giá trị kèm cảnh báo; `DL02` hiện "Chưa có dữ liệu giá vé"; `24`/`134`/`82` hiện số đã định dạng.
- [ ] Hình dạng tuyến vẽ đúng thứ tự trạm; đoạn thiếu `pathPoints` vẽ nét đứt + chú thích; toggle tắt hoạt động.
- [ ] Danh sách trạm theo từng chiều có dữ liệu; `DL01`/`DL02` chỉ một chiều.
- [ ] **Lượt trạm suy ra** có nhãn `"* Bổ sung từ chiều ngược"`.
- [ ] Chạm một trạm mở chi tiết trạm (bản tạm).
- [ ] Unit test cho `naturalCompare`, chuẩn hoá tìm kiếm, và parse **Giãn cách**/giờ hoạt động/giá vé.

### Ca biên cần xử lý (Edge Cases):
- `RouteNo` bắt đầu bằng số 0 (`"04"`, `"03"`): so sánh theo giá trị số nhưng **hiển thị** giữ nguyên chuỗi gốc có số 0.
- Mã có khoảng trắng (`"Water Bus 01"`): chuẩn hoá khi tìm nhưng tiêu đề giữ nguyên.
- Tuyến có 1 chiều và 1 trạm (nếu có): không crash khi dựng tiêu đề "A → A".
- Tuyến **Đặc biệt**: vẫn mở được chi tiết, nhưng hiện dòng ghi chú "Tuyến đặc biệt — không tham gia tìm đường".

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `domain/RouteSearch`): bảng ca cho `naturalCompare` (gồm 2 thứ tự chốt trong spec), khớp tiền tố không dấu, parse 3 trạng thái giá vé, parse giãn cách 2 dạng và chuỗi lạ.
- Trực quan: mở `62-4` (thiếu giãn cách), `336` (cảnh báo giá vé), `DL02` (một chiều + thiếu giá vé), `R8` (có **Lượt trạm suy ra**) và đối chiếu với `docs/data-report.md`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `RoutesScreen` (tab `Tuyến`) và màn con `RouteDetailScreen`.
- **Dữ liệu hiển thị**:
  - `RoutesScreen`: `RouteNo` (`titleMedium`), tên tuyến (`bodyLarge`), dòng phụ điểm đầu → điểm cuối (`bodyMedium`), nhãn `Tuyến đặc biệt — không tham gia tìm đường` cho 5 tuyến đặc biệt.
  - `RouteDetailScreen`: tên các **Chiều tuyến** dựng từ trạm đầu → trạm cuối thật (không dùng `"Chiều đi"` / `"Chiều về"`), giờ hoạt động, **Giãn cách**, giá vé 3 nhánh (`7.000đ` / `Chưa có dữ liệu giá vé` / giá gốc + cảnh báo `Dữ liệu giá vé chưa thống nhất`), bản đồ hình dạng tuyến + chú thích `Đoạn minh hoạ — chưa có hình dạng đường` + công tắc bật/tắt, danh sách trạm kèm nhãn `* Bổ sung từ chiều ngược`.
- **Material 3 Primitives & CTA**: `OutlinedTextField` / `SearchBar`, `LazyColumn`, `ListItem`, `TopAppBar`, `TabRow` + `Tab` (1 tab duy nhất nếu tuyến một chiều), `Switch`, `Card`, `HorizontalDivider`. **Primary CTA**: Không có (`0` `Button` filled).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` khi đang nạp danh sách hoặc chi tiết tuyến.
  - `Empty`: Khi từ khoá ≥ 2 ký tự không khớp tuyến nào → hiển thị `"Không tìm thấy tuyến — thử số khác"` kèm nút xoá nhanh từ khoá.
  - `Error`: Xử lý dữ liệu thiếu/mâu thuẫn ngay bằng huy hiệu ngữ nghĩa (`errorContainer` cho `fareConflict`, `outlineVariant` cho thiếu giãn cách / đoạn minh hoạ), không bao giờ hiển thị nhầm thành miễn phí hay ẩn tuyến.
  - `Success`: 129 tuyến sắp đúng thứ tự tự nhiên, `RouteDetailScreen` vẽ đúng đường thật/nét đứt, không vỡ dòng ở `fontScale = 1.3f`.

---

*Nguồn chuẩn: `docs/tasks/TASK-04.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #47.*
