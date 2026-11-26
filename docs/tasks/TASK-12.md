# [TASK-12] Cập nhật dữ liệu nền theo phiên bản qua Firebase

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-12`  
**GitHub Issue**: [#45](https://github.com/phantatdung233/TravelGo/issues/45)  
**Thành viên đảm nhiệm**: @phantatdung233  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/firebase-data-update`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `15/12/2026 – 19/12/2026`  
**Labels**: `enhancement`, `firebase`, `data`, `network`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #52 (TASK-02B)

---

## 1. Bối cảnh & mục tiêu kỹ thuật
- Hỗ trợ cập nhật Bộ dữ liệu nền theo phiên bản qua Firebase (`ADR-0003`): Firebase Storage lưu 1 tệp nén zip kèm thông tin `version`, `sha256`, `sizeBytes`; Firestore chỉ lưu 1 tài liệu `latest` với quy tắc bảo mật chỉ cho đọc, không bật Firebase Auth (PRD #15).
- Khi mở ứng dụng, tiến trình nền kiểm tra phiên bản, tải gói zip, đối chiếu `sha256`, giải nén và đọc thử toàn bộ dữ liệu trước khi chuyển nguồn. Nếu bất kỳ bước nào gặp lỗi thì giữ nguyên bản dữ liệu đang dùng.
- Bổ sung vào màn `"Phiên bản dữ liệu"` (`TASK-02B`) dòng nguồn đang hoạt động (`"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`) và nút `"Kiểm tra cập nhật"`.
- Quá trình kiểm tra chạy ngầm không chặn giao diện; lần mở đầu tiên không có mạng vẫn dùng ngay bản nhúng trong APK.

## 2. Hướng dẫn triển khai
- Công cụ phát hành ngoài APK (`data/tools/publish.py`):
  - Nhận thư mục asset đã chuẩn hoá từ `TASK-02A`, đóng gói thành `baseline.zip` (gồm 3 tệp dữ liệu và `manifest.json`), tính `sha256` và dung lượng byte.
  - Tải tệp zip lên Firebase Storage (`gs://<bucket>/baseline/baseline-<version>.zip`) và cập nhật tài liệu Firestore `latest`: `{ version, releasedAt, sizeBytes, sha256, url }`. Truyền khoá service account qua biến môi trường, không lưu tệp khoá trong kho mã nguồn.
- Quy tắc bảo mật chỉ đọc (ghi hướng dẫn phát hành vào `docs/firebase.md`):
  ```
  match /datasets/{file} { allow read: if true; allow write: if false; }
  match /latest        { allow read: if true; allow write: if false; }
  ```
- Luồng `DataUpdater.checkAndApply()`:
  1. Đọc tài liệu Firestore `latest` (timeout `5` giây). Nếu lỗi mạng hoặc quá thời gian chờ thì dừng và giữ bản hiện tại.
  2. So sánh `version` (semver) với bản đang dùng; nếu không lớn hơn thì dừng.
  3. Tải gói zip vào thư mục tạm `pending/`, tính `sha256` đối chiếu với `latest.sha256`, giải nén và gọi `DataRepository.loadFrom(dir)` để phân tích thử.
  4. Kiểm tra tính toàn vẹn tham chiếu và các con số đếm giống `TASK-02B`.
  5. Nếu đạt toàn bộ kiểm tra thì ghi `activeSource = remote(version)` vào DataStore và chuyển thư mục hoạt động; nếu thất bại ở bước 3 hoặc 4 thì xoá sạch `pending/`, giữ bản cũ và ghi log với tag `DataUpdater`.
  6. Tự động kiểm tra tối đa `1 lần/ngày` khi mở ứng dụng để tiết kiệm lượt đọc Firestore; riêng nút `"Kiểm tra cập nhật"` cho phép gọi thủ công ngay để phục vụ demo.
- `DataRepository`: hỗ trợ hai nguồn `embeddedAsset` và `updatedDir`, ưu tiên đọc `updatedDir` nếu đã kích hoạt thành công.

## 3. Tiêu chí nghiệm thu & ca biên
### Tiêu chí hoàn thành
- [ ] Khi trên Firebase có phiên bản mới hợp lệ, ứng dụng tải về, xác thực `sha256` và chuyển sang dùng bộ dữ liệu mới.
- [ ] Màn `"Phiên bản dữ liệu"` hiển thị đúng số phiên bản cùng nhãn nguồn (`"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`).
- [ ] Gói zip sai `sha256`, hỏng cấu trúc nén hoặc lỗi cú pháp JSON đều bị từ chối; bản đang dùng vẫn hoạt động bình thường.
- [ ] Mở ứng dụng lúc mất mạng không hiện hộp thoại báo lỗi chặn người dùng.
- [ ] Quy tắc bảo mật Firebase khoá quyền ghi từ client; tài liệu `docs/firebase.md` hướng dẫn đầy đủ bước phát hành gói mới.
- [ ] Kho mã nguồn không chứa tệp khoá service account (đã chặn trong `.gitignore`).
- [ ] Có unit test cho `DataUpdater` với nguồn giả: cập nhật thành công, sai `sha256`, zip lỗi, JSON lỗi, mất mạng, phiên bản bằng hoặc cũ hơn và giới hạn tự kiểm tra 1 lần/ngày.

### Ca biên
- Ứng dụng bị đóng đột ngột khi đang tải hoặc giải nén dở trong `pending/`: lần mở kế tiếp phát hiện thư mục `pending/` chưa kích hoạt thì xoá dọn và tiếp tục đọc bản ổn định trước đó.
- Gói zip thiếu một trong các tệp bắt buộc (`stops.json`, `directions.json`, `routes.json`, `manifest.json`): bước đọc thử báo lỗi và giữ bản cũ.
- Bộ nhớ thiết bị đầy khi đang giải nén: bắt ngoại lệ `IOException`, dọn tệp tạm và giữ bản cũ.
- Giá trị `version` trên Firestore không đúng định dạng semver: bỏ qua bản đó, không làm sập ứng dụng.

## 4. Kiểm thử
- Tự động: unit test `DataUpdater` với Firestore giả, bộ tải tệp giả và các tệp zip mẫu đúng/hỏng; kiểm thử `DataRepository` chọn nguồn đọc ưu tiên và dọn thư mục `pending/`.
- Trực quan: phát hành thử gói `1.0.1` trên Firebase, bấm `"Kiểm tra cập nhật"` để xác nhận ứng dụng đổi sang `1.0.1`; sau đó đưa lên một gói cố tình sai `sha256` để xác nhận ứng dụng từ chối và giữ nguyên `1.0.1`.

## 5. UI Contract (Pha 2, theo `DESIGN.md`)
- Phạm vi màn hình: bổ sung chức năng cập nhật vào màn `"Phiên bản dữ liệu"` trong `MoreScreen` (`TASK-02B`).
- Dữ liệu hiển thị: `version`, `releasedAt`, `sizeBytes`, `sha256` rút gọn, 4 con số đếm và nguồn đang dùng (`"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`).
- Material 3 primitives & CTA: `Scaffold`, `TopAppBar`, `LazyColumn`, `Card`, `ListItem`, `Button` (`"Kiểm tra cập nhật"` làm Primary CTA của màn này), `LinearProgressIndicator`, `SnackbarHost`.
- 4 trạng thái bắt buộc:
  - `Loading`: hiện `LinearProgressIndicator` không khoá màn hình khi đang kiểm tra/tải thủ công; lượt kiểm tra tự động lúc mở ứng dụng chạy ngầm.
  - `Empty`: khi phiên bản trên Firebase không mới hơn bản đang có, báo `"Đang dùng phiên bản dữ liệu mới nhất"` qua `Snackbar` hoặc dòng trạng thái.
  - `Error`: khi mất mạng, lệch `sha256` hoặc lỗi đọc gói mới thì giữ nguyên bản cũ, chỉ hiện thông báo khi người dùng bấm nút kiểm tra thủ công.
  - `Success`: cập nhật số phiên bản và nguồn dữ liệu hiển thị, không tràn chữ ở `fontScale = 1.3f`.

## 6. Ngoài phạm vi
- Không bật Firebase Authentication và không mở quyền ghi từ ứng dụng Android (`ADR-0003`, `PRD #15`).
- Không đồng bộ địa điểm yêu thích hay lịch sử tra cứu lên đám mây.

---

*Nguồn chuẩn: `docs/tasks/TASK-12.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #45.*
