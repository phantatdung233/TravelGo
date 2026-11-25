# [TASK-13] Nghiệm thu: 20/20 cặp điểm, đo 3 giây, báo cáo dữ liệu

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-13`  
**GitHub Issue**: [#46](https://github.com/phantatdung233/TravelGo/issues/46)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/acceptance-qa`  
**Milestone**: Mốc 3: Tìm Đường & Nghiệm Thu (22/12 – 31/12)  
**Khung thời gian dự kiến**: `29/12/2026 – 31/12/2026` *(chốt trước hạn nộp `31/12/2026`)*  
**Labels**: `qa`, `docs`, `performance`, `m3`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04), #48 (TASK-05), #43 (TASK-10), #44 (TASK-11), #45 (TASK-12)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Chứng minh các tiêu chí nghiệm thu của PRD #25 (20 cặp điểm), FR-36 (thời gian ước tính nhất quán), FR-62 (hiệu năng) và FR-64 (báo cáo dữ liệu) bằng bằng chứng chạy tự động và số đo trên thiết bị thật.
- Bộ **Phạm vi nghiệm thu tìm đường**: 20 cặp điểm có đáp án viết tay độc lập — 12 đi thẳng, 6 một **Lần chuyển tuyến**, 2 không có đường — cộng 2 ca biên và 4 ca dịch vụ.
- Sinh `docs/data-report.md` 129 dòng và báo cáo hiệu năng; tổng duyệt demo các luồng chính.
- Tiêu chí đạt ca: app trả **ít nhất một Phương án** khớp đáp án viết tay **và** không trả phương án vi phạm (sai chiều, lộn thứ tự trạm, dùng trạm/tuyến không có trong dữ liệu, quá 1 **Lần chuyển tuyến**).

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Chọn 20 cặp bằng tay** (làm sớm, không chờ app): đọc `directions.json` của `TASK-02`, chọn cặp toạ độ ngoài đường (bán kính ≤ 800 m tới trạm) và ghi đáp án vào `docs/qa/acceptance-cases.md`:
  | # | Điểm đi | Điểm đến | Loại | Đáp án chấp nhận (tuyến/trạm lên/xuống, số chuyển tuyến) |
  |---|---|---|---|---|
  | 1..12 | | | Đi thẳng | |
  | 13..18 | | | 1 chuyển tuyến | |
  | 19..20 | | | Không có đường | (phải trả `NoRoute`) |
- **Fixture trong test**: `app/src/test/resources/acceptance/cases.json` (toạ độ + đáp án) đọc bằng test parameterized; `WalkRouteProvider` giả trả khoảng cách = chim bay × 1,25 để ổn định giữa các máy.
- **6 ca bổ sung**:
  - 2 ca biên: điểm đi ngoài 2 km mọi trạm (mong `OriginTooFar`), điểm đến ngoài 2 km (mong `DestinationTooFar`).
  - 4 ca dịch vụ: mất mạng + cache trống (`WalkUnavailable`), mất mạng + cache đủ (`Ready`), từ chối quyền vị trí (UI vẫn chọn điểm thủ công được), cập nhật dữ liệu sai sha (giữ bản cũ).
- **Kiểm bất biến của mỗi phương án trả về** (dùng chung cho cả 20 ca): mọi `directionId` tồn tại trong dữ liệu; `boardStationId` đứng trước `alightStationId` theo `StationOrder`; mọi `stationId` tồn tại; `transferCount ≤ 1`; không chặng nào thuộc **Tuyến đặc biệt**.
- **Đo hiệu năng** (`docs/qa/performance-report.md`):
  - Cấp unit: `measureTimeMillis` quanh `plan()` với fake provider, 50 lượt, ghi p50/p95; ngưỡng ≤ 3 giây.
  - Cấp thiết bị thật: script `connectedDebugAndroidTest` chạy 5 cặp, đo từ bấm `Tìm` tới trạng thái `Ready`, hai điều kiện cache **trống** (xoá cache trước) và cache **ấm**; ghi thiết bị, Android version, mạng (4G/Wi-Fi, nhà mạng), kích thước asset, p50/worst.
