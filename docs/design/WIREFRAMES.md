# Wireframes — TravelGo (Android, TP.HCM)

**Kèm theo**: [`DESIGN-BRIEF.md`](./DESIGN-BRIEF.md)
**Mục đích**: khoá bố cục sơ bộ trước khi người thiết kế vẽ Figma, và để dev dùng làm chuẩn bố cục khi code Compose.

> Wireframe dưới đây **không phải thiết kế cuối**. Khi dựng Figma, lấy component gốc trong **Material 3** cho Button, Text Field, Chip, Navigation Bar, Bottom Sheet và Dialog. Giữ hình dáng, padding, kiểu chữ, viền và trạng thái của M3; không dựng control tương đương bằng shape rời. Có thể sắp xếp lại bố cục nếu không bỏ trạng thái/nghiệp vụ đã ghi.

**Quy tắc ghép màn**: khung 4 tab, danh sách, thẻ phương án, marker bản đồ, badge và bottom sheet nghiệp vụ là mẫu giao diện riêng của ứng dụng (`App-specific`) — ghép từ `Card`, `ListItem`, `Icon`, `Divider` của M3, màu lấy từ **vai trò màu** (`primary`, `surfaceContainerLow`, `errorContainer`…), không dùng hex thương hiệu. Chỉ trạng thái dùng màu ngữ nghĩa M3.

---

## 0. Quy ước vẽ sơ đồ

### 0.1 Lưới ký tự (bắt buộc khi sửa file này)

Mọi sơ đồ dùng **một khung giá trị cố định**, để cột phải luôn thẳng:

| Quy ước | Giá trị |
| --- | --- |
| Khung trong | 34 ô giữa `│` và `│` |
| Độ rộng màn (gồm 2 viền) | **36 ô** |
| Lề nội dung trong màn | 2 ô trái + 2 ô phải → vùng nội dung **30 ô** |
| Khung con lồng trong nội dung | 30 ô (thụt 1 ô so với lề để vẽ `┌ ┐`) |
| Mọi ký tự | **1 ô** — dùng ký tự ASCII hoặc Unicode độ rộng hẹp (─ │ ┌ ┐ └ ┘ ├ ┤ ┬ ┴ ┼ ═ ║ ▲ ▼ ● ○ ◎ • › ← ↑ ↓ → ⇅ ≈ ✓ ⚠ ★ ☆ ≡ ⋮ ─ ▸) |
| **Cấm** | Emoji (`🏠 🚌 🎓 🔍 💼`), chữ Hán/Nhật, ký tự full-width — mỗi ký tự đó rộng 2 ô làm lệch cả cột |
| Icon trong sơ đồ | Ghi **tên icon Material** bằng chữ: `[icon Home]`, `[icon Place]` |
| Chú thích | Đặt **sau** `│` phải, cách 2 dấu cách bằng `←`; không viết chú thích bên trong khung |
| Đường kẻ ngang | Kéo đủ `─` tới mép phải, không để hở |
| Tối đa ký tự | Nội dung 30 ô ≈ **27 ký tự**; quá thì xuống dòng, **không** nới rộng khung |

Kiểm tra bằng script (chạy trước khi commit bất kỳ thay đổi nào):

```bash
python3 - <<'PY'
import re, sys
src = open('docs/design/WIREFRAMES.md', encoding='utf-8').read()
bad = 0
for n, block in enumerate(re.findall(r'```\n(.*?)```', src, re.S), 1):
    for i, line in enumerate(block.rstrip('\n').split('\n'), 1):
        dw = sum(2 if ord(c) > 0x1100 else 1 for c in line)
        if '│' in line and dw != 36:
            print(f'  khối {n} dòng {i}: rộng {dw} ô -> {line}'); bad += 1
        if re.search(r'[\U0001F300-\U0001FAFF\u2600-\u27BF\uFE0F]', line):
            print(f'  khối {n} dòng {i}: có emoji -> {line}'); bad += 1
print('LỆCH' if bad else 'OK: mọi khung đúng 36 ô, không có emoji')
sys.exit(1 if bad else 0)
PY
```

### 0.2 Thang kích thước (dp)

Điện thoại tham chiếu **360 × 800 dp**.

