# [TASK-02B] Tầng đọc dữ liệu nền trong app (DataRepository) và màn Phiên bản dữ liệu

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-02B`  
**GitHub Issue**: [#52](https://github.com/phantatdung233/TravelGo/issues/52)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/baseline-data-repository`  
**Milestone**: Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ (24/11 – 07/12)  
**Khung thời gian dự kiến**: `28/11/2026 – 30/11/2026`  
**Labels**: `enhancement`, `data`, `business-logic`, `ui`, `m1`, `ready-for-agent`  
**Blocked by**: #40 (TASK-02A)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Khai báo bộ model miền thuần Kotlin trong `domain/` (`LatLng` dùng chung, `Stop`, `Route`, `RouteDirection`, `StopVisit`, `FareStatus`, `Headway`, `OperatingHours`, `DatasetManifest`, `BaselineData`) và interface `DataRepository` để nạp Bộ dữ liệu nền tại `app/src/main/assets/baseline/` (`TASK-02A`).
- Viết adapter đọc asset JSON bằng `kotlinx.serialization` trong `data/`, giữ kết quả đã nạp trong bộ nhớ suốt phiên chạy để tránh phân tích lại khi chuyển tab.
- Dựng `MoreScreen` ở tab `Thêm` và màn hình con `"Phiên bản dữ liệu"` hiển thị thông tin manifest cùng 4 con số đếm.

## 2. Hướng dẫn triển khai
- Pha 1 (Logic & state ở `domain/` và `data/`):
  - Các model trong `domain/` không phụ thuộc Android (`:app:verifyDomainPurity` chạy pass).
  - Seam `DataRepository`:
    ```
    interface DataRepository {
        suspend fun loadBaseline(): BaselineData
    }
    ```
  - Đọc và đối chiếu tham chiếu chéo giữa `manifest.json`, `stops.json`, `directions.json`, `routes.json` (mọi `stopId` và `directionId` đều tồn tại).
  - `DataVersionViewModel` phát `StateFlow<DataVersionUiState>` (`Loading`, `Empty`, `Error`, `Success`).
- Pha 2 (UI cho `MoreScreen` và `DataVersionScreen`):
  - Tab `Thêm` (`MoreScreen`) thay `PlaceholderScreen`, liệt kê các mục: `Giới thiệu TravelGo`, `Nguồn dữ liệu`, `Phiên bản dữ liệu`, `Ghi công OpenStreetMap`.
  - Màn `Phiên bản dữ liệu` hiển thị `version`, `releasedAt`, kích thước gói dữ liệu, nguồn `"Bản nhúng sẵn"` và 4 con số đếm (`129 Tuyến`, `256 Chiều tuyến`, `4.343 Trạm`, `10.462 Lượt trạm`).

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] `DataRepository` đọc trực tiếp bộ asset của `TASK-02A`, trả đúng `129` Tuyến (`124` phổ thông, `5` đặc biệt), `256` Chiều tuyến, `4.343` Trạm và `10.462` Lượt trạm.
- [ ] Unit test xác nhận: `DL01`/`DL02` chỉ có 1 chiều; trạm `35` chỉ có 1 bản ghi `Stop`; 3 Lượt trạm suy ra (`R8/0`, `R57/0`, `R130/1`) mang `synthesized = true`; giá vé `336` là `FareConflict`, `DL02` là `FareMissing`, `24`/`82`/`134` ra số nguyên đúng.
- [ ] `:app:verifyDomainPurity` và `:app:verifyUiAntiSlop` chạy pass.
- [ ] Tab `Thêm` → `Phiên bản dữ liệu` hiển thị thông tin khớp với `docs/data-report.md`.

### Ca biên
- Nhiều coroutine gọi `loadBaseline()` cùng lúc khi mới mở ứng dụng: chỉ phân tích JSON một lần qua `Mutex` hoặc `Deferred` dùng chung.
- Giờ hoạt động hoặc giãn cách ở dạng `rawText` không phân tích được: model giữ nguyên `rawText`, không ném ngoại lệ.
- Tệp asset bị thiếu hoặc lỗi cú pháp JSON trong ca test lỗi: chuyển sang nhánh `Error`, không làm sập ứng dụng.

## 4. Kiểm thử
- Tự động (Pha 1, `DataRepository`): unit test đọc trực tiếp bộ JSON thật từ `src/main/assets/baseline/`, kiểm tra các bất biến dữ liệu và các ca JSON hỏng/thiếu tệp.
- Tự động (Pha 2, Compose UI test): kiểm tra điều hướng từ tab `Thêm` vào `Phiên bản dữ liệu` và hiển thị đủ 4 trạng thái (`Loading`, `Empty`, `Error`, `Success`) ở `fontScale = 1.0f` và `1.3f`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: `MoreScreen` (tab `Thêm`) và màn con `DataVersionScreen` (`"Phiên bản dữ liệu"`).
- Dữ liệu hiển thị: `version`, `releasedAt`, `sizeBytes`, nguồn `"Bản nhúng sẵn"`, 4 con số đếm (`129 Tuyến`, `256 Chiều tuyến`, `4.343 Trạm`, `10.462 Lượt trạm`) và dòng ghi công `© OpenStreetMap contributors`.
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar` (nút quay lại ở màn con), `LazyColumn`, `Card` (`surfaceContainerLow`, `Shapes.large`), `ListItem`, `HorizontalDivider`. Primary CTA: `0` nút `Button` filled (nút `"Kiểm tra cập nhật"` thuộc `TASK-12`).
- 4 trạng thái bắt buộc:
  - `Loading`: `LinearProgressIndicator` ở đầu màn hình khi đang nạp `BaselineData`.
  - `Empty`: ẩn hoặc ghi `"Chưa rõ ngày thu thập gốc"` nếu trường tuỳ chọn trống, không suy đoán.
  - `Error`: thông báo không đọc được bộ dữ liệu nền kèm nút `"Thử lại"`.
  - `Success`: hiển thị manifest và 4 con số đếm, không tràn chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Không sửa script Python hay sinh lại asset trong `data/tools/` (`TASK-02A`).
- Chưa tải hoặc chuyển sang gói dữ liệu từ xa qua Firebase (`TASK-12`).
- Chưa dựng màn tra cứu tuyến (`TASK-04A`) hay trạm (`TASK-05`).

---

*Nguồn chuẩn: `docs/tasks/TASK-02B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #52.*