- **`docs/data-report.md`**: gọi `data/tools/validate.py --report`; cột RouteNo, số chiều, số lượt trạm, trạng thái cấu trúc (`OK`/`FAIL`), vận hành (`OK`/`Thiếu giãn cách`/`Thiếu giá vé`/`Giá vé mâu thuẫn`), hình dạng (`% đoạn có hình dạng`), cảnh báo; header ghi 3 **Lượt trạm suy ra**, 3 tuyến thiếu giãn cách (`62-4`, `DL02`, `Water Bus 01`), và cấu trúc 129/129.
- **Tổng duyệt demo**: chạy chuỗi 6 bước (mở app → tìm tuyến 60 → tìm trạm Bến Thành → tìm đường thẳng → tìm đường chuyển tuyến → lưu Nhà/Nơi làm việc và chip một chạm), bấm giờ, ghi lỗi/crash vào `docs/qa/demo-run.md`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Bộ 20 ca nằm trong test suite, chạy bằng `./gradlew :app:testDebugUnitTest`.
- [ ] **20/20** ca đạt theo tiêu chí ở mục 1; đáp án có trong `docs/qa/acceptance-cases.md`.
- [ ] 2 ca biên và 4 ca dịch vụ đạt.
- [ ] Đo trên thiết bị thật, tách cache trống và cache ấm; **cả hai ≤ 3 giây**; báo cáo ghi thiết bị, mạng, số đo.
- [ ] Đo cấp unit với walk-provider fake ≤ 3 giây.
- [ ] `docs/data-report.md` có 129 dòng, mỗi dòng nêu trạng thái cấu trúc / vận hành / hình dạng / cảnh báo; nêu rõ 3 **Lượt trạm suy ra**; cấu trúc 129/129.
- [ ] 3 tuyến thiếu **Giãn cách** (`62-4`, `DL02`, `Water Bus 01`) được ghi đúng trong báo cáo.
- [ ] Tài liệu giới hạn: dữ liệu cố định, không thời gian thực, không chọn giờ khởi hành, thời gian là ước tính, phụ thuộc mạng và dịch vụ ngoài.
- [ ] `docs/qa/demo-run.md` ghi kết quả demo, không có crash trên luồng chính.

### Ca biên cần xử lý (Edge Cases):
- Mạng chậm (throttle 3G) khi đo: ghi nhận riêng, không dùng để kết luận đạt/không đạt ngưỡng 3 giây; ngưỡng đo trên 4G/Wi-Fi.
- Walk-service demo server bị 429 khi chạy 20 ca trên thiết bị: chạy lại sau 60 giây; báo cáo phải ghi rõ điều kiện.
- Ca "không có đường" trả `WalkUnavailable` thay vì `NoRoute` (do mạng) → **fail** ca đó, xử lý lại dữ liệu/route chứ không nới tiêu chí.
- Đáp án viết tay hoá ra sai (chọn nhầm trạm): sửa đáp án và ghi rõ lý do trong `acceptance-cases.md`, không sửa app để khớp đáp án sai.
- Thiết bị đo khác thiết bị phát triển: ghi rõ model để so sánh; nếu chỉ máy ảo có sẵn, ghi rõ giới hạn trong báo cáo.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: `./gradlew :app:testDebugUnitTest` (20 ca + 6 ca bổ sung + test hiệu năng unit); `python3 data/tools/validate.py --report` để sinh/kiểm `data-report.md`; `./gradlew :app:connectedDebugAndroidTest` cho đo thiết bị thật.
- Trực quan: chạy `docs/qa/demo-run.md` hai lượt bấm giờ liên tiếp; quay video 1 lượt làm phương án dự phòng khi demo.

---

*Nguồn chuẩn: `docs/tasks/TASK-13.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #46.*
