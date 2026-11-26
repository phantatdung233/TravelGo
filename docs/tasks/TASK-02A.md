# [TASK-02A] Pipeline dữ liệu nền: chuẩn hoá 129 tuyến thành asset JSON và báo cáo kiểm định

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-02A`  
**GitHub Issue**: [#40](https://github.com/phantatdung233/TravelGo/issues/40)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/baseline-data-pipeline`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `24/11/2026 – 28/11/2026` (mở khoá dữ liệu cho toàn bộ các task sau)  
**Labels**: `enhancement`, `data`, `business-logic`, `docs`, `m1`, `ready-for-agent`  
**Blocked by**: #39 (TASK-01)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Chuyển **Bộ dữ liệu nền** từ 3 file gốc bất biến `data/raw/stations.xyz`, `routes.xyz`, `routeinfo.xyz` (4,8 MB) thành bộ file JSON đã chuẩn hoá + `manifest.json` đặt tại `app/src/main/assets/baseline/` và sinh báo cáo kiểm định `docs/data-report.md`.
- Schema chuẩn hoá 4 file:
  - `stops.json`: một bản ghi cho mỗi **Trạm** (`4.343` `StationId`), gồm tên, địa chỉ, toạ độ và khoá tìm kiếm không dấu.
  - `directions.json`: một bản ghi cho mỗi **Chiều tuyến** (`256` cặp `RouteId` + `StationDirection`), gồm `stopIds` theo thứ tự tăng `StationOrder`, danh sách **Đoạn hình dạng** cùng độ dài (phần tử đầu luôn rỗng), cờ `synthesized` và `synthesizedFrom` cho **Lượt trạm suy ra**.
  - `routes.json`: thông tin vận hành đã phân tích + danh sách `directionIds` + phân nhóm **Tuyến phổ thông** (`124`) / **Tuyến đặc biệt** (`5`).
  - `manifest.json`: `version` (semver, bắt đầu `1.0.0`), `releasedAt`, `sizeBytes`, `sha256` từng file và 4 con số đếm tổng; ngày thu thập nguồn chỉ ghi khi biết (không suy đoán).
- Bộ script Python ≥ 3.11 đặt ở `data/tools/` (`normalize.py` và `validate.py`, chạy độc lập ngoài Gradle, tái sử dụng ở `TASK-13B`).
- Bám sát `GLOSSARY.md`, `docs/adr/0004-du-lieu-nen-co-dinh.md`, `docs/adr/0007-bo-sung-tram-tu-chieu-nguoc.md`, `docs/data/gap-fills.md`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Gộp trạm**: `10.459` dòng nguồn → `4.343` **Trạm** duy nhất theo `StationId` (toạ độ ổn định 100%). Bỏ `StationCode` (rỗng toàn bộ) và `StationType` (`445` dòng null, ngữ nghĩa chưa xác định) — ghi rõ lý do trong `docs/data-report.md`.
- **Tên chiều tuyến**: dựng từ trạm đầu và trạm cuối thật của chiều (`"Bến Thành → Suối Tiên"`), **không** dùng `OutBoundDescription` / `InBoundDescription` của nguồn.
- **Đoạn hình dạng**: `pathPoints` (chuỗi `lng,lat` cách nhau bởi dấu cách) **thuộc trạm đích**; phần tử đầu của mỗi chiều rỗng. Đoạn thiếu để rỗng để tầng UI vẽ **Đoạn minh hoạ**.
- **Lượt trạm suy ra** (`ADR-0007` — danh sách chốt cứng theo `docs/data/gap-fills.md`, không tự động suy diễn):
  | RouteId | Chiều | Trạm bổ sung | StationId | Chiều đối chiếu |
  |---|---|---|---|---|
  | R8 | 0 | Chợ Thủ Đức | 535 | chiều 1 của R8 |
  | R57 | 0 | Công viên Lê Văn Tám | 43 | chiều 1 của R57 |
  | R130 | 1 | Ngã Tư 30/4 | 3678 | chiều 0 của R130 |
  Tổng lượt trạm sau bổ sung đạt đúng `10.462`.
