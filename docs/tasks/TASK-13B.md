# [TASK-13B] Nghiệm thu tổng thể: kiểm chứng 20/20 ca đầu–cuối, đo hiệu năng 3 giây và tổng duyệt demo

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-13B`  
**GitHub Issue**: [#46](https://github.com/phantatdung233/TravelGo/issues/46)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/acceptance-qa`  
**Milestone**: Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể (22/12 – 31/12)  
**Khung thời gian dự kiến**: `29/12/2026 – 31/12/2026` *(hoàn tất trước hạn nộp `31/12/2026`)*  
**Labels**: `enhancement`, `qa`, `docs`, `performance`, `m3`, `ready-for-agent`  
**Blocked by**: #56 (TASK-10B), #44 (TASK-11), #45 (TASK-12), #55 (TASK-13A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Kiểm chứng các tiêu chí nghiệm thu của đồ án (`PRD #25` đạt `20/20` cặp điểm, `FR-36` tính thời gian ước tính nhất quán, `FR-62` thời gian phản hồi `≤ 3 giây`, `FR-64` báo cáo kiểm định dữ liệu) bằng bộ test tự động kết hợp đo đạc trên thiết bị thật.
- Kiểm tra đủ 4 tình huống dịch vụ (mất mạng khi cache trống, mất mạng khi cache đã ấm, từ chối quyền vị trí, gói cập nhật sai `sha256`), xuất báo cáo hiệu năng `docs/qa/performance-report.md` và biên bản chạy thử demo `docs/qa/demo-run.md`.

## 2. Hướng dẫn triển khai
- Kiểm chứng `20/20` ca chính thức, `2` ca biên và `4` ca dịch vụ:
  - Chạy parameterized test trên `cases.json` (`TASK-13A`) kèm bộ kiểm tra bất biến cho mọi Phương án trả về: mọi `directionId` và `stationId` đều tồn tại; `boardStationId` đứng trước `alightStationId` theo `StationOrder`; `transferCount ≤ 1`; không có chặng nào dùng Tuyến đặc biệt.
  - Xác nhận 4 tình huống dịch vụ:
    1. Mất mạng khi cache trống → trả `WalkUnavailable`.
    2. Mất mạng khi cache đã có đủ các đoạn đi bộ → vẫn trả `Ready(plans)`.
    3. Từ chối quyền vị trí → giao diện vẫn cho chọn điểm thủ công và tìm đường được.
    4. Gói cập nhật Firebase sai `sha256` → từ chối gói lỗi và giữ nguyên bản dữ liệu đang dùng.
- Đo hiệu năng (`docs/qa/performance-report.md`):
  - Cấp unit test: đo `measureTimeMillis` quanh `JourneyPlanner.plan()` với walk-provider giả trên 50 lượt chạy liên tiếp, ghi lại `p50` và `p95` (`≤ 3 giây`).
  - Cấp thiết bị thật (`connectedDebugAndroidTest`): chạy 5 cặp điểm đại diện, đo từ lúc bấm `Tìm` tới khi lên trạng thái `Ready` ở cả hai điều kiện cache trống (xoá sạch cache trước lượt đo) và cache ấm; cả hai đều phải đạt `≤ 3 giây` trên mạng 4G/Wi-Fi. Báo cáo ghi rõ tên thiết bị, phiên bản Android, điều kiện mạng, dung lượng asset, `p50` và lượt chậm nhất.
- Đối chiếu báo cáo dữ liệu:
  - Chạy lại `python3 data/tools/validate.py --report` để xác nhận `docs/data-report.md` khớp với bộ asset cuối cùng (nêu rõ 3 Lượt trạm suy ra, 3 tuyến thiếu giãn cách `62-4` / `DL02` / `Water Bus 01` và đủ 129 dòng tuyến).
- Tổng duyệt kịch bản demo (`docs/qa/demo-run.md`):
  - Chạy liền một mạch 6 bước (mở ứng dụng → tra tuyến `60` → xem trạm Bến Thành → tìm đường đi thẳng → tìm đường 1 lần chuyển tuyến → lưu `Nhà` / `Nơi làm việc` và bấm chip một chạm), bấm giờ hai lượt liên tiếp và kiểm tra bố cục ở cả `fontScale = 1.0f` lẫn `1.3f`.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `./gradlew check :app:assembleDebug` chạy pass toàn bộ, vượt qua `20/20` ca chính thức, `2` ca biên và `4` ca dịch vụ.
- [ ] Kết quả đo ở cả cấp unit test lẫn thiết bị thật (cache trống và cache ấm) đều đạt `≤ 3 giây`, có bảng số liệu trong `docs/qa/performance-report.md`.
- [ ] `docs/data-report.md` đủ 129 tuyến và ghi rõ phạm vi dữ liệu nền cố định, không theo dõi xe thời gian thực, thời lượng là ước tính.
- [ ] `docs/qa/demo-run.md` ghi lại kết quả chạy thử kịch bản 6 bước không phát sinh lỗi.

### Ca biên
- Máy chủ đường đi bộ công cộng trả mã `429` khi đo dồn dập trên thiết bị thật: nghỉ 60 giây rồi đo lại và ghi chú rõ điều kiện vào báo cáo, không sửa logic ứng dụng để lách giới hạn.
- Ca `NoRoute` bị rơi sang `WalkUnavailable` do chập chờn mạng lúc đo: tính là lượt đo không hợp lệ và chạy lại khi mạng ổn định, không gộp chung hai trạng thái.
- Nếu phát hiện một ca trong `acceptance-cases.md` chọn nhầm mã trạm so với thực tế dữ liệu nền: ghi rõ lý do chỉnh sửa trong `acceptance-cases.md`, không sửa ngược thuật toán để chiều theo đáp án sai.

## 4. Kiểm thử
- Tự động: `./gradlew check` (unit tests, host UI tests, Android Lint, `:app:verifyDomainPurity`, `:app:verifyUiAntiSlop`), `python3 data/tools/validate.py --report` và `./gradlew :app:connectedDebugAndroidTest` trên thiết bị/máy ảo Android 12+.
- Trực quan: chạy kịch bản demo 6 bước hai lượt có bấm giờ và quay video màn hình dự phòng cho buổi bảo vệ đồ án.

## 5. Ngoài phạm vi
- Không thêm tính năng mới ngoài Spec `#17`; chỉ khắc phục lỗi phát sinh trong quá trình kiểm thử nghiệm thu.

---

*Nguồn chuẩn: `docs/tasks/TASK-13B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #46.*
