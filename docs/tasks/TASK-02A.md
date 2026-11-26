# [TASK-02A] Pipeline dữ liệu nền: chuẩn hoá 129 tuyến thành asset JSON và báo cáo kiểm định

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-02A`  
**GitHub Issue**: [#40](https://github.com/phantatdung233/TravelGo/issues/40)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/baseline-data-pipeline`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `24/11/2026 – 28/11/2026` (mở khoá dữ liệu cho các task sau)  
**Labels**: `enhancement`, `data`, `business-logic`, `docs`, `m1`, `ready-for-agent`  
**Blocked by**: #39 (TASK-01)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Chuyển Bộ dữ liệu nền từ 3 tệp gốc `data/raw/stations.xyz`, `routes.xyz`, `routeinfo.xyz` (4,8 MB) thành bộ JSON chuẩn hoá kèm `manifest.json` tại `app/src/main/assets/baseline/` và xuất báo cáo kiểm định `docs/data-report.md`.
- Cấu trúc 4 tệp đầu ra:
  - `stops.json`: mỗi bản ghi ứng với một Trạm (`4.343` `StationId`), gồm tên, địa chỉ, toạ độ và khoá tìm kiếm không dấu.
  - `directions.json`: mỗi bản ghi ứng với một Chiều tuyến (`256` cặp `RouteId` + `StationDirection`), gồm `stopIds` theo thứ tự tăng `StationOrder`, danh sách Đoạn hình dạng cùng độ dài (phần tử đầu luôn rỗng), cờ `synthesized` và `synthesizedFrom` cho Lượt trạm suy ra.
  - `routes.json`: thông tin vận hành đã phân tích, danh sách `directionIds` và phân nhóm Tuyến phổ thông (`124`) / Tuyến đặc biệt (`5`).
  - `manifest.json`: `version` (semver, bắt đầu từ `1.0.0`), `releasedAt`, `sizeBytes`, `sha256` từng tệp và 4 con số đếm tổng; ngày thu thập nguồn chỉ ghi khi xác minh được, không suy đoán.
- Viết bộ công cụ Python ≥ 3.11 tại `data/tools/` (`normalize.py` và `validate.py`, chạy độc lập ngoài Gradle, dùng lại ở `TASK-13B`).
- Tuân theo `GLOSSARY.md`, `docs/adr/0004-du-lieu-nen-co-dinh.md`, `docs/adr/0007-bo-sung-tram-tu-chieu-nguoc.md` và `docs/data/gap-fills.md`.

## 2. Hướng dẫn triển khai
- Gộp trạm: từ `10.459` dòng nguồn gom về `4.343` Trạm duy nhất theo `StationId` (toạ độ trùng khớp ở mọi dòng). Bỏ `StationCode` (rỗng toàn bộ) và `StationType` (`445` dòng null, chưa rõ nghĩa), ghi rõ lý do trong `docs/data-report.md`.
- Tên chiều tuyến: ghép từ trạm đầu và trạm cuối thật của chiều (`"Bến Thành → Suối Tiên"`), không lấy `OutBoundDescription` hay `InBoundDescription` của dữ liệu gốc.
- Đoạn hình dạng: `pathPoints` (chuỗi `lng,lat` cách nhau bởi dấu cách) thuộc trạm đích; phần tử đầu của mỗi chiều để rỗng. Đoạn thiếu dữ liệu để rỗng để tầng UI vẽ Đoạn minh hoạ.
- Lượt trạm suy ra (`ADR-0007`, danh sách chốt sẵn trong `docs/data/gap-fills.md`, không tự động suy diễn):
  | RouteId | Chiều | Trạm bổ sung | StationId | Chiều đối chiếu |
  |---|---|---|---|---|
  | R8 | 0 | Chợ Thủ Đức | 535 | chiều 1 của R8 |
  | R57 | 0 | Công viên Lê Văn Tám | 43 | chiều 1 của R57 |
  | R130 | 1 | Ngã Tư 30/4 | 3678 | chiều 0 của R130 |
  Tổng số lượt trạm sau khi bổ sung là `10.462`.