| Thành phần | Chiều cao |
| --- | --- |
| `TopAppBar` (màn con) | 64 |
| Vùng nội dung (không có TopAppBar) | 720 (có `NavigationBar`) / 736 (màn con) |
| `NavigationBar` | 80 |
| `ListItem` một dòng | 56 |
| `ListItem` hai dòng | 72 |
| Thẻ phương án | 96 (không chọn) / 104 (đang chọn) |
| `Button` / `OutlinedTextField` (đã có nhãn) | 48 / 56 |
| `FilterChip` / `AssistChip` | 32 |
| Bản đồ thu nhỏ Trang chính | 200 |
| Bản đồ trong chi tiết tuyến | 180 |
| Bản đồ phương án (kết quả) | 200 |
| `ModalBottomSheet` chi tiết phương án | 70% = 504 |
| Đáy an toàn (gesture bar) | 24 |

### 0.3 Ký hiệu

| Ký hiệu | Nghĩa |
| --- | --- |
| `[ ]` | Nút / ô chạm lớn (Button, FilledTonalButton, TextButton) |
| `( )` | Dropdown / SegmentedButton một lựa chọn |
| `< >` | Ô nhập liệu |
| `[x]` / `[x●─]` | Switch bật / tắt |
| `[*]` | Bắt buộc nhập |
| `⚠` | Trạng thái lỗi / cảnh báo dữ liệu |
| `⭐` | Màn điểm nhấn demo |
| `▲` / `▼` | Tay kéo bottom sheet / nút mở rộng |
| `⋮` | Menu tràn |
| `[Nhãn]` | Chip nhãn dán trên dòng danh sách |

---

## 1. `Home-Shell` — Khung chính ⭐

Màn dùng chung cho cả 4 tab. Vẽ **một lần** thành component, các màn khác dùng instance.

```
┌──────────────────────────────────┐
│                                  │
│      VÙNG NỘI DUNG TAB           │
│   (cuộn dọc hoặc bản đồ)         │
│                                  │
│                                  │
├──────────────────────────────────┤
│ [icon Home]  [icon Map]  [icon DirectionBus]  [icon Menu] │
│ Trang chính  Bản đồ      Tuyến        Thêm    │
└──────────────────────────────────┘
```

- `NavigationBar` cao 80 dp, 4 `NavigationBarItem` chia đều 90 dp.
- Item đang chọn: pill `primaryContainer` sau icon (32 × 16 dp), icon + nhãn `primary`, nhãn `labelMedium`.
- Item không chọn: icon `onSurfaceVariant`, nhãn `onSurfaceVariant`.
- **Không** có `TopAppBar` ở cấp khung — mỗi tab tự vẽ tiêu đề.
- Không dùng `NavigationRail`/`NavigationDrawer` (chỉ điện thoại dọc).

**Biến thể bắt buộc**: 4 frame, mỗi frame một tab đang chọn.
**Annotation**: `"Thứ tự tab cố định — không thêm tab thứ năm."`

---

## 2. `HomeScreen` — Trang chính ⭐

Tab mặc định khi mở app. Chỉ một nút chính là **Tìm**.

```
┌──────────────────────────────────┐
│ TravelGo                         │
│                                  │
│ ┌──────────────────────────────┐ │
│ │ [icon Place]  Điểm đi        │ │
│ │               Vị trí hiện tại│ │
│ └──────────────────────────────┘ │
│ ┌──────────────────────────────┐ │
│ │ [icon Search] Điểm đến       │ │
│ │               Chọn điểm đến  │ │
│ └──────────────────────────────┘ │
│                                  │
│ [icon SwapVert] Đảo điểm         │
│                                  │
│ (Nhà → Nơi làm việc)  (Gần tôi)  │
│                                  │
│ ┌──────────────────────────────┐ │
│ │                              │ │
│ │        BẢN ĐỒ THU NHỎ        │ │
│ │      [icon Place] trạm gần   │ │
│ │                              │ │
│ │            © OpenStreetMap   │ │
│ └──────────────────────────────┘ │
│                                  │
│ [            Tìm             ]   │
│                                  │
│ Trạm gần bạn                     │
│ ──────────────────────────────── │
│ Chợ Bến Thành                  › │
│ Cách 120 m (chim bay)            │
│ ──────────────────────────────── │
│ Bến Thành                      › │
│ Cách 240 m (chim bay)            │
│                                  │
├──────────────────────────────────┤
│ [icon Home]  [icon Map]  [icon DirectionBus]  [icon Menu] │
│ Trang chính  Bản đồ      Tuyến        Thêm    │
└──────────────────────────────────┘
```

**Kích thước:** tiêu đề `headlineSmall` ở 16 dp; hai ô nhập cách nhau 12 dp; khối chip cách 12 dp; bản đồ 200 dp, bo 16 dp; nút **Tìm** 48 dp, full width; danh sách trạm bắt đầu ở 16 dp.

