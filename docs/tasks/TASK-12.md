# [TASK-12] Cập nhật dữ liệu nền theo phiên bản qua Firebase

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-12`  
**GitHub Issue**: [#45](https://github.com/phantatdung233/TravelGo/issues/45)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `Medium`  
**Nhánh làm việc**: `feature/firebase-data-update`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `15/12/2026 – 19/12/2026`  
**Labels**: `enhancement`, `firebase`, `data`, `network`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #52 (TASK-02B)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Cập nhật **Bộ dữ liệu nền** theo phiên bản qua Firebase (**ADR-0003**): Storage chứa 1 file zip + manifest (`version`, `sha256`, `size`), Firestore chứa 1 tài liệu `latest`, quy tắc bảo mật chỉ đọc, **không** bật Auth (PRD #15).
- App kiểm tra phiên bản khi mở, tải zip, kiểm sha256, giải nén, parse thử, rồi mới đổi sang bản mới. Lỗi ở bất kỳ bước nào → giữ bản đang dùng.
- Màn "Phiên bản dữ liệu" (từ `TASK-02B`) bổ sung hiển thị nguồn dữ liệu đang dùng: `"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`.
- Kiểm tra phiên bản **chạy nền, không chặn UI**; app luôn dùng được bản nhúng ngay lần mở đầu tiên, kể cả khi không có mạng.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Phía phát hành (script, không thuộc APK)**:
  - `data/tools/publish.py`: nhận thư mục asset đã chuẩn hoá (`TASK-02A`), tạo `baseline.zip` (3 file + manifest), tính `sha256`, `size`, đọc `version`.
  - Upload zip lên Firebase Storage (`gs://<bucket>/baseline/baseline-<version>.zip`) và ghi Firestore `latest`: `{ version, releasedAt, sizeBytes, sha256, url }`. Script dùng service account của nhóm, **không** đưa key vào repo (dùng biến môi trường).
- **Quy tắc bảo mật**:
  ```
  match /datasets/{file} { allow read: if true; allow write: if false; }
  match /latest        { allow read: if true; allow write: if false; }
  ```
  Ghi bản mới thực hiện qua service account/console — ghi trong `docs/firebase.md`.
- **`DataUpdater.checkAndApply()`** (thuần Kotlin phía khác Android ở phần logic, adapter Firebase ở `data/`):
  1. Đọc Firestore `latest` (timeout 5 s). Lỗi/timeout → dừng, bản cũ tiếp tục dùng.
  2. So `version` (semver) với bản đang dùng; **không mới hơn** → dừng.
  3. Gọi `/data-dir/pending/` tải zip; tính sha256, so khớp; giải nén; `DataRepository.loadFrom(dir)` parse thử.
  4. Chạy lại kiểm tra hợp lệ 4 con số đếm từ `TASK-02B` trước khi chấp nhận.
  5. Thành công → ghi `activeSource = remote(version)` vào DataStore và **đổi trỏ** đọc; thất bại ở bước 3–4 → xoá `pending/`, giữ bản cũ, ghi log (Timber/Logcat tag `DataUpdater`).
  6. Chỉ kiểm tra tối đa 1 lần/ngày khi mở app (tránh gọi Firestore mỗi lần).
- **`DataRepository`**: hai nguồn (`embeddedAsset`, `updatedDir`); ưu tiên `updatedDir` nếu đã kích hoạt và parse được.
- **Màn Phiên bản dữ liệu**: version, `releasedAt`, `sizeBytes`, sha256 rút gọn, 4 con số đếm, nguồn đang dùng, nút "Kiểm tra cập nhật" (chạy thủ công để demo).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Phiên bản mới hợp lệ trên Firebase → app tải, kiểm sha256, và dùng dữ liệu mới sau lần mở tiếp theo.
- [ ] Màn Phiên bản dữ liệu hiển thị đúng số phiên bản và nguồn (nhúng sẵn / từ xa).
- [ ] sha256 sai → không đổi phiên bản, bản cũ vẫn dùng được, log ghi rõ lý do.
- [ ] Zip hỏng hoặc parse lỗi → giữ bản cũ, không crash.
- [ ] Mất mạng khi kiểm tra → mở app bình thường với bản cũ, không hiện lỗi chặn.
- [ ] Quy tắc Firebase chỉ cho đọc; tài liệu `docs/firebase.md` mô tả cách phát hành.
- [ ] Không có khoá service account trong repo (kiểm bằng `grep` secret + `.gitignore`).
- [ ] Unit test `DataUpdater` với nguồn giả: thành công, sha sai, zip hỏng, parse hỏng, mất mạng, phiên bản bằng/cũ hơn, tải trùng trong cùng ngày.
- [ ] App mở lần đầu **không cần mạng** vẫn dùng được dữ liệu nhúng.

### Ca biên cần xử lý (Edge Cases):
- Tải zip xong nhưng app bị kill trước khi đổi trỏ → lần mở sau phải phát hiện `pending/` còn dở và dọn, **không** dùng bản dở.
- Phiên bản mới thiếu 1 file trong zip (chỉ có 2/3 file + manifest) → parse lỗi → giữ bản cũ.
- Ổ đĩa đầy: tải thất bại → giữ bản cũ, log rõ.
- Firestore trả `latest` có version không phải semver → bỏ qua, không crash.
- Người dùng hạ cấp app (cài bản cũ hơn) trong khi `updatedDir` có version cao hơn → vẫn dùng `updatedDir` vì đã kiểm hợp lệ; không tự xoá.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động: unit test `DataUpdater` với nguồn giả (fake Firestore + fake downloader + zip fixture đúng/sai); test `DataRepository` chọn nguồn ưu tiên; test dọn `pending/` dở.
- Trực quan: phát hành bản `1.0.1` giả (đổi 1 tên trạm) → mở app, chờ tải → mở lại thấy tên mới; sau đó phát hành zip cố tình sai sha256 → xác nhận app giữ bản `1.0.1` và log báo lỗi.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: Nâng cấp màn `"Phiên bản dữ liệu"` trong `MoreScreen` (từ `TASK-02B`).
- **Dữ liệu hiển thị**: `version`, `releasedAt`, `sizeBytes`, `sha256` rút gọn, 4 con số đếm, nguồn đang dùng (`"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`).
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `LazyColumn`, `Card`, `ListItem`, `Button` (`"Kiểm tra cập nhật"` — **1 Primary CTA duy nhất** trên màn này), `LinearProgressIndicator`, `SnackbarHost`.
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` không chặn giao diện khi đang kiểm tra/tải gói cập nhật thủ công; kiểm tra tự động lúc mở app chạy ngầm hoàn toàn.
  - `Empty`: Khi phiên bản trên Firebase không mới hơn bản hiện hành → thông báo `"Đang dùng phiên bản dữ liệu mới nhất"` qua `Snackbar` / dòng trạng thái.
  - `Error`: Mất mạng, sai `sha256`, hoặc lỗi giải nén/parse → giữ nguyên bản dữ liệu đang dùng, chỉ hiện thông báo nhẹ khi người dùng bấm kiểm tra thủ công (không bật hộp thoại chặn lúc mở app).
  - `Success`: Cập nhật thành công nguồn dữ liệu và số phiên bản hiển thị, đạt kiểm tra bố cục ở `fontScale = 1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Không bật Firebase Authentication và không cho phép ghi dữ liệu từ phía ứng dụng Android (`ADR-0003`, `PRD #15`).
- Không đồng bộ địa điểm yêu thích hay lịch sử tìm kiếm lên Firebase.

---

*Nguồn chuẩn: `docs/tasks/TASK-12.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #45.*
