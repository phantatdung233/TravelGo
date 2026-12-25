# Báo cáo hiệu năng và nghiệm thu tổng thể TravelGo MVP

Tài liệu này tổng hợp kết quả kiểm chứng **20/20 ca chính thức**, **2/2 ca biên**, **4/4 tình huống dịch vụ** và số liệu đo hiệu năng (`FR-36`, `FR-62 ≤ 3 giây`, `FR-64`) của `TASK-13B` (Issue #46) trên **Bộ dữ liệu nền** phiên bản `1.0.0`.

> **Phạm vi dữ liệu:** Bộ dữ liệu nền cố định (`129` Tuyến: `124` Tuyến phổ thông và `5` Tuyến đặc biệt; `256` Chiều tuyến; `4.343` Trạm; `10.462` Lượt trạm; tổng dung lượng 3 tệp dữ liệu `3.931.878 byte`), không theo dõi xe thời gian thực; mọi thời gian di chuyển và thời gian chờ đều là ước tính.

## 1. Môi trường đo

| Thành phần | Giá trị thực tế |
|---|---|
| Máy host | Apple M5, macOS `27.0.1` (`26A434`), `10` CPU |
| JDK chạy unit test | OpenJDK `25.0.3` (Gradle JBR `21.0.11`) |
| Dung lượng 3 tệp dữ liệu nền | `3.931.878 byte` (`stops.json` + `directions.json` + `routes.json`) |
| Máy ảo Android (`connectedDebugAndroidTest`) | `Medium_Phone_API_37.0` (`sdk_gphone64_arm64`, API `37`) |
| Thiết bị thật có 4G/Wi-Fi | *Chưa kết nối trong phiên chạy tự động này* |

## 2. Tổng hợp nghiệm thu chức năng

| Hạng mục | Bộ kiểm thử | Kết quả |
|---|---|---|
| Kiểm định fixture & tài liệu oracle (`TASK-13A`) | `AcceptanceCasesFixtureTest` (5 test) | **5/5 PASS** |
| **20/20 ca chính thức + 2/2 ca biên** (`FR-36` & bất biến đồ thị) | `AcceptanceRoutingParameterizedTest` (22 ca) | **22/22 PASS** |
| Tình huống 1 — Mất mạng khi cache trống | `AcceptanceServiceScenariosTest.scenario1_*` | **PASS** (`WalkUnavailable`, cache rỗng) |
| Tình huống 2 — Mất mạng khi cache đã ấm | `AcceptanceServiceScenariosTest.scenario2_*` | **PASS** (trả `Ready` từ Room cache) |
| Tình huống 3 — Từ chối quyền vị trí | `AcceptanceServiceScenariosTest.scenario3_*` | **PASS** (vẫn chọn tay & tìm đường `Ready`) |
| Tình huống 4 — Gói cập nhật Firebase sai `sha256` | `AcceptanceServiceScenariosTest.scenario4_*` | **PASS** (`CHECKSUM_MISMATCH`, xoá `pending/`, giữ bản `1.0.0`) |
| Đối chiếu `docs/data-report.md` (`FR-64`) | `python3 -B data/tools/validate.py --report` + 10 unit test Python | **10/10 PASS** (129 tuyến, 3 Lượt trạm suy ra, 3 tuyến thiếu giãn cách `62-4`, `DL02`, `Water Bus 01`) |

## 3. Đo hiệu năng 50 lượt JVM (`JourneyPlanner.plan()` với walk-provider giả)

Chạy `AcceptanceServiceScenariosTest.benchmark50RunsOnFiveRepresentativeCasesStaysWithinThreeSeconds` trên 5 cặp điểm đại diện (3 đi thẳng + 2 có 1 Lần chuyển tuyến), mỗi cặp 10 lượt liên tiếp (**tổng 50 lượt**).

| Mã ca | Phân loại | Số lượt | `p50` | Lượt chậm nhất (`max`) | Ngưỡng mục tiêu |
|---|---|---:|---:|---:|---:|
| `ACC-01` | `DIRECT` (`01`, `56`) | 10 | `2 ms` | `4 ms` | `≤ 3.000 ms` |
| `ACC-03` | `DIRECT` (`19`) | 10 | `2 ms` | `2 ms` | `≤ 3.000 ms` |
| `ACC-07` | `DIRECT` (`04`, `13`, `27`, `65`) | 10 | `2 ms` | `5 ms` | `≤ 3.000 ms` |
| `ACC-13` | `ONE_TRANSFER` (`SAME_STOP`) | 10 | `1 ms` | `1 ms` | `≤ 3.000 ms` |
| `ACC-16` | `ONE_TRANSFER` (`DIFFERENT_STOP`) | 10 | `1 ms` | `2 ms` | `≤ 3.000 ms` |
| **Tổng hợp 50 lượt** | **3 `DIRECT` + 2 `ONE_TRANSFER`** | **50** | **`2 ms`** | **`5 ms`** | **`≤ 3.000 ms` (Đạt)** |

- **`p95` (50 lượt)**: **`4 ms`** (dưới ngưỡng `3.000 ms`).
- Từng lượt thô (`runs`, đơn vị `ms`):
  - `ACC-01`: `3, 3, 2, 2, 1, 2, 2, 4, 2, 1`
  - `ACC-03`: `2, 2, 2, 2, 2, 2, 1, 2, 1, 1`
  - `ACC-07`: `2, 2, 2, 2, 2, 3, 5, 4, 2, 2`
  - `ACC-13`: `1, 1, 1, 0, 1, 1, 0, 1, 1, 0`
  - `ACC-16`: `0, 2, 1, 1, 0, 1, 0, 1, 0, 1`

## 4. Đo trên máy ảo / thiết bị Android (`connectedDebugAndroidTest`)

Đã khởi động headless AVD `Medium_Phone_API_37.0` (`sdk_gphone64_arm64`, Android API `37`) và chạy `./gradlew :app:connectedDebugAndroidTest` (`BUILD SUCCESSFUL in 53s`, `assetBytes=3931878`).

| Mã ca | Chế độ | Điều kiện mạng | Thời gian (`ms`) | Kết quả | Ghi chú |
|---|---|---|---:|---|---|
| `ACC-01` | `COLD` | Máy ảo headless (không truy cập được dịch vụ đi bộ công cộng) | `43.479 ms` | `WalkUnavailable` | Môi trường máy ảo không kết nối ổn định được tới máy chủ đường đi bộ công cộng |
| `ACC-03` | `COLD` | Máy ảo headless (không truy cập được dịch vụ đi bộ công cộng) | `42 ms` | `WalkUnavailable` | Cơ chế ngắt lỗi (`breaker`) trả nhanh |
| `ACC-04` | `COLD` | Máy ảo headless (không truy cập được dịch vụ đi bộ công cộng) | `40 ms` | `WalkUnavailable` | Cơ chế ngắt lỗi (`breaker`) trả nhanh |
| `ACC-13` | `COLD` | Máy ảo headless (không truy cập được dịch vụ đi bộ công cộng) | `33 ms` | `WalkUnavailable` | Cơ chế ngắt lỗi (`breaker`) trả nhanh |
| `ACC-16` | `COLD` | Máy ảo headless (không truy cập được dịch vụ đi bộ công cộng) | `34 ms` | `WalkUnavailable` | Cơ chế ngắt lỗi (`breaker`) trả nhanh |

- **`p50` / `max` trên thiết bị Android (`COLD` & `WARM`)**: *Chưa có (`N/A` — 0 lượt `Ready` do cả 5 lượt `COLD` đều gặp `WalkUnavailable` trên máy ảo headless)*.
- **Cập nhật sau `code-review`**: `AcceptancePerformanceInstrumentedTest` đã đồng bộ lại toạ độ của `ACC-01`, `ACC-03`, `ACC-07`, `ACC-13`, `ACC-16` khớp 100% với `app/src/test/resources/acceptance/cases.json` (bản chạy máy ảo trước đó dùng toạ độ nháp của `ACC-04`/`ACC-13`/`ACC-16`), đồng thời fail rõ ràng (`AssertionError`) nếu có bất kỳ cặp nào trả `WalkUnavailable` thay vì bỏ qua im lặng.
- **Lưu ý phạm vi kiểm thử UI**: Tình huống 3 được kiểm chứng ở tầng `RouteSearchViewModel` trong `AcceptanceServiceScenariosTest`; thao tác chọn tay trên giao diện Compose sau khi từ chối quyền vị trí đã có trong `RouteSearchScreenTest`.

### Ghi chú điều kiện và hướng dẫn đo lại trên thiết bị thật
- **Chưa hoàn tất số liệu `COLD`/`WARM` đạt `Ready` ≤ 3 giây qua mạng thực** trong phiên chạy máy ảo headless này vì toàn bộ 5 cặp đều trả `WalkUnavailable` (không gộp sang `NoRoute`, không bịa số liệu).
- Lệnh chạy lại trên thiết bị thật Android 12+ kết nối 4G/Wi-Fi ổn định (tên thiết bị, phiên bản Android, điều kiện mạng, dung lượng asset, `p50` và lượt chậm nhất sẽ in qua tag `TravelGoPerf`):
  ```bash
  adb logcat -c && ./gradlew :app:connectedDebugAndroidTest && adb logcat -d -s TravelGoPerf
  ```
- **Xử lý ca biên khi đo trên thiết bị thật**:
  - Nếu máy chủ đường đi bộ công cộng trả HTTP `429`, nghỉ `60 giây` rồi đo lại và ghi chú rõ vào báo cáo; không sửa logic ứng dụng để lách giới hạn.
  - Nếu ca `NoRoute` rơi sang `WalkUnavailable` do chập chờn mạng, tính là lượt đo không hợp lệ và chạy lại khi mạng ổn định.