- Giá vé (`NormalTicket`) gồm 3 trạng thái:
  - Bình thường: số nguyên VNĐ (chuẩn hoá chuỗi kiểu `"15000 VNĐ"` thành `15000` khi giá trị số giữ nguyên, như tuyến `24`, `82`, `134`).
  - `fareConflict`: tuyến `336` giữ nguyên số `330000` kèm `rawText` `"330000 VND"`, không tự sửa giá trị.
  - `fareMissing`: tuyến `DL02` không có trường giá vé.
- Giãn cách & giờ hoạt động:
  - Giãn cách: `"12 - 18"` → `(12, 18)`; `"60"` → `(60, 60)`; rỗng (`62-4`, `DL02`, `Water Bus 01`) → `null`.
  - Giờ hoạt động: `"05:15 - 19:30"` → cặp số phút tính từ nửa đêm; chuỗi khác chuẩn giữ trong `rawText` để hiển thị nguyên văn.
- Nhóm tuyến: `Phổ thông` hoặc `Công nhân` thuộc Tuyến phổ thông (`124` tuyến); `Water Bus 01`, `Tuyến Phà 01`, 2 tuyến du lịch và 1 tuyến buýt nhanh không trợ giá thuộc Tuyến đặc biệt (`5` tuyến).
- Kiểm định & báo cáo (`data/tools/validate.py --report`): kiểm tra toạ độ nằm trong khu vực TP.HCM mở rộng, `StationOrder` tăng dần không trùng trong cùng chiều, mọi `stopId` tồn tại, khớp 4 con số đếm (`129 / 256 / 4.343 / 10.462`), không tự sinh chiều thứ hai cho `DL01`/`DL02`, xuất `docs/data-report.md` đủ 129 dòng; trả `exit code 1` nếu sai lệch.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Thư mục `data/raw/` giữ nguyên không đổi (`git status --short data/raw` rỗng).
- [ ] Chạy `normalize.py` hai lần liên tiếp cho ra các tệp JSON và mã băm `sha256` trùng khít từng byte.
- [ ] `python3 data/tools/validate.py` trả `exit code 0` và khớp 4 con số `129` Tuyến / `256` Chiều tuyến / `4.343` Trạm / `10.462` Lượt trạm.
- [ ] `DL01` và `DL02` chỉ có 1 Chiều tuyến; trạm `35` chỉ xuất hiện 1 lần trong `stops.json`.
- [ ] Ba Lượt trạm suy ra có `synthesized = true` và `synthesizedFrom` khớp bảng trên.
- [ ] Giá vé của các tuyến `24`/`82`/`134`, `336` (`fareConflict`), `DL02` (`fareMissing`) cùng phân nhóm `124` phổ thông / `5` đặc biệt đều đúng.
- [ ] `docs/data-report.md` liệt kê đủ 129 tuyến (RouteNo, cấu trúc chiều, thông tin vận hành, tỷ lệ đoạn có hình dạng, cảnh báo) và nêu rõ 3 lượt trạm suy ra ở đầu báo cáo.

### Ca biên
- Chiều tuyến có 2 lượt trạm liên tiếp trùng toạ độ (bến xe lớn): giữ cả hai vì nguồn đánh `StationOrder` khác nhau, không gộp.
- `9` trạm có `Address` rỗng: giữ chuỗi rỗng `""`, không tự điền tên đường.
- Đoạn `pathPoints` bắt đầu cách trạm trước quá `150 m`: giữ nguyên dữ liệu gốc và gắn cảnh báo trong `docs/data-report.md`, không tự cắt.

## 4. Kiểm thử
- Tự động: bộ test Python (`unittest` hoặc `pytest`) cho hàm phân tích giá vé, giãn cách, giờ hoạt động, chuẩn hoá không dấu, chèn 3 lượt trạm suy ra và `validate.py` (kèm test cố ý làm sai dữ liệu để kiểm tra `exit code 1`); chạy `normalize.py` hai lần và kiểm tra `diff` rỗng.

## 5. Ngoài phạm vi
- Chưa viết model Kotlin, `DataRepository` hay màn hình `"Phiên bản dữ liệu"` trong ứng dụng Android (`TASK-02B`).
- Chưa đóng gói zip hay tải lên Firebase Storage/Firestore (`TASK-12`).

---

*Nguồn chuẩn: `docs/tasks/TASK-02A.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #40.*
