# Wireframes — TravelGo (Android, TP.HCM)

**Kèm theo**: [`DESIGN-BRIEF.md`](./DESIGN-BRIEF.md)
**Mục đích**: khoá bố cục sơ bộ trước khi người thiết kế vẽ Figma, và để dev dùng làm chuẩn bố cục khi code Compose.

> Wireframe dưới đây **không phải thiết kế cuối**. Khi dựng Figma, lấy component gốc trong **Material 3** cho Button, Text Field, Chip, Navigation Bar, Bottom Sheet và Dialog. Giữ hình dáng, padding, kiểu chữ, viền và trạng thái của M3; không dựng control tương đương bằng shape rời. Có thể sắp xếp lại bố cục nếu không bỏ trạng thái/nghiệp vụ đã ghi.

**Quy tắc ghép màn**: khung 4 tab, danh sách, thẻ phương án, marker bản đồ, badge và bottom sheet nghiệp vụ là mẫu giao diện riêng của ứng dụng (`App-specific`) — ghép từ `Card`, `ListItem`, `Icon`, `Divider` của M3, màu lấy từ **vai trò màu** (`primary`, `surfaceContainerLow`, `errorContainer`…), không dùng hex thương hiệu. Chỉ trạng thái dùng màu ngữ nghĩa M3.

Ký hiệu: `[ ]` nút/ô lớn · `( )` dropdown · `< >` ô nhập · `[*]` bắt buộc · `⚠` trạng thái lỗi · `⭐` màn điểm nhấn demo · `🔒` cần quyền

---

## 0. Quy ước áp dụng Material 3

- Khung điện thoại dọc **360 × 800 dp**, `NavigationBar` cao 80 dp → vùng nội dung 720 dp.
- Padding ngang màn 16 dp; khoảng cách giữa khối 12–16 dp; trong khối 8 dp.
- Mọi chữ tiếng Việt có dấu, font **Roboto**.
- Thời gian luôn kèm `(ước tính)`; khoảng cách luôn nêu rõ **chim bay** hoặc **đi bộ**.
- Số tuyến dùng `titleMedium` + `tabular numerals`.
- Chạm tối thiểu 48 × 48 dp; chữ tối thiểu 14 sp.
- Nút chính nằm cuối màn hoặc gắn trong khối; mỗi màn chỉ một nút chính.

---

## 1. `Home-Shell` — Khung chính ⭐

Màn dùng chung cho cả 4 tab.

```
┌─────────────────────────────────────┐
│                                     │
│        VÙNG NỘI DUNG TAB            │
│        (cuộn dọc hoặc bản đồ)       │
│                                     │
├─────────────────────────────────────┤
│ [Trang chính] [Bản đồ] [Tuyến] [Thêm]│
└─────────────────────────────────────┘
```

- `NavigationBar` 4 item, icon `Home` / `Map` / `DirectionBus` / `Menu`.
- Tab đang chọn: icon + nhãn dùng `primary`, có `NavigationBarItem` indicator hình viên.
- Không có `TopAppBar` ở cấp khung; mỗi tab tự vẽ tiêu đề.

**Biến thể**: tab Trang chính / Bản đồ / Tuyến / Thêm đang chọn.

---

## 2. `HomeScreen` — Trang chính ⭐

Tab mặc định khi mở app.

```
┌─────────────────────────────────────┐
│  TravelGo                           │  ← headlineSmall, 16 dp
│                                     │
│  ┌───────────────────────────────┐  │
│  │ ( ) Điểm đi                    │  │  ← OutlinedTextField, icon Place
│  └───────────────────────────────┘  │
│  ┌───────────────────────────────┐  │
│  │ ( ) Điểm đến                   │  │  ← OutlinedTextField, icon Search
│  └───────────────────────────────┘  │
│  [ ⇅ Đảo điểm ]                     │  ← TextButton + SwapVert
│                                     │
│  [ Nhà → Nơi làm việc ]             │  ← AssistChip (chỉ khi đủ 2 nhãn)
│  [ ◎ Gần tôi ]  [ ☆ Yêu thích ]      │  ← AssistChip
│                                     │
│  ┌───────────────────────────────┐  │
│  │                               │  │
│  │        BẢN ĐỒ THU NHỎ         │  │  ← 200 dp, bo 16 dp
│  │      marker trạm gần          │  │
│  │        © OpenStreetMap        │  │  ← labelSmall, góc dưới phải
│  └───────────────────────────────┘  │
│                                     │
│  [            Tìm            ]      │  ← Button, full width, 48 dp
│                                     │
│  Trạm gần bạn                       │  ← titleMedium
│  • Chợ Bến Thành  Cách 120 m (chim bay)│
│  • Bến Thành      Cách 240 m (chim bay)│
└─────────────────────────────────────┘
```

