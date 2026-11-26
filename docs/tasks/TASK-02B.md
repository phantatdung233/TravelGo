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

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Xây dựng các model miền thuần Kotlin trong `domain/` (bao gồm `LatLng` dùng chung, `Stop`, `Route`, `RouteDirection`, `StopVisit`, `FareStatus`, `Headway`, `OperatingHours`, `DatasetManifest`, `BaselineData`) và interface `DataRepository` để nạp **Bộ dữ liệu nền** đã nhúng ở `app/src/main/assets/baseline/` (`TASK-02A`).
- Triển khai adapter đọc asset JSON bằng `kotlinx.serialization` trong `data/` (có bộ nhớ đệm trong phiên chạy để không parse lại mỗi lần chuyển tab).
- Dựng `MoreScreen` ở tab `Thêm` và màn hình con `"Phiên bản dữ liệu"` hiển thị thông tin manifest và 4 con số đếm.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — Logic & State (`domain/` & `data/`)**:
  - Mọi model trong `domain/` thuần Kotlin 100% (`:app:verifyDomainPurity` xanh).
  - Seam `DataRepository`:
    ```
    interface DataRepository {
        suspend fun loadBaseline(): BaselineData
    }
    ```
  - Đọc và kiểm tra tính nhất quán giữa `manifest.json`, `stops.json`, `directions.json`, `routes.json` (mọi `stopId` và `directionId` tham chiếu chéo đều hợp lệ).
  - `DataVersionViewModel` xuất `StateFlow<DataVersionUiState>` (`Loading`, `Empty`, `Error`, `Success`).
- **Pha 2 — UI Assembly (`MoreScreen` & `DataVersionScreen`)**:
  - Tab `Thêm` (`MoreScreen`) thay thế `PlaceholderScreen`, hiển thị các mục: `Giới thiệu TravelGo`, `Nguồn dữ liệu`, `Phiên bản dữ liệu`, `Ghi công OpenStreetMap`.
  - Màn `Phiên bản dữ liệu` hiển thị `version`, `releasedAt`, kích thước gói dữ liệu, nguồn `"Bản nhúng sẵn"` và đủ 4 con số đếm (`129 Tuyến`, `256 Chiều tuyến`, `4.343 Trạm`, `10.462 Lượt trạm`).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] `DataRepository` đọc trực tiếp asset thật của `TASK-02A`, trả đúng `129` **Tuyến** (`124` phổ thông, `5` đặc biệt), `256` **Chiều tuyến**, `4.343` **Trạm**, `10.462` **Lượt trạm**.
- [ ] Unit test xác nhận: `DL01`/`DL02` chỉ có 1 chiều; trạm `35` chỉ có 1 bản ghi `Stop`; 3 **Lượt trạm suy ra** (`R8/0`, `R57/0`, `R130/1`) mang cờ `synthesized = true`; giá vé `336` là `FareConflict`, `DL02` là `FareMissing`, `24`/`82`/`134` ra số nguyên đúng.
- [ ] `:app:verifyDomainPurity` và `:app:verifyUiAntiSlop` đều xanh.
- [ ] Tab `Thêm` → `Phiên bản dữ liệu` hiển thị đầy đủ thông tin khớp với `docs/data-report.md`.

### Ca biên cần xử lý (Edge Cases):
- Gọi `loadBaseline()` đồng thời từ nhiều coroutine lúc mở app: chỉ parse JSON đúng một lần (`Mutex` / `Deferred` dùng chung).
- Chuỗi giờ hoạt động hoặc giãn cách ở dạng `rawText` không parse được: model giữ nguyên `rawText` không làm văng lỗi parse.
- File asset thiếu hoặc hỏng JSON trong môi trường test lỗi: trả nhánh `Error` rõ ràng, không crash ứng dụng.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1 — `TDD` seam `DataRepository`): unit test đọc trực tiếp bộ JSON thật từ `src/main/assets/baseline/` kiểm đủ các bất biến dữ liệu và test trường hợp JSON hỏng/thiếu file.
- Tự động (Pha 2 — Compose UI test): kiểm tra điều hướng từ tab `Thêm` vào `Phiên bản dữ liệu` và hiển thị đủ 4 trạng thái (`Loading`, `Empty`, `Error`, `Success`) ở `fontScale = 1.0f` và `1.3f`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `MoreScreen` (tab `Thêm`) và màn con `DataVersionScreen` (`"Phiên bản dữ liệu"`).
- **Dữ liệu hiển thị**: `version`, `releasedAt`, `sizeBytes`, nguồn `"Bản nhúng sẵn"`, 4 con số đếm (`129 Tuyến`, `256 Chiều tuyến`, `4.343 Trạm`, `10.462 Lượt trạm`) và dòng ghi công `© OpenStreetMap contributors`.
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar` (nút quay lại ở màn con), `LazyColumn`, `Card` (`surfaceContainerLow`, `Shapes.large`), `ListItem`, `HorizontalDivider`. **Primary CTA**: Không có (`0` `Button` filled; nút `"Kiểm tra cập nhật"` chỉ bổ sung ở `TASK-12`).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` mỏng ở đầu màn khi đang nạp `BaselineData`.
  - `Empty`: Ẩn hoặc ghi `"Chưa rõ ngày thu thập gốc"` nếu trường tuỳ chọn không có dữ liệu, không suy đoán.
  - `Error`: Thông báo không đọc được bộ dữ liệu nền kèm nút `"Thử lại"`.
  - `Success`: Hiển thị rõ ràng manifest và 4 con số đếm, không tràn chữ ở `fontScale = 1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Không chỉnh sửa script Python hay sinh lại asset trong `data/tools/` (thuộc `TASK-02A`).
- Chưa tải hay chuyển đổi sang gói cập nhật từ xa qua Firebase (thuộc `TASK-12`).
- Chưa xây dựng các màn tra cứu tuyến (`TASK-04A`) hay trạm (`TASK-05`).

---

*Nguồn chuẩn: `docs/tasks/TASK-02B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #52.*
