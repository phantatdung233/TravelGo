# [TASK-13B] Nghiệm thu tổng thể: kiểm chứng 20/20 ca đầu–cuối, đo hiệu năng 3 giây và tổng duyệt demo

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-13B`  
**GitHub Issue**: [#46](https://github.com/phantatdung233/TravelGo/issues/46)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/acceptance-qa`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `29/12/2026 – 31/12/2026` *(chốt trước hạn nộp `31/12/2026`)*  
**Labels**: `enhancement`, `qa`, `docs`, `performance`, `m3`, `ready-for-agent`  
**Blocked by**: #56 (TASK-10B), #44 (TASK-11), #45 (TASK-12), #55 (TASK-13A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Chứng minh toàn bộ tiêu chí nghiệm thu của đồ án (`PRD #25` 20/20 cặp điểm, `FR-36` thời gian ước tính nhất quán, `FR-62` hiệu năng `≤ 3 giây`, `FR-64` báo cáo dữ liệu) bằng kiểm thử tự động và số đo thực nghiệm trên thiết bị thật.
- Hoàn thiện 4 ca dịch vụ (mất mạng khi cache trống, mất mạng khi cache ấm, từ chối quyền vị trí, gói cập nhật sai `sha256`), báo cáo hiệu năng `docs/qa/performance-report.md` và biên bản tổng duyệt demo `docs/qa/demo-run.md`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Kiểm chứng 20/20 ca + 2 ca biên + 4 ca dịch vụ**:
  - Chạy parameterized test trên `cases.json` (`TASK-13A`) kết hợp bộ kiểm bất biến chung cho mọi **Phương án** trả về: mọi `directionId` và `stationId` tồn tại; `boardStationId` đứng trước `alightStationId` theo `StationOrder`; `transferCount ≤ 1`; không có chặng nào thuộc **Tuyến đặc biệt**.
  - Kiểm đủ 4 ca dịch vụ:
    1. Mất mạng + cache trống → `WalkUnavailable`.
    2. Mất mạng + cache đã ấm → vẫn trả `Ready(plans)`.
    3. Từ chối quyền vị trí → UI vẫn cho chọn điểm thủ công và tìm đường thành công.
    4. Gói cập nhật Firebase sai `sha256` → giữ nguyên bản dữ liệu đang dùng.
- **Đo hiệu năng (`docs/qa/performance-report.md`)**:
  - Cấp unit: `measureTimeMillis` quanh `JourneyPlanner.plan()` với fake walk-provider trên 50 lượt chạy liên tiếp, ghi `p50`/`p95` (`≤ 3 giây`).
  - Cấp thiết bị thật (`connectedDebugAndroidTest`): chạy 5 cặp đại diện, đo từ lúc bấm `Tìm` tới trạng thái `Ready` ở hai điều kiện **cache trống** (xoá cache trước lượt đo) và **cache ấm**; cả hai đạt `≤ 3 giây` trên 4G/Wi-Fi. Ghi rõ model thiết bị, phiên bản Android, điều kiện mạng, kích thước asset, `p50` và `worst`.
- **Đối chiếu báo cáo dữ liệu & Giới hạn hệ thống**:
  - Chạy lại `python3 data/tools/validate.py --report` đảm bảo `docs/data-report.md` khớp tuyệt đối với asset cuối cùng (nêu rõ 3 **Lượt trạm suy ra**, 3 tuyến thiếu giãn cách `62-4`/`DL02`/`Water Bus 01`, cấu trúc `129/129`).
- **Tổng duyệt demo (`docs/qa/demo-run.md`)**:
  - Chạy liền mạch chuỗi 6 bước (mở app → tra tuyến `60` → tra trạm Bến Thành → tìm đường đi thẳng → tìm đường 1 lần chuyển tuyến → lưu Nhà/Nơi làm việc và bấm chip một chạm), bấm giờ hai lượt liên tiếp và kiểm tra ở cả `fontScale = 1.0f` và `1.3f`.

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `./gradlew check :app:assembleDebug` xanh toàn bộ, đạt **20/20** ca chính thức + `2` ca biên + `4` ca dịch vụ.
- [ ] Đo hiệu năng cấp unit và trên thiết bị thật (cả cache trống và cache ấm) đều đạt `≤ 3 giây`, có số liệu lưu trong `docs/qa/performance-report.md`.
- [ ] `docs/data-report.md` đủ 129 dòng và nêu rõ giới hạn dữ liệu nền cố định, không thời gian thực, thời gian là ước tính.
- [ ] `docs/qa/demo-run.md` ghi nhận kịch bản demo 6 bước chạy trơn tru không crash.

### Ca biên cần xử lý (Edge Cases):
- Dịch vụ đi bộ công cộng trả `429` khi đo liên tiếp trên thiết bị thật: nghỉ 60 giây rồi đo lại và ghi rõ điều kiện trong báo cáo, không sửa logic lách luật.
- Ca `NoRoute` nếu trả nhầm sang `WalkUnavailable` do rớt mạng lúc đo: tính là **không đạt**, phải đo lại khi mạng ổn định chứ không nới tiêu chí.
- Nếu phát hiện sai sót chọn nhầm trạm trong một ca của `acceptance-cases.md`: cập nhật minh bạch lý do trong `acceptance-cases.md`, tuyệt đối không bẻ thuật toán để khớp đáp án sai.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: `./gradlew check` (toàn bộ unit/host UI tests + lint + `:app:verifyDomainPurity` + `:app:verifyUiAntiSlop`), `python3 data/tools/validate.py --report` và `./gradlew :app:connectedDebugAndroidTest` trên thiết bị/máy ảo Android 12+.
- Trực quan: chạy kịch bản demo 6 bước hai lượt bấm giờ và ghi hình dự phòng cho buổi bảo vệ đồ án.

---

## 5. Ngoài phạm vi (Out of Scope)
- Không phát triển thêm tính năng mới ngoài phạm vi Spec `#17` (chỉ sửa lỗi nếu phát hiện trong quá trình nghiệm thu).

---

*Nguồn chuẩn: `docs/tasks/TASK-13B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #46.*
