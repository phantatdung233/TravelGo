# [TASK-02] Dữ liệu nền: chuẩn hoá 129 tuyến thành asset và đọc được trong app

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-02`  
**GitHub Issue**: [#40](https://github.com/phantatdung233/TravelGo/issues/40)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/baseline-data-asset`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `24/11/2026 – 30/11/2026` (chặn 6 task khác — làm trước)  
**Labels**: `data`, `database`, `business-logic`, `m1`, `ready-for-agent`  
**Blocked by**: #39 (TASK-01)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Chuyển **Bộ dữ liệu nền** từ 3 file gốc bất biến `data/raw/stations.xyz`, `routes.xyz`, `routeinfo.xyz` (4,8 MB) thành 3 file asset đã chuẩn hoá + manifest, nhúng vào APK, đọc qua `DataRepository`.
- Schema 3 file theo spec:
  - `stops.json`: một bản ghi cho mỗi **Trạm** (4.343 `StationId`), gồm tên, địa chỉ, toạ độ, khoá tìm kiếm không dấu.
  - `directions.json`: một bản ghi cho mỗi **Chiều tuyến** (256 cặp `RouteId` + `StationDirection`), gồm `stopIds` theo thứ tự tăng `StationOrder`, danh sách **Đoạn hình dạng** cùng độ dài (phần tử đầu luôn rỗng), cờ `synthesized` cho **Lượt trạm suy ra**.
  - `routes.json`: thông tin vận hành đã parse + danh sách directionId + nhóm **Tuyến phổ thông** / **Tuyến đặc biệt**.
- Script chuẩn hoá đặt ở `data/tools/` (Python ≥ 3.11, chạy ngoài Gradle) và một tool kiểm tra hợp lệ dùng lại được ở `TASK-13`.
- Quyết định đã chốt: `GLOSSARY.md` (định nghĩa **Trạm**, **Lượt trạm**, **Đoạn hình dạng**, **Lượt trạm suy ra**), `docs/adr/0007-bo-sung-tram-tu-chieu-nguoc.md`, `docs/data/gap-fills.md`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Gộp trạm**: 10.459 dòng nguồn → 4.343 **Trạm** theo `StationId` (toạ độ 100% ổn định giữa các dòng). Bỏ `StationCode` (rỗng toàn bộ) và `StationType` (445 dòng null, ngữ nghĩa chưa xác định) — ghi lý do vào báo cáo.
- **Tên chiều tuyến**: dựng từ trạm đầu và trạm cuối thật của chiều (`"Bến Thành → Suối Tiên"`), **không** dùng `OutBoundDescription`/`InBoundDescription` của nguồn.
- **Đoạn hình dạng**: `pathPoints` (chuỗi `lng,lat` cách nhau bởi dấu cách, trung bình 8,1 điểm) **thuộc trạm đích**; phần tử đầu của mỗi chiều rỗng. 10.202 lượt trạm có pathPoints; phần còn lại để rỗng → **Đoạn minh hoạ**.
- **Lượt trạm suy ra** (ADR-0007 — chốt sẵn, không tự động suy diễn):
  | RouteId | Chiều | Trạm bổ sung | StationId | Chiều đối chiếu |
  |---|---|---|---|---|
  | R8 | 0 | Chợ Thủ Đức | 535 | chiều 1 của R8 |
  | R57 | 0 | Công viên Lê Văn Tám | 43 | chiều 1 của R57 |
  | R130 | 1 | Ngã Tư 30/4 | 3678 | chiều 0 của R130 |
  - Cờ `synthesized = true` + `synthesizedFrom` ghi mã chiều đối chiếu; **số thứ tự chèn** do script ghi cứng theo `docs/data/gap-fills.md`, không suy ra bằng công thức khoảng cách.
- **Giá vé** (`NormalTicket`): 3 trạng thái
  - Bình thường: số nguyên VNĐ (3 tuyến `24`, `134`, `82` có dạng `"15000 VNĐ"` → chuẩn hoá thành `15000` khi giá trị số không đổi).
  - `fareConflict`: tuyến `336` giữ nguyên `"330000 VND"` (330.000đ, gấp 14 lần mức thường) — **không** sửa giá trị.
  - `fareMissing`: tuyến `DL02` không có trường.
