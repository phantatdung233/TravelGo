# Đồng bộ giao diện theo Figma

**Trạng thái**: chưa có file Figma — tài liệu này để trống có chủ đích và sẽ được điền khi người thiết kế gửi link vòng 1.

Nguồn chuẩn hiện tại:
- [`DESIGN-BRIEF.md`](./DESIGN-BRIEF.md) — ràng buộc Material 3 + dynamic color, danh sách màn, dữ liệu mẫu.
- [`WIREFRAMES.md`](./WIREFRAMES.md) — bố cục sơ bộ từng màn, trạng thái bắt buộc.
- [`DELIVERY-PLAN.md`](./DELIVERY-PLAN.md) — 3 vòng giao việc.

---

## Cách điền khi có Figma

Khi nhận link Figma (quyền xem), ghi vào bảng dưới **đúng một dòng cho mỗi frame** đã duyệt:

| Frame Figma | Màn hình Compose | Task | Ngày duyệt | Ghi chú lệch |
| --- | --- | --- | --- | --- |
| `Home-Shell` | `MainScaffold` | `TASK-01` | | |
| `HomeScreen` | `HomeScreen` | `TASK-02` | | |
| `MapScreen` | `MapScreen` | `TASK-05` | | |
| `RoutesScreen` | `RoutesScreen` | `TASK-04` | | |
| `RouteDetailScreen` | `RouteDetailScreen` | `TASK-04` | | |
| `StationDetailScreen` | `StationDetailScreen` | `TASK-05` | | |
| `RouteSearchScreen` | `RouteSearchScreen` | `TASK-10` | | |
| `RouteResultsScreen` | `RouteResultsScreen` | `TASK-09` | | |
| `PlanDetailSheet` | `PlanDetailSheet` | `TASK-09` | | |
| `FavoritesScreen` | `FavoritesScreen` | `TASK-06` | | |
| `PlaceSearchSheet` | `PlaceSearchSheet` | `TASK-11` | | |
| `MoreScreen` | `MoreScreen` | `TASK-12` | | |

Cột "Ghi chú lệch" ghi những chỗ **code không làm giống Figma** và lý do (thường là do component M3 không hỗ trợ, hoặc do ràng buộc hiệu năng). Ví dụ: `"Bản đồ vẽ bằng MapLibre, không dùng ảnh tĩnh như Figma"`.

---

## Quy tắc ánh xạ

1. **Màu**: Figma khai báo theo vai trò M3 (`primary`, `surfaceContainerLow`…). Code dùng `MaterialTheme.colorScheme.<vai trò>`. Không chép hex.
2. **Chữ**: Figma dùng style `headlineSmall`/`titleMedium`/`bodyLarge`/`bodyMedium`/`labelSmall`. Code dùng `MaterialTheme.typography.<style>`. Không đặt `fontSize` tay.
3. **Khoảng cách**: đọc từ Figma theo bội số 4. Nếu lệch 1–2 dp, làm tròn về thang 4/8/12/16/24.
4. **Component**: Figma instance Material 3 → Compose `androidx.compose.material3.*`. Mẫu `App-specific` → composable riêng trong `ui/components/`, ghi tên composable vào annotation Figma.
5. **Icon**: Figma dùng Material Symbols; code dùng `material-icons-extended`. Nếu một icon không có trong bộ extended, đổi sang icon gần nhất **và** ghi vào "Ghi chú lệch".
6. **Trạng thái**: mỗi biến thể trạng thái trong Figma phải có preview `@Preview` tương ứng trong Compose, cùng tên.

---

## Những gì KHÔNG được làm khi đối chiếu Figma

- Không thêm màu thương hiệu để "cho giống Figma" — nếu Figma có palette cố định thì đó là lỗi của Figma, báo lại để sửa.
- Không đổi câu chữ tiếng Việt cho khớp Figma nếu câu đó đã chốt trong `GLOSSARY.md` hoặc trong task — sửa Figma theo tài liệu.
- Không nới tiêu chí nghiệm thu để khớp mockup.

---

## Mục lục Frame ↔ Task (cập nhật khi có link)

- Link Figma vòng 1: _(chưa có)_
- Link Figma vòng 2: _(chưa có)_
- Link Figma vòng 3: _(chưa có)_