**Hai ô điểm đi / điểm đến:** `OutlinedTextField` có nhãn nổi (label float), không dùng placeholder rỗng. Ô điểm đến có `trailingIcon` `[icon Clear]` khi đã có giá trị.

**Trạng thái bắt buộc (6 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `HomeScreen/Default` | Điểm đi `Vị trí hiện tại`, điểm đến trống, nút **Tìm** disabled |
| B | `HomeScreen/Ready` | Đủ hai điểm, nút **Tìm** bật, bản đồ có marker |
| C | `HomeScreen/NoLocation` | Điểm đi `Vị trí hiện tại ⚠ Chưa có quyền`, chạm mở dialog quyền |
| D | `HomeScreen/HasLabels` | Có chip `Nhà → Nơi làm việc` |
| E | `HomeScreen/NoLabels` | Chip thay bằng dòng `Lưu Nhà và Nơi làm việc để tìm một chạm.` + `[ Mở yêu thích ]` |
| F | `HomeScreen/MapError` | Khối bản đồ nền `surfaceContainerHigh` + `Chưa tải được bản đồ` + `[ Thử lại ]`; phần trên vẫn dùng được |

**Annotation**: `"Bản đồ thu nhỏ là ảnh tĩnh, không cuộn được — chạm mở tab Bản đồ."`
**Annotation**: `"Nút Tìm không bao giờ bị ẩn, chỉ chuyển disabled."`

---

## 3. `MapScreen` — Bản đồ + trạm gần ⭐

Bản đồ toàn màn, bottom sheet kéo được che 50% dưới.

```
┌──────────────────────────────────┐
│ ┌──────────┐                     │
│ │ Đang dùng│                     │
│ │ vị trí   │     BẢN ĐỒ          │
│ │ hiện tại │   marker trạm       │
│ └──────────┘   ◎ vị trí hiện tại │
│                                  │
│                     (500 m ▼)    │
│                                  │
├──────────────────────────────────┤
│               ▲                  │
│ Trạm gần bạn        (kéo lên ▼)  │
│ ──────────────────────────────── │
│ Chợ Bến Thành                  › │
│ Cách 120 m (chim bay)            │
│ 12 tuyến                         │
│ ──────────────────────────────── │
│ Bến Thành                      › │
│ Cách 240 m (chim bay)            │
│ 8 tuyến                          │
│ ──────────────────────────────── │
│ Công viên 23/9                 › │
│ Cách 460 m (chim bay)            │
│ 5 tuyến                          │
│                                  │
├──────────────────────────────────┤
│ [icon Home]  [icon Map]  [icon DirectionBus]  [icon Menu] │
│ Trang chính  Bản đồ      Tuyến        Thêm    │
└──────────────────────────────────┘
```

**Kích thước:** sheet mở mặc định ở 50% (360 dp); kéo lên 90%; kéo xuống 25% (chỉ còn tiêu đề). `FilterChip` bán kính đặt 16 dp trên sheet, góc phải.

**Marker bản đồ:**

| Đối tượng | Hình | Màu |
| --- | --- | --- |
| Trạm thường | Pin 28 dp, chấm trắng giữa | `primary` |
| Trạm đang chọn | Pin 36 dp + bóng đổ | `primary` |
| Vị trí hiện tại | Chấm tròn 20 dp, viền trắng 3 dp | `primary` |

**Bộ chọn bán kính:** `FilterChip` mở `DropdownMenu` 4 mục `100 m / 300 m / 500 m / 1000 m`; mục đang chọn có dấu ✓.

**Trạng thái bắt buộc (4 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `MapScreen/Default` | Có quyền vị trí, có trạm trong 500 m |
| B | `MapScreen/NoStations` | `Không có trạm nào trong bán kính 500 m quanh bạn.` + `[ Tăng bán kính ]` |
| C | `MapScreen/NoPermission` | Sheet trống + `Bật quyền vị trí để xem trạm gần bạn.` + `[ Mở cài đặt ]`; bản đồ vẫn hiện toàn thành phố |
| D | `MapScreen/Locating` | `LinearProgressIndicator` 4 dp đầu sheet + `Đang xác định vị trí…` |

**Annotation**: `"Danh sách là khoảng cách CHIM BAY, không phải đi bộ — luôn ghi '(chim bay)'."`

---

## 4. `RoutesScreen` — Danh sách tuyến

```
┌──────────────────────────────────┐
│ Tuyến xe buýt                    │
│                                  │
│ ┌──────────────────────────────┐ │
│ │ [icon Search] Tìm tuyến      │ │
│ └──────────────────────────────┘ │
│ 129 tuyến                        │
│ ──────────────────────────────── │
│ 19   Bến Thành – Suối Tiên       │
│      7.000đ · 10 – 15 phút       │
│ ──────────────────────────────── │
│ 20   Bến Thành – Bến xe An Sương │
│      6.000đ · 12 – 20 phút       │
│ ──────────────────────────────── │
│ 60-1 Nhánh 1 · Ngã tư Bình Triệu │
│      6.000đ · Chưa có giãn cách  │
│ ──────────────────────────────── │
│ D2   Đại học Quốc gia – Suối Tiên│
│      Không tham gia tìm đường    │
│                                  │
├──────────────────────────────────┤
│ [icon Home]  [icon Map]  [icon DirectionBus]  [icon Menu] │
│ Trang chính  Bản đồ      Tuyến        Thêm    │
└──────────────────────────────────┘
```

**Dòng `ListItem` 72 dp:** `leadingContent` = `RouteNo` (`titleMedium`, 48 dp, `tabular numerals`); nội dung = tên tuyến (`bodyLarge`, tối đa 1 dòng, cắt `…`) + dòng phụ `bodyMedium` = `giá vé · giãn cách`; `trailingContent` = `[icon ChevronRight]`.

**Trạng thái bắt buộc (4 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `RoutesScreen/Default` | 129 tuyến, dòng có đủ dữ liệu |
| B | `RoutesScreen/Typing` | Đang gõ `ben thah`, danh sách lọc còn `Bến Thành – Suối Tiên`, `Bến Thành – Bến xe An Sương` |
| C | `RoutesScreen/NoResult` | `Không tìm thấy kết quả cho "ben thah".` + `Thử xoá từ khoá hoặc kiểm tra số tuyến.` |
| D | `RoutesScreen/BadData` | Dòng `60-1` thiếu giãn cách, dòng `D2` là tuyến **Đặc biệt** |

**Annotation**: `"Tìm không dấu: 'ben thah' phải ra 'Bến Thành'."`
**Annotation**: `"Nhãn 'Không tham gia tìm đường' chỉ nằm ở tuyến Đặc biệt."`

---

## 5. `RouteDetailScreen` — Chi tiết tuyến ⭐

```
┌──────────────────────────────────┐
│ ←  Tuyến 19                    ⋮ │
├──────────────────────────────────┤
│ Bến Thành – Suối Tiên            │
│                                  │
│ ┌──────────────┐┌──────────────┐ │
│ │   Chiều đi   ││   Chiều về   │ │
│ └──────────────┘└──────────────┘ │
│ ───────────────                  │
│                                  │
│ Giá vé          7.000đ           │
│ Giãn cách       10 – 15 phút     │
│ Hoạt động       05:15 – 19:30    │
│                                  │
│ ┌──────────────────────────────┐ │
│ │                              │ │
│ │      HÌNH DẠNG TUYẾN         │ │
│ │      ●──────●──────●         │ │
│ │      Đoạn minh hoạ ┈┈┈┈●     │ │
│ │                              │ │
│ └──────────────────────────────┘ │
│ Hiện đoạn minh hoạ          [●─] │
│                                  │
│ Danh sách trạm (theo chiều)      │
│ ──────────────────────────────── │
│ 1   Bến Thành                    │
│ ──────────────────────────────── │
│ 2   Nhà hát Thành phố            │
│ ──────────────────────────────── │
│ 3   Chợ Bến Thành                │
│     * Bổ sung từ chiều ngược     │
│ ──────────────────────────────── │
│ 4   Suối Tiên                    │
│                                  │
└──────────────────────────────────┘
```

**Kích thước:** `TopAppBar` 64 dp; `TabRow` 48 dp; bảng thông tin 3 dòng 32 dp; bản đồ 180 dp bo 16 dp; toggle cao 48 dp; danh sách trạm `ListItem` 56 dp (72 dp nếu có nhãn phụ).

**`TopAppBar`**: `navigationIcon` `[icon ArrowBack]`, tiêu đề `Tuyến {RouteNo}`, `⋮` mở `DropdownMenu` (`Ghim lên đầu`, `Sao chép số tuyến`).

**Hình dạng tuyến**: chặng thường nét liền 4 dp `primary`; đoạn thiếu hình dạng nét đứt 3 dp `outlineVariant` + icon `[icon Warning]` nhỏ ở đầu đoạn.

**Trạng thái bắt buộc (6 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `RouteDetail/TwoWay` | 2 tab, giá vé đủ, đủ hình dạng |
| B | `RouteDetail/OneWay` | `DL01` / `DL02`, **1 tab duy nhất**, không có nút tạo chiều ngược |
| C | `RouteDetail/NoFare` | `DL02`: `Chưa có dữ liệu giá vé` |
| D | `RouteDetail/FareConflict` | `336`: `330.000đ` + dòng `⚠ Dữ liệu giá vé chưa thống nhất` nền `errorContainer` |
| E | `RouteDetail/NoHeadway` | `62-4`: `Chưa có dữ liệu giãn cách` |
| F | `RouteDetail/MissingShape` | Nét đứt + chú thích `Đoạn minh hoạ — chưa có hình dạng đường` + toggle bật |

**Annotation**: `"Tuyến một chiều là bình thường — không vẽ tab thứ hai, không vẽ nút 'xem chiều ngược'."`
**Annotation**: `"Đoạn minh hoạ KHÔNG được vẽ như đường thật, luôn có toggle tắt."`

---

## 6. `StationDetailScreen` — Chi tiết trạm

```
┌──────────────────────────────────┐
│ ←  Trạm                          │
├──────────────────────────────────┤
│ Chợ Bến Thành                    │
│ Lê Lợi, Quận 1                   │
│ Cách 120 m (chim bay)            │
│                                  │
│ [icon Directions] Chỉ đường      │
│ [icon Star] Lưu vào yêu thích    │
│                                  │
│ Tuyến đi qua (12)                │
│ ──────────────────────────────── │
│ 19   Bến Thành – Suối Tiên     › │
│ ──────────────────────────────── │
│ 45   Chợ Lớn – Bến Thành       › │
│ ──────────────────────────────── │
│ 93   Bến xe Miền Đông – Suối Tiên│
│                                  │
└──────────────────────────────────┘
```

**Trạng thái bắt buộc (3 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `StationDetail/Default` | Đủ tên, địa chỉ, khoảng cách, 12 tuyến |
| B | `StationDetail/NoAddress` | Ẩn hẳn dòng địa chỉ (9 trạm trong dữ liệu trống), **không** để khoảng trắng thay thế |
| C | `StationDetail/NoRoutes` | `Chưa có tuyến nào đi qua trạm này.` |

**Annotation**: `"Không có ảnh trạm, không có đánh giá, không có giờ xe tới."`

---

## 7. `RouteSearchScreen` — Chọn điểm đi / điểm đến

Dùng cho cả hai vai trò, chỉ đổi tiêu đề và nội dung gợi ý.

```
┌──────────────────────────────────┐
│ ←  Chọn điểm đi                  │
├──────────────────────────────────┤
│ ┌──────────────────────────────┐ │
│ │ [icon Search] Tìm trạm, địa  │ │
│ │               điểm, tuyến    │ │
│ └──────────────────────────────┘ │
│ ──────────────────────────────── │
│ [icon MyLocation] Vị trí hiện tại│
│ ──────────────────────────────── │
│ [icon Map] Bấm trên bản đồ       │
│ ──────────────────────────────── │
│ [icon Place] Tìm địa chỉ...      │
│ ──────────────────────────────── │
│ Nhà — 123 Lê Lợi, Quận 1         │
│ Công ty — 45 Nguyễn Huệ, Quận 1  │
│ ──────────────────────────────── │
│ Trạm gần bạn                     │
│ Chợ Bến Thành  Cách 120 m        │
│ Bến Thành      Cách 240 m        │
│                                  │
└──────────────────────────────────┘
```

**Ba mục cố định đầu danh sách** (luôn hiện, không phụ thuộc tìm kiếm): `Vị trí hiện tại`, `Bấm trên bản đồ`, `Tìm địa chỉ…`.

**Chế độ "Bấm trên bản đồ":** mở bản đồ toàn màn với **ghim cố định ở tâm màn hình** (ghim hồng 40 dp, không kéo được — kéo bản đồ), bên dưới hiện địa chỉ gần nhất + `[ Chọn điểm này ]`.

**Trạng thái bắt buộc (3 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `RouteSearch/Default` | Như trên |
| B | `RouteSearch/PinOnMap` | Bản đồ + ghim tâm + địa chỉ + `[ Chọn điểm này ]` |
| C | `RouteSearch/NoResult` | `Không tìm thấy trạm hoặc địa điểm phù hợp.` |

---

## 8. `RouteResultsScreen` — Kết quả tìm đường ⭐

Màn quan trọng nhất của bản demo.

```
┌──────────────────────────────────┐
│ ←  Vị trí hiện tại → Suối Tiên   │
│                                  │
│ [icon SwapVert] Đảo điểm         │
│                                  │
│ (Ít chuyển tuyến)(Nhanh)(Ít bộ)  │
│ ──────────────────────────────── │
│ ┌──────────────────────────────┐ │
│ │ ✓ Không chuyển tuyến         │ │
│ │   19  Bến Thành → Suối Tiên  │ │
│ │   ≈ 46 phút (ước tính)       │ │
│ │   Đi bộ 210 m + 150 m        │ │
│ │   7.000đ                     │ │
│ ├──────────────────────────────┤ │
│ │   1 lần chuyển tuyến         │ │
│ │   30 → 93 tại Bến xe Miền    │ │
│ │   Đông                       │ │
│ │   ≈ 52 phút (ước tính)       │ │
│ │   13.000đ                    │ │
│ ├──────────────────────────────┤ │
│ │   1 lần chuyển tuyến         │ │
│ │   đi bộ 180 m sang trạm khác │ │
│ │   ≈ 55 phút (ước tính)       │ │
│ │   13.000đ                    │ │
│ └──────────────────────────────┘ │
│                                  │
├──────────────────────────────────┤
│   BẢN ĐỒ PHƯƠNG ÁN ĐÃ CHỌN      │
│   ┈┈ điểm đi  ── xe buýt  ┈┈ đích│
│                                  │
└──────────────────────────────────┘
```

**Kích thước:** tiêu đề 2 dòng tối đa 56 dp; `SegmentedButton` 40 dp; thẻ phương án 96/104 dp, cách nhau 8 dp; bản đồ phương án 200 dp dính đáy, **không cuộn** (danh sách cuộn phía trên).

**Thẻ phương án:**

| Phần | Style | Nội dung |
| --- | --- | --- |
| Dòng 1 | `labelLarge` | `✓ Không chuyển tuyến` / `1 lần chuyển tuyến` |
| Dòng 2 | `titleMedium` | Dãy `RouteNo` + `tên điểm lên → tên điểm xuống` |
| Dòng 3 | `titleMedium` | `≈ {n} phút (ước tính)` |
| Dòng 4 | `bodyMedium` | `Đi bộ {a} m + {b} m` |
| Dòng 5 | `bodyMedium` | Giá vé 1 trong 3 nhánh |

Thẻ đang chọn: nền `secondaryContainer`, viền `primary` 2 dp, dấu ✓.

**Trạng thái bắt buộc (5 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `RouteResults/List` | 3 thẻ, thẻ 1 đang chọn, bản đồ vẽ phương án 1 |
| B | `RouteResults/Loading` | 3 skeleton thẻ + `[ Huỷ ]`; danh sách cũ đã ẩn |
| C | `RouteResults/NoRoute` | `Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến.` + `[ Chọn lại ]` |
| D | `RouteResults/TooFar` | `Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền.` + `[ Chọn lại ]`; biến thể thứ hai cho điểm đến |
| E | `RouteResults/WalkUnavailable` | `Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại.` + `[ Thử lại ]` |

**Annotation**: `"Ba thông điệp rỗng KHÁC NHAU — không được gộp."`
**Annotation**: `"Không bao giờ ghi 'nhanh nhất'; mọi thời gian có '(ước tính)'."`
**Annotation**: `"Không có quyền vị trí: banner 'Chưa có vị trí hiện tại — chọn điểm đi thủ công.' + [ Mở cài đặt ]."`

---

## 9. `PlanDetailSheet` — Chi tiết phương án

`ModalBottomSheet` cao 70% (504 dp), nền `surfaceContainerLow`, bo trên 28 dp.

```
┌──────────────────────────────────┐
│              ═══                 │
│ Phương án 1                      │
│ ≈ 46 phút (ước tính) · 7.000đ    │
│ ──────────────────────────────── │
│ ┈ Đi bộ 210 m · ≈ 158 giây       │
│ ● Bến Thành                      │
│ │                                │
│ │ [icon DirectionBus] Tuyến 19   │
│ │ Bến Thành → Suối Tiên          │
│ │ 12 trạm · ≈ 38 phút (ước tính) │
│ │                                │
│ ● Suối Tiên                      │
│ ┈ Đi bộ 150 m · ≈ 113 giây       │
│ ════════════════════════════════ │
│ [      Xem trên bản đồ        ]  │
└──────────────────────────────────┘
```

**Thành phần timeline chặng** — dùng chung cho 4 biến thể:

| Ký hiệu | Nghĩa | Màu |
| --- | --- | --- |
| `┈` | Chặng đi bộ | `tertiary`, nét đứt, icon `[icon DirectionsWalk]` |
| `|` | Nối trạm trong cùng tuyến | `outlineVariant` 2 dp |
| `●` | Trạm lên | `primary`, 12 dp |
| `●` | Trạm xuống | `error`, 12 dp |
| `[icon SwapVert]` | Trạm chuyển tuyến | `secondary`, 12 dp |
| `[icon Warning]` + `Đoạn minh hoạ` | Đoạn thiếu hình dạng | `outlineVariant` |

**Trạng thái bắt buộc (4 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `PlanDetail/Direct` | 1 chặng xe buýt, 2 chặng đi bộ |
| B | `PlanDetail/TransferSameStation` | `Chuyển tại Bến xe Miền Đông` — không có chặng đi bộ giữa hai tuyến |
| C | `PlanDetail/TransferWalk` | `Đi bộ 180 m sang trạm Bến xe Miền Đông (chiều về) · ≈ 135 giây` |
| D | `PlanDetail/ApproxSegment` | Chặng có nhãn `Đoạn minh hoạ` + `(ước tính)` |

**Annotation**: `"Chuyển tuyến tối đa 1 lần — timeline không bao giờ có 2 khối chuyển."`

---

## 10. `FavoritesScreen` — Địa điểm yêu thích

```
┌──────────────────────────────────┐
│ ←  Địa điểm yêu thích            │
├──────────────────────────────────┤
│ [icon Add] Thêm địa điểm         │
│ ──────────────────────────────── │
│ [icon Home] Nhà            [Nhà] │
│ 123 Lê Lợi, Quận 1               │
│ ──────────────────────────────── │
│ [icon Work] Công ty             │
│ [Nơi làm việc]                   │
│ 45 Nguyễn Huệ, Quận 1            │
│ ──────────────────────────────── │
│ [icon School] Trường ĐH Bách Khoa│
│ [Trường học]                     │
│ ──────────────────────────────── │
│ Nhãn dành riêng                  │
│ Chỉ một địa điểm được gắn "Nhà"  │
│ và một được gắn "Nơi làm việc".  │
└──────────────────────────────────┘
```

**Dòng `ListItem` 72 dp:** `leadingContent` icon theo loại nhãn (`Home`, `Work`, `School`, `Place`); tiêu đề `titleMedium`; phụ `bodyMedium` là địa chỉ; `trailingContent` = `AssistChip` nhãn + `⋮` (`Đổi nhãn`, `Xoá`).

**Trạng thái bắt buộc (4 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `Favorites/Default` | 3 địa điểm, đã gán 2 nhãn dành riêng |
| B | `Favorites/Empty` | `[icon Star]` 48 dp `onSurfaceVariant` + `Chưa có địa điểm yêu thích.` + `Lưu một trạm hoặc địa chỉ để dùng lại.` + `[ Thêm địa điểm ]` |
| C | `Favorites/DialogMoveLabel` | `Nhà đã được gắn cho 123 Lê Lợi. Chuyển nhãn sang địa điểm này?` + `[ Huỷ ] [ Chuyển nhãn ]` |
| D | `Favorites/DialogDelete` | `Xoá địa điểm này?` + `Công ty sẽ bị xoá khỏi danh sách yêu thích.` + `[ Huỷ ] [ Xoá ]` (nút màu `error`) |

**Annotation**: `"Gán nhãn trùng thì CHUYỂN nhãn, không nhân bản thành 2 'Nhà'."`

---

## 11. `PlaceSearchSheet` — Tìm địa chỉ bằng nút Tìm

`ModalBottomSheet`, có bàn phím đẩy lên.

```
┌──────────────────────────────────┐
│              ═══                 │
│ Tìm địa chỉ                      │
│ ┌───────────────────┐ ┌────────┐ │
│ │ <Nhập số nhà...>  │ │[  Tìm ]│ │
│ └───────────────────┘ └────────┘ │
│ Không tự tìm khi gõ.             │
│ ──────────────────────────────── │
│ ○ Chợ Bến Thành                  │
│   Lê Lợi, Quận 1                 │
│ ──────────────────────────────── │
│ ○ Bưu điện Thành phố             │
│   Công trường Công xã Paris      │
│ ──────────────────────────────── │
│ © OpenStreetMap contributors     │
└──────────────────────────────────┘
```

**Kích thước:** ô nhập chiếm phần còn lại, nút **Tìm** rộng 88 dp, cùng cao 56 dp.

**Trạng thái bắt buộc (5 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `PlaceSearch/Empty` | `Nhập địa chỉ rồi bấm Tìm.` |
| B | `PlaceSearch/Loading` | Nút **Tìm** → spinner 20 dp + `[ Huỷ ]` |
| C | `PlaceSearch/Results` | Danh sách kết quả như trên |
| D | `PlaceSearch/NoResult` | `Không tìm thấy địa chỉ phù hợp.` |
| E | `PlaceSearch/NetworkError` | `Không kết nối được dịch vụ tìm địa chỉ.` + `[ Thử lại ]` |

**Annotation**: `"KHÔNG autocomplete — chỉ gọi mạng khi bấm Tìm (giới hạn của dịch vụ Nominatim)."`

---

## 12. `MoreScreen` — Thêm

```
┌──────────────────────────────────┐
│ Thêm                             │
│ ──────────────────────────────── │
│ Giới thiệu TravelGo            › │
│ ──────────────────────────────── │
│ Nguồn dữ liệu                  › │
│ ──────────────────────────────── │
│ Phiên bản dữ liệu              › │
│ 1.0.0 · Bản nhúng sẵn            │
│ 129 tuyến · 4.343 trạm           │
│ ──────────────────────────────── │
│ Ghi công OpenStreetMap         › │
│ ──────────────────────────────── │
│ Điều khoản sử dụng dịch vụ     › │
│                                  │
├──────────────────────────────────┤
│ [icon Home]  [icon Map]  [icon DirectionBus]  [icon Menu] │
│ Trang chính  Bản đồ      Tuyến        Thêm    │
└──────────────────────────────────┘
```

**Trạng thái bắt buộc (3 frame):**

| # | Frame | Nội dung |
| --- | --- | --- |
| A | `More/Embedded` | `1.0.0 · Bản nhúng sẵn` |
| B | `More/Remote` | `1.0.1 · Cập nhật từ xa (12/12/2026)` + nút `[ Kiểm tra cập nhật ]` |
| C | `More/UpdateFailed` | Dialog `Không cập nhật được dữ liệu` / `Dữ liệu tải về không hợp lệ. TravelGo tiếp tục dùng bản đang có.` / `[ Đóng ]` |

**Annotation**: `"Ghi công OpenStreetMap bắt buộc theo điều khoản dùng tile."`

---

## 13. `Dialog-*` — Dialog dùng chung

`AlertDialog` M3, rộng 280–312 dp, bo 28 dp.

```
┌────────────────────────────┐
│ Bật quyền vị trí           │
│                            │
│ TravelGo dùng vị trí để    │
│ tìm trạm gần bạn. Bạn vẫn  │
│ chọn điểm thủ công được    │
│ khi từ chối.               │
│                            │
│        [ Để sau ] [Mở cài ]│
└────────────────────────────┘
```

| # | Dialog | Tiêu đề | Nội dung | Nút trái | Nút phải |
| --- | --- | --- | --- | --- | --- |
| A | `Dialog-Permission` | `Bật quyền vị trí` | `TravelGo dùng vị trí để tìm trạm gần bạn. Bạn vẫn chọn điểm thủ công được khi từ chối.` | `Để sau` | `Mở cài đặt` |
| B | `Dialog-MoveLabel` | `Chuyển nhãn địa điểm` | `Nhà đã gắn cho <tên cũ>. Chuyển sang <tên mới>?` | `Huỷ` | `Chuyển nhãn` |
| C | `Dialog-DeletePlace` | `Xoá địa điểm này?` | `<tên> sẽ bị xoá khỏi danh sách yêu thích.` | `Huỷ` | `Xoá` (`error`) |
| D | `Dialog-UpdateFailed` | `Không cập nhật được dữ liệu` | `Dữ liệu tải về không hợp lệ. TravelGo tiếp tục dùng bản đang có.` | — | `Đóng` |

**Annotation**: `"Nút hành động luôn ở bên phải; hành động phá huỷ dùng màu error."`

---

## 14. Checklist tự kiểm trước khi gửi Figma

- [ ] Mọi frame đặt tên đúng bảng ở mục 5 của `DESIGN-BRIEF.md`.
- [ ] Không còn emoji hoặc ký tự full-width nào trong sơ đồ (`0.1`).
- [ ] Mọi khung vẽ rộng đúng **36 ô**, script kiểm chạy ra `OK`.
- [ ] Mỗi màn có đủ số frame trong bảng "Trạng thái bắt buộc".
- [ ] Chữ tiếng Việt có dấu, không có chữ tiếng Anh trên nội dung UI.
- [ ] Màu chỉ dùng vai trò M3; không có hex thương hiệu.
- [ ] Thời gian có `(ước tính)`, khoảng cách có `(chim bay)` hoặc `đi bộ`.
- [ ] Ba thông điệp rỗng của màn tìm đường là **ba frame khác nhau**.