**Trạng thái:**
- **Bình thường**: điểm đi = "Vị trí hiện tại", điểm đến trống → nút **Tìm** disabled.
- **Đủ hai điểm**: nút Tìm bật.
- **Chưa có quyền vị trí**: điểm đi ghi "Vị trí hiện tại" + icon cảnh báo nhỏ, chạm vào mở dialog quyền.
- **Đã lưu đủ Nhà và Nơi làm việc**: hiện chip tương ứng.
- **Chưa đủ nhãn**: chip thay bằng dòng `"Lưu Nhà và Nơi làm việc để tìm một chạm."` + `TextButton "Mở yêu thích"`.
- **Bản đồ lỗi tile**: khối bản đồ hiện nền `surfaceContainerHigh` + `"Chưa tải được bản đồ"` + nút **Thử lại**; phần còn lại vẫn dùng được.

**Annotation**: `"Bản đồ thu nhỏ không tương tác cuộn — chạm để mở tab Bản đồ."`

---

## 3. `MapScreen` — Bản đồ + trạm gần ⭐

```
┌─────────────────────────────────────┐
│                                     │
│         BẢN ĐỒ TOÀN MÀN             │
│    marker trạm, vị trí hiện tại     │
│                                     │
│                  ┌───────┐          │
│                  │ 500 m │          │  ← FilterChip mở rộng bán kính
│                  └───────┘          │
├─────────────────────────────────────┤
│  Trạm gần bạn  (kéo lên ↑)          │  ← bottom sheet 50%
│  ┌───────────────────────────────┐  │
│  │ Chợ Bến Thành                 │  │
│  │ Cách 120 m (chim bay) · 12 tuyến│ │
│  └───────────────────────────────┘  │
│  ┌───────────────────────────────┐  │
│  │ Bến Thành                     │  │
│  │ Cách 240 m (chim bay) · 8 tuyến │ │
│  └───────────────────────────────┘  │
└─────────────────────────────────────┘
```

- Sheet kéo được 3 mức: 25% / 50% / 90%.
- Bộ chọn bán kính: `100 m / 300 m / 500 m / 1000 m` (`SegmentedButton` hoặc `FilterChip`).
- Marker: pin `primary` cho trạm; điểm `Vị trí hiện tại` hình tròn `primary` có viền trắng.

**Trạng thái:**
- **Có trạm trong bán kính**: danh sách như trên.
- **Không có trạm**: `"Không có trạm nào trong bán kính 500 m quanh bạn."` + nút **Tăng bán kính**.
- **Chưa cấp quyền vị trí**: sheet trống + `"Bật quyền vị trí để xem trạm gần bạn."` + nút **Mở cài đặt**; bản đồ vẫn hiển thị toàn thành phố.
- **Đang định vị**: `LinearProgressIndicator` mảnh ở đầu sheet.

---

## 4. `RoutesScreen` — Danh sách tuyến

```
┌─────────────────────────────────────┐
│  Tuyến xe buýt                     │  ← headlineSmall
│  ┌───────────────────────────────┐  │
│  │ 🔍 Tìm tên tuyến hoặc số tuyến │  │
│  └───────────────────────────────┘  │
│  129 tuyến                          │  ← bodyMedium, onSurfaceVariant
│  ┌───────────────────────────────┐  │
│  │ 19   Bến Thành – Suối Tiên    │  │
│  │      7.000đ · 10 – 15 phút     │  │
│  ├───────────────────────────────┤  │
│  │ 20   Bến Thành – Bến xe An Sương│ │
│  │      6.000đ · 12 – 20 phút     │  │
│  ├───────────────────────────────┤  │
│  │ 60-1 Nhánh 1 · …               │  │
│  └───────────────────────────────┘  │
└─────────────────────────────────────┘
```

- Mỗi dòng `ListItem` 72 dp: **RouteNo** (titleMedium, trái, 48 dp), tên tuyến (bodyLarge), dòng phụ giá vé + giãn cách (bodyMedium).
- Tìm không dấu: gõ `ben thah` vẫn ra "Bến Thành".

