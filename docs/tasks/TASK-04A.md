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

## 1. Bối cảnh & mục tiêu kỹ thuật
- Viết hai hàm dùng chung trong `domain/`:
  1. Sắp xếp tự nhiên (`naturalCompare` cho `RouteNo`) để `D2 < D3 < D4 < DL01 < DL02` và `04 < 60-1 < 101`, không phụ thuộc locale thiết bị.
  2. Chuẩn hoá chuỗi tìm kiếm không dấu (`TextNormalizer`: hạ chữ thường, bỏ dấu tiếng Việt, đổi `đ/Đ → d`, gộp khoảng trắng, khớp tiền tố từ `≥ 2` ký tự) để dùng lại cho tìm trạm (`TASK-05`) và tìm kiếm hợp nhất (`TASK-07`).
- Dựng `RoutesScreen` ở tab `Tuyến`: liệt kê đủ `129` Tuyến, lọc tức thời theo số hiệu và tên tuyến không dấu, chạm một tuyến mở route sang `RouteDetailScreen` (tạm trỏ tới màn giữ chỗ chi tiết tuyến, hoàn thiện ở `TASK-04B`).

## 2. Hướng dẫn triển khai
- Pha 1 (Logic & state ở `domain/` và `ui/routes/`):
  - `naturalCompare(a: String, b: String): Int`: tách `RouteNo` thành danh sách cụm chữ và cụm số (`"60-1"` → `["60", "-", "1"]`), so sánh cụm số theo giá trị nguyên (giữ nguyên chuỗi hiển thị gốc như `"04"`) và cụm chữ theo thứ tự từ điển.
  - `normalizeQuery(input: String): String`: bỏ dấu kết hợp Unicode, đổi `đ/Đ` thành `d` và gộp khoảng trắng thừa.
  - `RoutesViewModel`: đọc `BaselineData` từ `DataRepository`, lọc khi chuỗi chuẩn hoá có từ `2` ký tự trở lên (khớp tiền tố trên `RouteNo` hoặc từ trong tên tuyến/điểm đầu-cuối). Dưới `2` ký tự giữ nguyên danh sách `129` tuyến.
- Pha 2 (`RoutesScreen`):
  - Ô tìm kiếm có nút xoá nhanh.
  - Mỗi dòng hiển thị `RouteNo` (`titleMedium`), tên tuyến (`bodyLarge`), dòng phụ `"<trạm đầu> → <trạm cuối>"` của chiều đầu tiên (`bodyMedium`); tuyến thuộc nhóm Tuyến đặc biệt có thêm nhãn `"Tuyến đặc biệt — không tham gia tìm đường"`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Tab `Tuyến` hiển thị đủ `129` Tuyến theo đúng thứ tự tự nhiên (`D2 < D3 < D4 < DL01 < DL02` và `04 < 60-1 < 101`).
- [ ] Gõ `"60"` trả về `60` cùng `60-1`…`60-7`; gõ `"62-4"`, `"D2"`, `"DL01"` khớp đúng tuyến; gõ `"ben thanh"` khớp các tuyến có tên hoặc điểm đầu Bến Thành.
- [ ] Gõ `1` ký tự giữ danh sách đầy đủ; từ `2` ký tự trở lên mới lọc.
- [ ] Khi không khớp tuyến nào, hiển thị `"Không tìm thấy tuyến — thử số khác"` kèm nút xoá từ khoá.
- [ ] Năm Tuyến đặc biệt đều có nhãn `"Tuyến đặc biệt — không tham gia tìm đường"`.
- [ ] Có unit test cho `naturalCompare` và `TextNormalizer` (`:app:verifyDomainPurity` chạy pass).

### Ca biên
- `RouteNo` có chữ số `0` ở đầu (`"03"`, `"04"`): so sánh theo giá trị số nhưng hiển thị giữ nguyên số `0`.
- Mã có khoảng trắng (`"Water Bus 01"`): chuẩn hoá khi đối chiếu tìm kiếm nhưng tiêu đề hiển thị nguyên văn.
- Chuỗi nhập toàn khoảng trắng: xử lý như chuỗi rỗng.

## 4. Kiểm thử
- Tự động (Pha 1, `domain/RouteSearch`): bảng ca kiểm thử cho `naturalCompare` và khớp tiền tố tiếng Việt có dấu, không dấu, chữ `đ`.
- Tự động (Pha 2, Compose UI test): kiểm tra hiển thị danh sách, lọc `"60"` và `"ben thanh"`, trạng thái rỗng và hiển thị ở `fontScale = 1.3f`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `RoutesScreen` (tab `Tuyến`).
- Dữ liệu hiển thị: `RouteNo` (`titleMedium`), tên tuyến (`bodyLarge`), điểm đầu → điểm cuối (`bodyMedium`), nhãn `"Tuyến đặc biệt — không tham gia tìm đường"` (`labelSmall`).
- Material 3 primitives & CTA: `Scaffold`, `OutlinedTextField` / `SearchBar` (kèm `IconButton` xoá), `LazyColumn`, `ListItem`, `HorizontalDivider`. Primary CTA: `0` nút `Button` filled.
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` khi đang nạp danh sách 129 tuyến.
  - `Empty`: khi từ khoá `≥ 2` ký tự không khớp tuyến nào, hiện `"Không tìm thấy tuyến — thử số khác"` kèm nút xoá từ khoá.
  - `Error`: khi không nạp được dữ liệu nền, hiện thông báo lỗi kèm nút `"Thử lại"`.
  - `Success`: hiển thị đủ 129 tuyến, gắn nhãn rõ cho tuyến đặc biệt, không tràn chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Chưa dựng nội dung chi tiết tuyến `RouteDetailScreen` và bản đồ hình dạng tuyến (`TASK-04B`).
- Chưa gộp tìm tuyến, trạm và yêu thích vào chung một ô (`TASK-07`).

---

*Nguồn chuẩn: `docs/tasks/TASK-04A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #47.*
