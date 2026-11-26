# [TASK-04B] Chi tiết tuyến (RouteDetailScreen): chiều tuyến, 3 trạng thái giá vé, hình dạng và lượt trạm

**Part of Spec**: [#17](https://github.com/phantatdung233/TravelGo/issues/17)  
**Mã Task**: `TASK-04B`  
**GitHub Issue**: [#54](https://github.com/phantatdung233/TravelGo/issues/54)  
**Thành viên đảm nhiệm**: Chưa phân công  
**Mức độ ưu tiên**: `High`  
**Nhánh làm việc**: `feature/route-detail-screen`  
**Milestone**: Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền (08/12 – 21/12)  
**Khung thời gian dự kiến**: `10/12/2026 – 13/12/2026`  
**Labels**: `enhancement`, `route`, `map`, `ui`, `m2`, `ready-for-agent`  
**Blocked by**: #47 (TASK-04A), #41 (TASK-03A)

---

## 1. Bối cảnh & Mục tiêu kỹ thuật (Architecture & Scope)
- Xây dựng màn hình `RouteDetailScreen` mở từ `RoutesScreen` (`TASK-04A`) và từ chi tiết trạm (`TASK-05`), hiển thị trọn vẹn thông tin vận hành, giá vé 3 trạng thái, hình dạng đường đi trên `TravelGoMap` (`TASK-03A`) và danh sách trạm theo từng **Chiều tuyến** có dữ liệu.
- Tuân thủ nghiêm ngặt `GLOSSARY.md`: tên mỗi tab chiều dựng từ trạm đầu → trạm cuối thật (`"Bến Thành → Suối Tiên"`), tuyệt đối **không** dùng nhãn `"Chiều đi"` / `"Chiều về"` và không dùng `OutBoundDescription` / `InBoundDescription`.

---

## 2. Hướng dẫn nghiệp vụ & Luồng xử lý chi tiết (Implementation Details)
- **Pha 1 — Logic & State**:
  - Hàm định dạng hiển thị thuần Kotlin trong `domain/`:
    - **Giá vé** — 3 nhánh: bình thường `"7.000đ"` (`#.##0đ`, không khoảng trắng trước `đ`); `FareConflict` (`336`) hiển thị giá trị gốc kèm cảnh báo `"Dữ liệu giá vé chưa thống nhất"`; `FareMissing` (`DL02`) hiển thị `"Chưa có dữ liệu giá vé"`. Không bao giờ hiển thị `"miễn phí"`.
    - **Giãn cách**: cặp `(12, 18)` → `"12 – 18 phút"`, `(60, 60)` → `"60 phút"`, `null` (`62-4`, `DL02`, `Water Bus 01`) → `"Chưa có dữ liệu giãn cách"`.
    - **Đoạn vẽ bản đồ**: tách các đoạn có `pathPoints` thành polyline nét liền (`primary`) và các đoạn thiếu `pathPoints` (hoặc nối quanh **Lượt trạm suy ra**) thành **Đoạn minh hoạ** nét đứt (`outlineVariant`), có cờ `showIllustrativeSegments` mặc định `true`.
  - `RouteDetailViewModel` quản lý chiều đang chọn và công tắc bật/tắt **Đoạn minh hoạ**.
- **Pha 2 — `RouteDetailScreen`**:
  - `TopAppBar` hiển thị `Tuyến <RouteNo>` và nút quay lại.
  - `TabRow` chọn **Chiều tuyến**: tuyến một chiều (`DL01`, `DL02`) chỉ hiển thị đúng `1` tab duy nhất, không có nút tạo chiều ngược.
  - Khối thông tin vận hành + ghi chú `"Tuyến đặc biệt — không tham gia tìm đường"` nếu là tuyến đặc biệt.
  - Khối bản đồ `TravelGoMap` vẽ chiều đang chọn + chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"` + `Switch` `"Hiện đoạn minh hoạ"`.
  - Danh sách lượt trạm theo thứ tự: gắn nhãn `"* Bổ sung từ chiều ngược"` cho **Lượt trạm suy ra**; chạm vào trạm điều hướng tới route chi tiết trạm (`station/{stationId}`).

---

## 3. Tiêu chí nghiệm thu & Ca biên (Acceptance Criteria & Edge Cases)
### Checklist Definition of Done:
- [ ] Chi tiết tuyến hiển thị đúng tên tuyến, tên chiều thật (`trạm đầu → trạm cuối`), giờ hoạt động, **Giãn cách** và giá vé.
- [ ] Tuyến `336` hiện cảnh báo giá vé mâu thuẫn; `DL02` hiện `"Chưa có dữ liệu giá vé"` và chỉ có `1` tab chiều; `62-4` hiện `"Chưa có dữ liệu giãn cách"`.
- [ ] Hình dạng tuyến vẽ đúng thứ tự trạm; đoạn thiếu `pathPoints` vẽ nét đứt kèm chú thích; tắt `Switch` ẩn ngay các đoạn minh hoạ.
- [ ] `3` **Lượt trạm suy ra** (`R8/0`, `R57/0`, `R130/1`) hiển thị nhãn `"* Bổ sung từ chiều ngược"`.
- [ ] Unit test cho định dạng 3 nhánh giá vé, giãn cách và tách đoạn thật / đoạn minh hoạ.

### Ca biên cần xử lý (Edge Cases):
- Tuyến không có bất kỳ đoạn thiếu hình dạng nào trên chiều đang chọn: ẩn chú thích và công tắc `"Hiện đoạn minh hoạ"` hoặc khoá gọn để không gây hiểu nhầm.
- Chiều tuyến chỉ có 1 trạm (nếu phát sinh): không lỗi chỉ số khi dựng tiêu đề chiều.
- `routeId` không tồn tại khi điều hướng sâu: hiển thị trạng thái `Empty`/`Error` kèm nút quay lại, không crash.

---

## 4. Chiến lược kiểm thử (Testing Strategy)
- Tự động (Pha 1): unit test cho định dạng giá vé/giãn cách và bộ dựng danh sách polyline thật vs minh hoạ trên dữ liệu `R8`, `336`, `62-4`, `DL02`.
- Tự động & Trực quan (Pha 2): Compose UI test cho `RouteDetailScreen` (2 chiều vs 1 chiều, 3 nhánh giá vé, bật/tắt đoạn minh hoạ, nhãn lượt trạm suy ra) ở `fontScale = 1.0f` và `1.3f`.

---

## 5. UI Contract (bám sát `DESIGN.md` — thực thi ở Pha 2)
- **Phạm vi màn hình**: `RouteDetailScreen`.
- **Dữ liệu hiển thị**: `RouteNo`, tên tuyến, tên chiều thật trên `TabRow`, giờ hoạt động, giãn cách, 3 nhánh giá vé, bản đồ hình dạng + chú thích đoạn minh hoạ, danh sách lượt trạm.
- **Material 3 Primitives & CTA**: `Scaffold`, `TopAppBar`, `TabRow` + `Tab`, `Card` (`surfaceContainerLow`), `Switch`, `LazyColumn`, `ListItem`, `HorizontalDivider`. **Primary CTA**: Không có (`0` `Button` filled).
- **4 Trạng thái bắt buộc**:
  - `Loading`: `LinearProgressIndicator` khi đang nạp chi tiết tuyến.
  - `Empty`: `routeId` không tìm thấy → `"Không tìm thấy thông tin tuyến trên bộ dữ liệu nền"` + nút quay lại.
  - `Error`: Hiển thị rõ huy hiệu cảnh báo dữ liệu (`errorContainer` cho `fareConflict`, nhãn thiếu giá vé/giãn cách, nét đứt `outlineVariant` cho đoạn minh hoạ).
  - `Success`: Hiển thị đầy đủ bản đồ + danh sách trạm theo chiều, không cắt chữ ở `fontScale = 1.3f`.

---

## 6. Ngoài phạm vi (Out of Scope)
- Chưa xây dựng nội dung màn `StationDetailScreen` đầy đủ (thuộc `TASK-05`; ở task này chỉ đăng ký điều hướng theo `stationId`).
- Không tự sửa giá vé `336` và không tự nội suy hình dạng đường từ dịch vụ ngoài.

---

*Nguồn chuẩn: `docs/tasks/TASK-04B.md`. Mọi chỉnh sửa thực hiện trong file này rồi chạy `.github/scripts/sync-issues.js` để cập nhật Issue #54.*