**Trạng thái:**
- **Bình thường**: danh sách cuộn.
- **Đang tìm**: danh sách lọc trực tiếp khi gõ.
- **Không có kết quả**: `"Không tìm thấy kết quả cho \"ben thah\"."` + `"Thử xoá từ khoá hoặc kiểm tra số tuyến."`.
- **Tuyến Đặc biệt**: nhãn nhỏ `"Không tham gia tìm đường"`.
- **Thiếu giãn cách**: dòng phụ ghi `"Chưa có dữ liệu giãn cách"`.

---

## 5. `RouteDetailScreen` — Chi tiết tuyến ⭐

```
┌─────────────────────────────────────┐
│  ←   Tuyến 19                       │  ← TopAppBar
├─────────────────────────────────────┤
│  Bến Thành – Suối Tiên              │  ← headlineSmall
│  [ Chiều đi ] [ Chiều về ]          │  ← TabRow 2 tab
│                                     │
│  Giá vé        7.000đ               │
│  Giãn cách     10 – 15 phút         │
│  Hoạt động     05:15 – 19:30        │
│                                     │
│  ┌───────────────────────────────┐  │
│  │      HÌNH DẠNG TUYẾN          │  │  ← bản đồ 180 dp
│  │   ────•────•────•────•        │  │  ← nét primary
│  │   ┄┄┄  Đoạn minh hoạ          │  │  ← nét đứt outlineVariant
│  └───────────────────────────────┘  │
│  [ Hiện đoạn minh hoạ ]  ← toggle bật│
│                                     │
│  Danh sách trạm (theo chiều)        │
│  1. Bến Thành                       │
│  2. Nhà hát Thành phố               │
│  3. * Bổ sung từ chiều ngược        │
└─────────────────────────────────────┘
```

**Trạng thái bắt buộc:**
- **Hai chiều**: 2 tab.
- **Một chiều** (`DL01`, `DL02`): 1 tab, **không** có nút tạo chiều ngược.
- **Giá vé**: đủ (`7.000đ`) / thiếu (`"Chưa có dữ liệu giá vé"`) / mâu thuẫn (`336` → `330.000đ` + `errorContainer` dòng `"Dữ liệu giá vé chưa thống nhất"`).
- **Giãn cách thiếu**: `"Chưa có dữ liệu giãn cách"`.
- **Đoạn thiếu hình dạng**: nét đứt + chú thích + toggle tắt được.
- **Trạm suy ra**: `"* Bổ sung từ chiều ngược"` (labelSmall, `onSurfaceVariant`).

---

## 6. `StationDetailScreen` — Chi tiết trạm

```
┌─────────────────────────────────────┐
│  ←   Trạm                           │
├─────────────────────────────────────┤
│  Chợ Bến Thành                      │
│  Lê Lợi, Quận 1                     │
│  Cách 120 m (chim bay)              │
│                                     │
│  [ Chỉ đường đến đây ]              │  ← FilledTonalButton
│                                     │
│  Tuyến đi qua (12)                  │
│  ┌───────────────────────────────┐  │
│  │ 19  Bến Thành – Suối Tiên     │  │
│  ├───────────────────────────────┤  │
│  │ 45  Chợ Lớn – Bến Thành       │  │
│  └───────────────────────────────┘  │
└─────────────────────────────────────┘
```

**Trạng thái**: địa chỉ trống (9 trạm trong dữ liệu) → ẩn dòng địa chỉ, không để khoảng trắng; trạm không có tuyến → `"Chưa có tuyến nào đi qua trạm này."`.

---

## 7. `RouteSearchScreen` — Chọn điểm đi / điểm đến

```
┌─────────────────────────────────────┐
│  ←   Chọn điểm đi                   │
├─────────────────────────────────────┤
│  ┌───────────────────────────────┐  │
│  │ 🔍 Tìm trạm, tuyến, địa điểm   │  │
│  └───────────────────────────────┘  │
│                                     │
│  ◎ Vị trí hiện tại                  │
│  ⇅ Bấm trên bản đồ                  │
│  🔍 Tìm địa chỉ…                    │  ← mở PlaceSearchSheet
│                                     │
│  Nhà — 123 Lê Lợi, Quận 1           │
│  Công ty — 45 Nguyễn Huệ, Quận 1    │
│                                     │
│  Trạm gần bạn                       │
│  • Chợ Bến Thành                    │
└─────────────────────────────────────┘
```