- **Giá vé** (`NormalTicket`) — 3 trạng thái:
  - Bình thường: số nguyên VNĐ (chuẩn hoá các chuỗi kiểu `"15000 VNĐ"` → `15000` khi giá trị số không đổi, như tuyến `24`, `82`, `134`).
  - `fareConflict`: tuyến `336` giữ nguyên giá trị số `330000` kèm `rawText` `"330000 VND"`, **không** tự sửa giá trị.
  - `fareMissing`: tuyến `DL02` thiếu trường giá vé.
- **Giãn cách & Giờ hoạt động**:
  - Giãn cách: `"12 - 18"` → `(12, 18)`; `"60"` → `(60, 60)`; rỗng (`62-4`, `DL02`, `Water Bus 01`) → `null`.
  - Giờ hoạt động: `"05:15 - 19:30"` → cặp phút từ nửa đêm; chuỗi lạ giữ `rawText` để hiển thị nguyên văn.
- **Nhóm tuyến**: `Phổ thông` hoặc `Công nhân` → **Tuyến phổ thông** (`124` tuyến); `Water Bus 01`, `Tuyến Phà 01`, 2 tuyến du lịch, 1 buýt nhanh không trợ giá → **Tuyến đặc biệt** (`5` tuyến).
- **Kiểm định & Báo cáo (`data/tools/validate.py --report`)**: kiểm tra toạ độ hợp lệ khu vực TP.HCM, `StationOrder` tăng dần không trùng trong cùng chiều, mọi `stopId` tồn tại, đúng 4 con số đếm (`129 / 256 / 4.343 / 10.462`), không tự sinh chiều thứ hai cho `DL01`/`DL02`, sinh `docs/data-report.md` đủ 129 dòng; trả `exit code 1` nếu vi phạm.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `data/raw/` hoàn toàn bất biến (`git status --short data/raw` rỗng).
- [ ] Chạy `normalize.py` 2 lần liên tiếp cho kết quả asset và `sha256` giống hệt nhau (byte-for-byte deterministic).
- [ ] `python3 data/tools/validate.py` trả `exit code 0` và xác nhận đúng `129` Tuyến / `256` Chiều tuyến / `4.343` Trạm / `10.462` Lượt trạm.
- [ ] `DL01` và `DL02` chỉ có 1 **Chiều tuyến**; trạm `35` chỉ xuất hiện 1 lần trong `stops.json`.
- [ ] 3 **Lượt trạm suy ra** có `synthesized = true` và `synthesizedFrom` khớp bảng trên.
- [ ] Giá vé `24`/`82`/`134`, `336` (`fareConflict`), `DL02` (`fareMissing`) và nhóm `124` phổ thông / `5` đặc biệt đều chính xác.
- [ ] `docs/data-report.md` được sinh tự động đủ 129 dòng (RouteNo, cấu trúc, vận hành, `% đoạn có hình dạng`, cảnh báo) và nêu rõ 3 lượt trạm suy ra ở phần đầu.

### Ca biên cần xử lý (Edge Cases):
- Chiều tuyến có 2 lượt trạm liên tiếp trùng toạ độ (bến xe lớn): giữ nguyên cả hai vì nguồn đánh `StationOrder` khác nhau, không dedupe.
- `9` trạm có `Address` rỗng: giữ chuỗi rỗng `""`, không tự điền tên đường phỏng đoán.
- Đoạn `pathPoints` bắt đầu cách trạm trước `> 150 m`: giữ nguyên dữ liệu gốc và gắn cảnh báo trong `docs/data-report.md`, không tự cắt.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: test suite Python (`unittest` / `pytest`) cho hàm parse giá vé, giãn cách, giờ hoạt động, chuẩn hoá không dấu, chèn 3 lượt trạm suy ra và `validate.py` (gồm cả test cố ý làm hỏng dữ liệu để kiểm `exit code 1`); chạy lại 2 lần kiểm tra `diff` rỗng.

---

## 5. Ngoài phạm vi (Out of Scope)
- Chưa viết model Kotlin, `DataRepository` hay màn hình `"Phiên bản dữ liệu"` trong ứng dụng Android (thuộc `TASK-02B`).
- Chưa đóng gói zip hay tải lên Firebase Storage/Firestore (thuộc `TASK-12`).

---

*Nguồn chuẩn: `docs/tasks/TASK-02A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #40.*
