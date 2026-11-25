# Đồng bộ giao diện theo Figma

**Trạng thái**: đã có đầy đủ 5 trang (Vòng 1, Vòng 2, Vòng 3) trong file Figma [`TravelGo`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo).

Nguồn chuẩn đối chiếu:
- [`DESIGN-BRIEF.md`](./DESIGN-BRIEF.md) — ràng buộc Material 3 + dynamic color, danh sách màn, dữ liệu mẫu.
- [`WIREFRAMES.md`](./WIREFRAMES.md) — bố cục sơ bộ từng màn, trạng thái bắt buộc.
- [`DELIVERY-PLAN.md`](./DELIVERY-PLAN.md) — 3 vòng giao việc.

---

## Bảng ánh xạ Frame Figma ↔ Compose

| Frame / Section Figma | Màn hình Compose | Task | Ngày cập nhật | Ghi chú lệch |
| --- | --- | --- | --- | --- |
| [`Home-Shell`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-10219) · [`03-Screens/Home-Shell`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-10257) | `MainScaffold` | `TASK-01` | 2026-11-25 | Component gốc `12:10219` dùng đúng token M3 động; các bản thể ở `03-Screens` (`12:10257`) tô cứng gradient `#104b68→#0f7393` và pill `#ff7a00` — code Compose giữ vai trò màu động M3 theo `ADR-0005` / `PRD #18 (FR-72)`, không hardcode hex |
| [`HomeScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-10410) | `HomeScreen` | `TASK-03` | 2026-11-25 | Bản đồ thu nhỏ 200 dp vẽ thật bằng MapLibre/osmdroid (không dùng ảnh tĩnh); không áp màu thương hiệu cố định lên `NavigationBar` |
| [`MapScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-10639) | `MapScreen` | `TASK-03`, `TASK-05` | 2026-11-25 | Bản đồ toàn màn hình dùng tile OpenStreetMap qua MapLibre/osmdroid |
| [`RoutesScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-15337) | `RoutesScreen` | `TASK-04` | 2026-11-25 | |
| [`RouteDetailScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-15490) | `RouteDetailScreen` | `TASK-04` | 2026-11-25 | Hình dạng tuyến vẽ bằng `TravelGoMap` từ `directions.json` |
| [`StationDetailScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-15661) | `StationDetailScreen` | `TASK-05` | 2026-11-25 | |
| [`RouteSearchScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-15719) | `RouteSearchScreen` | `TASK-10` | 2026-11-25 | |
| [`RouteResultsScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-15796) | `RouteResultsScreen` | `TASK-09`, `TASK-10` | 2026-11-25 | |
| [`PlanDetailSheet`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-20779) | `PlanDetailSheet` | `TASK-09`, `TASK-10` | 2026-11-25 | |
| [`FavoritesScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-20820) | `FavoritesScreen` | `TASK-06` | 2026-11-25 | |
| [`PlaceSearchSheet`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-20881) | `PlaceSearchSheet` | `TASK-11` | 2026-11-25 | |
| [`MoreScreen`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-20932) | `MoreScreen` | `TASK-02`, `TASK-12` | 2026-11-25 | |
| [`04-Dialogs`](https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-5827) (`Permission`, `MoveLabel`, `DeletePlace`, `UpdateFailed`) | `AlertDialog` M3 | `TASK-03`, `TASK-06`, `TASK-12` | 2026-11-25 | |

Cột "Ghi chú lệch" ghi những chỗ **code không làm giống Figma** và lý do (thường là do component M3 không hỗ trợ, do ràng buộc `ADR-0005` màu động bắt buộc, hoặc do ràng buộc hiệu năng).

---

## Quy tắc ánh xạ

1. **Màu**: Figma khai báo theo vai trò M3 (`primary`, `surfaceContainerLow`…). Code dùng `MaterialTheme.colorScheme.<vai trò>`. Không chép hex.
2. **Chữ**: Figma dùng style `headlineSmall` (24/32 Regular) / `titleMedium` (16/24 Medium) / `bodyLarge` (16/24 Regular) / `bodyMedium` (14/20 Regular) / `labelSmall` (11/16 Medium). Code dùng `MaterialTheme.typography.<style>`. Không đặt `fontSize` tay.
3. **Khoảng cách**: đọc từ Figma theo nhịp `4 / 8 / 12 / 16 / 24 / 32 dp`. Nếu lệch 1–2 dp, làm tròn về thang chuẩn.
4. **Component**: Figma instance Material 3 → Compose `androidx.compose.material3.*`. Mẫu `App-specific` → composable riêng trong `ui/components/`, ghi tên composable vào annotation Figma.
5. **Icon**: Figma dùng Material Symbols (`Home`, `Map`, `DirectionsBus`, `Menu`…); code dùng `material-icons-extended`. Nếu một icon không có trong bộ extended, đổi sang icon gần nhất **và** ghi vào "Ghi chú lệch".
6. **Trạng thái**: mỗi biến thể trạng thái trong Figma phải có preview `@Preview` tương ứng trong Compose, cùng tên.

---

## Những gì KHÔNG được làm khi đối chiếu Figma

- Không thêm màu thương hiệu để "cho giống Figma" — nếu Figma có palette cố định thì đó là lỗi của Figma so với `ADR-0005` / `PRD FR-72`, ghi nhận vào "Ghi chú lệch".
- Không đổi câu chữ tiếng Việt cho khớp Figma nếu câu đó đã chốt trong `GLOSSARY.md` hoặc trong task — ưu tiên tài liệu nghiệp vụ.
- Không nới tiêu chí nghiệm thu để khớp mockup.

---

## Mục lục Trang Figma (`Iuw6UEDJEkj708uMToYbf4`)

- **Trang `01-Styles`** (Vòng 1 — Vai trò màu, Typography, Spacing, Shape): <https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-5825>
- **Trang `02-Components`** (Vòng 1 — Control gốc M3, `Home-Shell` `12:10219`, Marker, Badge): <https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-5826>
- **Trang `03-Screens`** (Đủ 12 màn Vòng 1–3 + kiểm tra Font scale 1.3 `12:12156`): <https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=0-1>
- **Trang `04-Dialogs`** (Vòng 1–2 — 4 Dialog chuẩn): <https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-5827>
- **Trang `05-Flows`** (Vòng 3 — 3 luồng chính): <https://www.figma.com/design/Iuw6UEDJEkj708uMToYbf4/TravelGo?node-id=12-21029>