- Cùng một màn cho cả điểm đi và điểm đến, chỉ đổi tiêu đề.
- Mục "Bấm trên bản đồ" mở bản đồ có **ghim hồng cố định ở tâm**, kéo bản đồ để chọn, nút **Chọn điểm này**.
- `(ước tính)` không cần ở màn này.

---

## 8. `RouteResultsScreen` — Kết quả tìm đường ⭐

```
┌─────────────────────────────────────┐
│  ←   Vị trí hiện tại → Suối Tiên    │
│  [ ⇅ Đảo ]                          │
│  Xếp theo: ( Ít chuyển tuyến ) (Nhanh) (Ít đi bộ) │ ← SegmentedButton
├─────────────────────────────────────┤
│  ┌───────────────────────────────┐  │
│  │ ✓ Không chuyển tuyến          │  │  ← thẻ đang chọn: secondaryContainer
│  │   19  Bến Thành → Suối Tiên   │  │
│  │   ≈ 46 phút (ước tính)        │  │  ← titleMedium
│  │   Đi bộ 210 m + 150 m · 7.000đ│  │  ← bodyMedium
│  ├───────────────────────────────┤  │
│  │   1 lần chuyển tuyến          │  │
│  │   30 → 93 tại Bến xe Miền Đông│  │
│  │   ≈ 52 phút (ước tính) · 13.000đ│ │
│  ├───────────────────────────────┤  │
│  │   1 lần chuyển tuyến (đi bộ 180 m)│ │
│  │   ≈ 55 phút (ước tính)        │  │
│  └───────────────────────────────┘  │
├─────────────────────────────────────┤
│      BẢN ĐỒ PHƯƠNG ÁN ĐÃ CHỌN       │  ← 200 dp, vẽ chặng
│   ┄┄ điểm đi · ── xe buýt · ┄┄ đích │
└─────────────────────────────────────┘
```

- Thẻ phương án 88–104 dp, không tô kín; chọn dùng `secondaryContainer` + viền `primary`.
- Chặng đi bộ trong thẻ ghi rõ mét và giây nếu ngắn.

**Trạng thái (bắt buộc vẽ đủ):**
- **Thiếu một đầu**: nút Tìm ở Trang chính disabled; màn này không mở.
- **Đang tìm**: 3 skeleton thẻ + `CircularProgressIndicator` + nút **Huỷ**.
- **Có kết quả**: 3 thẻ, thẻ đầu chọn sẵn.
- **Không có tuyến**: `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."` + nút **Chọn lại**.
- **Quá xa trạm** (đi hoặc đến > 800 m): `"Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền."` + nút **Chọn lại**.
- **Thiếu đường đi bộ**: `"Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại."` + nút **Thử lại**.
- **Không có quyền vị trí**: banner `"Chưa có vị trí hiện tại — chọn điểm đi thủ công."` + **Mở cài đặt**.

---

## 9. `PlanDetailSheet` — Chi tiết phương án

`ModalBottomSheet` cao 70%.

```
┌─────────────────────────────────────┐
│          ══  (kéo)                  │
│  Phương án 1                        │  ← headlineSmall
│  ≈ 46 phút (ước tính) · 7.000đ      │
│  ────────────────────────────────   │
│  ┄ Đi bộ 210 m · ≈ 158 giây         │  ← tertiary, nét đứt
│  ● Bến Thành                        │  ← marker lên (primary)
│  │                                  │
│  🚌 Tuyến 19 — Bến Thành → Suối Tiên │
│  │  12 trạm · ≈ 38 phút (ước tính)  │
│  │                                  │
│  ● Suối Tiên                        │  ← marker xuống (error)
│  ┄ Đi bộ 150 m · ≈ 113 giây         │
│  ════════════════════════════════    │
│  [ Xem trên bản đồ ]                │
└─────────────────────────────────────┘
```

**4 biến thể bắt buộc:**
1. Đi thẳng — 1 chặng xe buýt.
2. 1 lần chuyển tuyến **tại cùng trạm** — chặng nối ghi `"Chuyển tại Bến xe Miền Đông"`.
3. 1 lần chuyển tuyến **phải đi bộ sang trạm khác** — thêm chặng đi bộ 180 m + `"≈ 135 giây"`.
4. Có **đoạn ước tính** (thiếu hình dạng) — chặng có nhãn `"Đoạn minh hoạ"` + `(ước tính)`.

---

## 10. `FavoritesScreen` — Địa điểm yêu thích

