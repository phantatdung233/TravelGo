# Delivery Plan — Giao việc thiết kế Figma theo 3 vòng

**Kèm theo**: [`DESIGN-BRIEF.md`](./DESIGN-BRIEF.md), [`WIREFRAMES.md`](./WIREFRAMES.md)
**Mục đích**: chia việc thiết kế thành 3 vòng để dev không phải chờ, và để người thiết kế không vẽ lại.

Nguyên tắc: **vòng 1 chốt phong cách**, hai vòng sau chỉ nhân bản. Không nhận vòng 2 khi vòng 1 chưa duyệt.

---

## Vòng 1 — Chốt phong cách (quan trọng nhất)

**Mục tiêu**: có bộ Styles + Components + 3 màn lõi để dev bắt đầu code Compose.

| # | Nội dung | Ghi chú |
| --- | --- | --- |
| 1 | Trang `01-Styles` | Vai trò màu M3 (2 bộ dynamic color sáng + tối, 2 mẫu khác nhau), type scale 5 cấp, spacing, shape |
| 2 | Trang `02-Components` | Button, Text field, Search box, NavigationBar, Chip, Badge, marker — đủ biến thể trạng thái |
| 3 | `Home-Shell` | Khung 4 tab |
| 4 | `HomeScreen` | Trang chính + đủ 6 trạng thái |
| 5 | `MapScreen` | Bản đồ + trạm gần + đủ 4 trạng thái |
| 6 | `Dialog-*` (quyền vị trí) | Chỉ 1 dialog mẫu để chốt khuôn |

**Duyệt vòng 1 khi:**
- Dev đọc được khoảng cách, kích thước chữ, vai trò màu mà không cần hỏi.
- Không có hex thương hiệu cố định nào.
- Chữ Việt có dấu đúng ở mọi style, font scale 1.0 và 1.3.
- Trạng thái rỗng và lỗi bản đồ đã có.

---

## Vòng 2 — Nhân bản bố cục danh mục & luồng tìm đường

| # | Nội dung |
| --- | --- |
| 1 | `RoutesScreen` (4 trạng thái) |
| 2 | `RouteDetailScreen` (2 chiều, 1 chiều, giá vé 3 trạng thái, đoạn minh hoạ + toggle) |
| 3 | `StationDetailScreen` (có/không địa chỉ) |
| 4 | `RouteSearchScreen` |
| 5 | `RouteResultsScreen` (3 thẻ + 4 trạng thái lỗi/rỗng) |
| 6 | `Dialog-*` còn lại (chuyển nhãn, xoá, cập nhật lỗi) |

**Duyệt vòng 2 khi**: màn tìm đường có đủ 3 thông điệp rỗng **khác nhau** và bộ xếp hạng; chi tiết tuyến có đủ biến thể dữ liệu xấu.

---

## Vòng 3 — Ba màn điểm nhấn + hoàn thiện

| # | Nội dung |
| --- | --- |
| 1 | `PlanDetailSheet` (4 biến thể phương án) |
| 2 | `FavoritesScreen` (rỗng, có nhãn, dialog chuyển nhãn) |
| 3 | `PlaceSearchSheet` (chưa gõ / đang tìm / có / không kết quả / mất mạng) |
| 4 | `MoreScreen` (phiên bản dữ liệu, ghi công) |
| 5 | Trang `05-Flows` — 3 luồng chính |
| 6 | Polish: nhất quán spacing, icon, nhãn annotation |

**Duyệt vòng 3 khi**: đủ 12 màn + dialog, đạt toàn bộ checklist ở mục 11 của `DESIGN-BRIEF.md`.

---

## Timeline gợi ý theo lịch đồ án

| Vòng | Tuần | Mốc dev tương ứng |
| --- | --- | --- |
| Vòng 1 | 24/11 – 30/11 | Mốc 1 (`TASK-01..03`: khung, dữ liệu, màn chính + bản đồ) |
| Vòng 2 | 01/12 – 14/12 | Mốc 1–2 (`TASK-04..08`: tra cứu, tìm hợp nhất, yêu thích) |
| Vòng 3 | 15/12 – 24/12 | Mốc 2–3 (`TASK-09..12`: tìm đường, tìm địa chỉ, Firebase) |

Vòng 1 phải xong **trước 30/11** thì dev Mốc 1 mới có chuẩn để code giao diện.

---

## Cách phản hồi để tránh lặp vô hạn

1. Mỗi vòng gửi **link Figma có quyền xem**, không gửi ảnh chụp.
2. Mỗi nhận xét ghi theo mẫu: `Màn / Frame → Chỗ nào → Muốn sửa thành gì → Lý do nghiệp vụ`.
3. Nhận xét về màu phải nói **vai trò** (`primary`, `errorContainer`…), không nói "đổi sang xanh đậm".
4. Chỉ **2 lượt sửa** mỗi màn mỗi vòng. Quá 2 lượt → đưa vào danh sách tồn, xử lý vòng sau.
5. Không mở nhận xét mới cho màn đã duyệt; nếu cần đổi, mở một issue riêng.

---

## Mẫu tin nhắn giao việc vòng 1

> Chào bạn, mình gửi bộ tài liệu thiết kế cho TravelGo — app Android tìm đường xe buýt TP.HCM.
>
> Đọc theo thứ tự: `docs/design/DESIGN-BRIEF.md` (mục 0 → mục 7), `docs/design/WIREFRAMES.md` (màn 1, 2, 3), `docs/design/DELIVERY-PLAN.md` (vòng 1).
>
> Nhiệm vụ vòng 1: dựng trang `01-Styles`, `02-Components`, và 3 màn `Home-Shell`, `HomeScreen`, `MapScreen` trong Figma Android 360 × 800 dp.
>
> Ràng buộc cứng: **Material 3 + dynamic color**, không palette thương hiệu cố định; mọi chữ tiếng Việt có dấu; thời gian luôn kèm "(ước tính)"; khoảng cách ghi rõ chim bay hay đi bộ; dùng đúng dữ liệu mẫu ở mục 9 của brief.
>
> Gửi lại link Figma có quyền xem khi xong. Có chỗ nào nghiệp vụ chưa rõ thì hỏi trước, đừng tự thêm tính năng.

---

## Mẫu tin nhắn giao việc vòng 2 và 3

> Vòng 1 đã duyệt. Vòng 2: làm các màn 4 → 9 và 3 dialog còn lại trong `WIREFRAMES.md`, dùng đúng component đã chốt ở vòng 1, không tạo style mới. Mỗi màn phải có đủ các trạng thái ghi trong wireframe (rỗng, không kết quả, dòng có nhãn đặc biệt).
>
> Vòng 3: màn 10, 11, 12 + trang `05-Flows` + polish. Trước khi gửi, tự kiểm theo checklist mục 11 của brief.