- **Giãn cách**: `"12 - 18"` (115 tuyến) → cặp `(12, 18)`; `"60"` → `(60, 60)`; rỗng (`62-4`, `DL02`, `Water Bus 01`) → `null` và app dùng **Thời gian chờ** mặc định 3 phút ở `TASK-09`.
- **Giờ hoạt động**: parse `"05:15 - 19:30"` thành `(minutesFromMidnight, minutesFromMidnight)`; chuỗi không parse được giữ `rawText` hiển thị nguyên văn.
- **Nhóm tuyến**: `Type` = `1` (Phổ thông) hoặc `Công nhân` → **Tuyến phổ thông** (124 tuyến); `Water Bus 01`, `Tuyến Phà 01`, 2 tuyến du lịch, 1 buýt nhanh không trợ giá → **Tuyến đặc biệt** (5 tuyến).
- **Manifest**: `version` (semver, bắt đầu `1.0.0`), `releasedAt`, `sizeBytes`, `sha256` của từng file; ngày thu thập nguồn gốc chỉ ghi khi biết (không suy đoán).
- **Tool kiểm tra** (`data/tools/validate.py`): toạ độ trong khoảng hợp lệ TP.HCM, `StationOrder` tăng dần và không trùng trong chiều, mọi `stopId` trỏ tới **Trạm** tồn tại, 4 con số đếm đúng, không trùng khoá — exit code 1 khi fail.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `data/raw/` không bị sửa (`git status --short data/raw` rỗng).
- [ ] Chạy script 2 lần → asset và sha256 giống hệt (byte-for-byte).
- [ ] `DataRepository` đọc asset nhúng, trả 129 **Tuyến** / 256 **Chiều tuyến** / 4.343 **Trạm** / 10.462 **Lượt trạm**, có unit test.
- [ ] `DL01` và `DL02` chỉ có một **Chiều tuyến**; không có chiều nào được tự sinh.
- [ ] 3 **Lượt trạm suy ra** có `synthesized = true` và `synthesizedFrom` đúng bảng trên.
- [ ] Giá vé: `24`/`134`/`82` ra số đúng; `336` có `fareConflict` và giữ `330000`; `DL02` có `fareMissing`.
- [ ] Giãn cách: `"12 - 18"` → `(12, 18)`, `"60"` → `(60, 60)`, rỗng → `null`; chuỗi lạ giữ `rawText`.
- [ ] Trạm `35` xuất hiện đúng một lần trong `stops.json` dù có 46 **Lượt trạm**.
- [ ] Nhóm tuyến: 124 **Tuyến phổ thông**, 5 **Tuyến đặc biệt**.
- [ ] Màn "Phiên bản dữ liệu" trong tab Thêm hiển thị version, ngày phát hành, kích thước và 4 con số đếm.
- [ ] `docs/data-report.md` sinh tự động 129 dòng (cột: RouteNo, cấu trúc, vận hành, hình dạng, cảnh báo).

### Ca biên cần xử lý (Edge Cases):
- Chiều tuyến có trạm đầu trùng toạ độ trạm thứ hai (bến xe lớn) → **không** dedupe, giữ nguyên cả hai **Lượt trạm** vì nguồn đánh số khác nhau.
- Trạm có `Address` rỗng (9 trạm) → giữ chuỗi rỗng, không thay bằng tên đường đoán.
- `pathPoints` bắt đầu xa trạm trước > 150 m (khoảng 0,2–0,9% số đoạn) → vẫn giữ như **Đoạn hình dạng** của nguồn, **không** tự cắt; đánh dấu cảnh báo trong `docs/data-report.md`.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (`TDD` seam `DataRepository`): unit test đọc asset thật (không fake) kiểm 4 con số, 3 **Lượt trạm suy ra**, chiều một-chieều của `DL01`/`DL02`, 3 trạng thái giá vé, parse giãn cách/giờ hoạt động, và nhóm tuyến.
- Tự động (script): `python3 data/tools/validate.py` phải exit 0; chạy lại chuẩn hoá 2 lần và `diff -r` phải rỗng.
- Trực quan: mở tab Thêm → Phiên bản dữ liệu, đối chiếu 4 con số với `docs/data-report.md`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Mục `"Phiên bản dữ liệu"` trong tab `Thêm` (`MoreScreen`).
- **Dữ liệu hiển thị**: `version` (semver), `releasedAt`, `sizeBytes`, và 4 con số đếm chuẩn (`129 Tuyến`, `256 Chiều tuyến`, `4.343 Trạm`, `10.462 Lượt trạm`), kèm ghi công `© OpenStreetMap contributors`.
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar` (màn con), `LazyColumn`, `Card` (`surfaceContainerLow`, `Shapes.large`), `ListItem`, `HorizontalDivider`. **Primary CTA**: Không có (`0` `Button` filled).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` mỏng ở đầu màn trong lúc đọc manifest/asset lần đầu.
  - `Empty`: Thông báo rõ nếu chưa có trường ngày thu thập nguồn (ẩn hoặc ghi `"Chưa rõ ngày thu thập gốc"`, không suy đoán).
  - `Error`: Thông báo đọc dữ liệu nền thất bại (nếu asset bị hỏng trong quá trình phát triển) kèm chi tiết kiểm tra.
  - `Success`: Hiển thị đầy đủ thông tin manifest và 4 con số đếm, không tràn chữ ở `fontScale = 1.3f`.

---

*Nguồn chuẩn: `docs/tasks/TASK-02.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #40.*