```
┌─────────────────────────────────────┐
│  ←   Địa điểm yêu thích             │
├─────────────────────────────────────┤
│  [ + Thêm địa điểm ]                │
│                                     │
│  🏠 Nhà — 123 Lê Lợi, Quận 1  [Nhãn]│
│  💼 Công ty — 45 Nguyễn Huệ   [Nhãn]│
│  🎓 Trường ĐH Bách Khoa        [Nhãn]│
│                                     │
│  Nhãn dành riêng                    │
│  Chỉ một địa điểm được gắn "Nhà"     │
│  và một được gắn "Nơi làm việc".     │
└─────────────────────────────────────┘
```

**Trạng thái:**
- **Rỗng**: `"Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại."` + nút **Thêm địa điểm**.
- **Đã gán nhãn**: chip `Nhà` / `Nơi làm việc` hiện trên dòng.
- **Gán nhãn trùng** → `AlertDialog`: `"Nhà đã được gắn cho 123 Lê Lợi. Chuyển nhãn sang địa điểm này?"` + **Huỷ** / **Chuyển nhãn**.
- **Xoá**: `AlertDialog "Xoá địa điểm này?"`.

---

## 11. `PlaceSearchSheet` — Tìm địa chỉ bằng nút Tìm

```
┌─────────────────────────────────────┐
│          ══  (kéo)                  │
│  Tìm địa chỉ                        │
│  ┌───────────────────────────────┐  │
│  │ <Nhập số nhà, tên đường…>  [Tìm]│
│  └───────────────────────────────┘  │
│  Không tự động tìm khi gõ.          │  ← bodyMedium, onSurfaceVariant
│  ────────────────────────────────   │
│  ○ Chợ Bến Thành                    │
│    Lê Lợi, Quận 1                   │
│  ○ Bưu điện Thành phố               │
│    Công trường Công xã Paris        │
│  ────────────────────────────────   │
│  © OpenStreetMap contributors       │
└─────────────────────────────────────┘
```

**Trạng thái**: chưa gõ gì (`"Nhập địa chỉ rồi bấm Tìm."`) / đang tìm (spinner) / có kết quả / không có kết quả (`"Không tìm thấy địa chỉ phù hợp."`), mất mạng (`"Không kết nối được dịch vụ tìm địa chỉ."` + **Thử lại**).

---

## 12. `MoreScreen` — Thêm

```
┌─────────────────────────────────────┐
│  Thêm                               │
├─────────────────────────────────────┤
│  Giới thiệu TravelGo            ›   │
│  Nguồn dữ liệu                  ›   │
│  Phiên bản dữ liệu              ›   │
│    1.0.0 · Bản nhúng sẵn            │  ← phụ
│  Ghi công OpenStreetMap         ›   │
│  Điều khoản sử dụng dịch vụ     ›   │
└─────────────────────────────────────┘
```

- **Phiên bản dữ liệu** hiện `129 tuyến · 256 chiều · 4.343 trạm`, nguồn `"Bản nhúng sẵn"` hoặc `"Cập nhật từ xa (dd/MM/yyyy)"`, nút **Kiểm tra cập nhật**.
- **Ghi công**: `© OpenStreetMap contributors`, dịch vụ đường đi bộ, dịch vụ tìm địa chỉ.

---

## 13. Các dialog dùng chung

| Dialog | Tiêu đề | Nội dung | Nút |
| --- | --- | --- | --- |
| Bật quyền vị trí | `"Bật quyền vị trí"` | `"TravelGo dùng vị trí để tìm trạm gần bạn. Bạn vẫn chọn điểm thủ công được khi từ chối."` | **Để sau** / **Mở cài đặt** |
| Chuyển nhãn | `"Chuyển nhãn địa điểm"` | `"Nhà đã gắn cho <tên cũ>. Chuyển sang <tên mới>?"` | **Huỷ** / **Chuyển nhãn** |
| Xoá địa điểm | `"Xoá địa điểm này?"` | `"<tên> sẽ bị xoá khỏi danh sách yêu thích."` | **Huỷ** / **Xoá** (màu `error`) |
| Cập nhật dữ liệu lỗi | `"Không cập nhật được dữ liệu"` | `"Dữ liệu tải về không hợp lệ. TravelGo tiếp tục dùng bản đang có."` | **Đóng** |

Mọi dialog dùng `AlertDialog` M3, tiêu đề `titleMedium`, nội dung `bodyMedium`, nút phải là hành động chính.
