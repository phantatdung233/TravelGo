# Design Brief — TravelGo (Android, TP.HCM)

**Dành cho**: Người thiết kế Figma
**Tham chiếu nguồn**: Spec [Issue #17](https://github.com/phantatdung233/TravelGo/issues/17), [`GLOSSARY.md`](../../GLOSSARY.md), [`docs/tasks/TASK-01..13`](../tasks/), [`TravelGo-PRD-v2.md`](../../TravelGo-PRD-v2.md)
**Tài liệu liên quan**: [`WIREFRAMES.md`](./WIREFRAMES.md), [`DELIVERY-PLAN.md`](./DELIVERY-PLAN.md), [`FIGMA-ALIGNMENT.md`](./FIGMA-ALIGNMENT.md)

---

## 0. Đọc mục này trước (30 giây)

> Đây là **ứng dụng Android** viết bằng **Kotlin + Jetpack Compose Material 3**, không phải web, không phải desktop.
>
> Người dùng là **người đi xe buýt hằng ngày ở TP.HCM** — đứng ở trạm, tay cầm điện thoại, nắng ngoài đường, đôi khi vừa lên xe vừa tra. Ưu tiên số một là **chữ to, tương phản cao, chạm một lần là ra kết quả** — không phải giao diện trình diễn.
>
> **Ràng buộc quan trọng nhất**: mọi thứ bạn vẽ phải **code được bằng Compose trong 6 tuần**, dùng đúng **Material 3 + dynamic color**. Nếu thiết kế đẹp nhưng không code được trong thời gian đó thì phải làm lại.

Mục tiêu của bạn: tạo **bộ Figma làm chuẩn giao diện** để dev bám theo chính xác — không phải mockup để trình bày.

### 0.1 Quy tắc bám theo Material 3

Nguồn trực quan là **Material 3 (Material You)** và thư viện [`androidx.compose.material3`](https://m3.material.io). Khi vẽ hoặc mở rộng:

- Dùng đúng **component có sẵn** của Material 3: `Button`, `FilledTonalButton`, `OutlinedTextField`, `NavigationBar`, `SegmentedButton`, `FilterChip`, `Card`, `ListItem`, `BottomSheet`, `ModalBottomSheet`, `Snackbar`, `TopAppBar`, `TabRow`, `AssistChip`.
- **Màu lấy từ dynamic color**: app bắt buộc dùng `dynamicLightColorScheme()` / `dynamicDarkColorScheme()` (ADR-0005, PRD #18/FR-72). Không được vẽ một bảng màu cố định rồi bắt dev làm theo — Figma chỉ khai báo **vai trò màu** (`primary`, `secondaryContainer`, `surfaceContainerLow`, `errorContainer`…), không hardcode hex cho màu thương hiệu.
- Với mẫu giao diện riêng của app (marker trạm, thẻ phương án, đường đi bộ/xe buýt), ghép từ `Card`, `ListItem`, `Icon`, `Divider` của Material 3 và ghi nhãn `App-specific` trong Figma.
- Màu **trạng thái phương án** và **cảnh báo dữ liệu** dùng bộ màu ngữ nghĩa của Material 3 (`error`, `errorContainer`, `tertiary`, `tertiaryContainer`), không tự tạo màu.
- Font: **Roboto** (font hệ thống Material 3), đã hỗ trợ tiếng Việt đầy đủ. Không dùng font trang trí.
- Bán kính: theo Material 3 (12 dp control, 16 dp card, 28 dp sheet, full-round cho chip). Không tự đổi.

---

## 1. Sản phẩm là gì

| Mục | Nội dung |
| --- | --- |
| Loại ứng dụng | Android app, giao diện điện thoại dọc, một Activity |
| Nền tảng code | Kotlin, Jetpack Compose, Material 3, `minSdk = 31` (Android 12) |
| Thư viện bản đồ | MapLibre GL hoặc osmdroid (spike ở TASK-03, ADR-0008) — tile OpenStreetMap |
| Ngôn ngữ UI | **Tiếng Việt toàn bộ**, có đầy đủ dấu |
| Đơn vị tiền | VNĐ, định dạng `15.000đ` (không có khoảng trắng trước `đ`) |
| Phạm vi dữ liệu | **Bộ dữ liệu nền** 129 tuyến, 4.343 trạm — **không** phải mạng lưới hiện hành |
| Hạn chế cứng | Không đăng nhập, không thời gian thực, không giờ xe tới trạm |
| Điện thoại tham chiếu | 360 × 800 dp (Android 12, font scale 1.0); kiểm thêm font scale 1.3 |
| Số màn hình | **12 màn/khu vực** — xem mục 5 |

### 1.1 Nghiệp vụ tóm tắt (bạn cần hiểu để vẽ đúng)

Người dùng chạm **Trang chính** → chọn điểm đi (vị trí hiện tại / trạm / địa điểm yêu thích / bấm trên bản đồ / tìm địa chỉ) → chọn điểm đến → thấy tối đa **3 Phương án** xe buýt → mở một phương án thấy từng **Chặng** (đi bộ / xe buýt / chuyển tuyến) → xem trên bản đồ.

Đường phụ: **tra cứu tuyến**, **tra cứu trạm**, **trạm gần vị trí** và **lộ trình quen thuộc Nhà ↔ Nơi làm việc**.

**Màn trung tâm là Trang chính** — người dùng nhìn nó 90% thời gian, và nó phải trả lời được "đi từ đây đến kia bằng tuyến nào" trong **≤ 3 lần chạm**.

### 1.2 Quy tắc nghiệp vụ ảnh hưởng trực tiếp tới UI

Đây là những chỗ người thiết kế hay vẽ sai nếu không được cảnh báo:

1. **Khoảng cách phải ghi rõ là chim bay hay đi bộ.** Danh sách trạm gần dùng `"Cách {m} m (chim bay)"`; chặng đi bộ dùng `"Đi bộ {m} m · ≈ {s} giây"`. Không được viết chung "cách 200 m".
2. **Thời gian luôn kèm chữ "ước tính"**: `"≈ {n} phút (ước tính)"`. Không có chữ "nhanh nhất" trên UI.
3. **Giá vé có 3 trạng thái**, phải vẽ cả ba: đủ dữ liệu (`7.000đ`), **thiếu** (`"Chưa có dữ liệu giá vé"`), **mâu thuẫn** (`"330.000đ"` + cảnh báo `"Dữ liệu giá vé chưa thống nhất"`). Không bao giờ vẽ "miễn phí".
4. **Có 3 thông điệp rỗng khác nhau**, không gộp làm một: (a) không có tuyến đúng chiều, (b) điểm đi/đến quá xa mọi trạm (> 800 m), (c) chưa tính được đường đi bộ (có nút **Thử lại**). Mọi thông điệp rỗng đều kèm cụm `"trên mạng tuyến nền"`.
5. **Tuyến một chiều là bình thường**: `DL01`, `DL02` chỉ có 1 chiều. Không vẽ tab chiều thứ hai, không vẽ nút "xem chiều ngược".
6. **Trạm được bổ sung từ chiều ngược** phải có nhãn `"* Bổ sung từ chiều ngược"` trong danh sách trạm của chiều.
7. **Đoạn đường thiếu hình dạng** vẽ nét đứt xám kèm chú thích `"Đoạn minh hoạ — chưa có hình dạng đường"`, có toggle tắt. Không vẽ như đường thật.
8. **Nhà / Nơi làm việc là nhãn dành riêng**: mỗi nhãn chỉ gắn cho một địa điểm. Gán cho địa điểm khác → hiện dialog xác nhận chuyển nhãn (không nhân bản).
9. **Chip Nhà ↔ Nơi làm việc chỉ hiện khi đủ cả hai nhãn**; thiếu thì hiện dòng gợi ý + nút mở màn yêu thích. Không vẽ chip mờ không lý do.
10. **Tìm địa chỉ không autocomplete**: chỉ có nút **Tìm**; không gọi mạng khi gõ.
11. **Dữ liệu mẫu khi demo**: 129 tuyến, 60 trạm quanh Bến Thành, 3 phương án mẫu. Vẽ đúng các tuyến thật trong bảng mục 9.

---

## 2. Ràng buộc kỹ thuật (bắt buộc)

### 2.1 Những gì ĐƯỢC dùng

| Thành phần | Nguồn / cách dùng |
| --- | --- |
| Button | Material 3 `Button` / `FilledTonalButton` / `TextButton`. Không tự vẽ nút bằng `Box`. |
| Text field | `OutlinedTextField` cho ô điểm đi/đến; `SearchBar` hoặc `TextField` + `LeadingIcon` cho ô tìm hợp nhất. |
| Chip | `FilterChip`, `AssistChip` cho chip Nhà/Nơi làm việc/Gần tôi và bộ lọc. |
| Navigation | `NavigationBar` 4 tab với `NavigationBarItem`. |
| Danh sách | `LazyColumn` + `ListItem`; card phương án dùng `Card`/`ElevatedCard`. |
| Bản đồ | Vùng bản đồ là `Box` chứa view bản đồ (AndroidView). Marker/đường là overlay của app. |
| Sheet | `ModalBottomSheet` cho chi tiết phương án và danh sách trạm gần. |
| Trạng thái | `Snackbar`, `LinearProgressIndicator`, `CircularProgressIndicator`, `AlertDialog`. |
| Bán kính | Material 3 shape scale. Không tự đổi. |

**Nguyên tắc nguồn**: Material 3 là nguồn cho control cơ bản. Không mặc định Material 3 có sẵn "thẻ phương án xe buýt", "marker trạm", "chú thích đoạn minh hoạ" — những phần đó phải được cấu tạo từ component M3 và ghi nhãn `App-specific`.

### 2.2 Những gì KHÔNG được dùng

- ❌ Tablet/landscape layout, breakpoint ngoài điện thoại dọc.
- ❌ Màu thương hiệu cố định (navy, tím, cam…). Mọi màu giao diện là **dynamic color**; chỉ trạng thái dùng màu ngữ nghĩa của M3.
- ❌ Animation chuyển màn cầu kỳ, parallax, gradient trang trí, blob.
- ❌ Bottom sheet lồng bottom sheet (quá 2 tầng).
- ❌ Icon tự vẽ hoặc emoji; dùng `material-icons-extended` (DirectionBus, Place, DirectionsWalk, Star, SwapVert…).
- ❌ Glassmorphism, blur trang trí, hình nền ảnh.
- ❌ Chữ tiếng Anh trên UI (trừ RouteNo như `DL01`, tên riêng).

### 2.3 Nguyên tắc thị giác

- **Tương phản cao trước, đẹp sau**: người dùng đứng ngoài đường. Chữ tối thiểu 14 sp, số tuyến 18–20 sp.
- **Một hành động chính mỗi màn**: Trang chính → "Tìm"; màn tìm đường → "Tìm"; màn chi tiết → không có nút chính.
- **Mật độ vừa**: khoảng cách theo nhịp 4/8/12/16/24 dp; danh sách 64–72 dp mỗi dòng; không có khoảng trắng lớn kiểu landing page.
- **Phân cấp bằng chữ và chỗ đứng**, không bằng khối màu lớn. Card dùng `surfaceContainerLow`; thẻ phương án được chọn dùng `secondaryContainer`/viền `primary`, không đổ kín màu.
- **Trạng thái phải có chữ, không chỉ màu**: cảnh báo giá vé, đoạn minh hoạ, phương án ước tính đều có nhãn chữ.

### 2.4 Vai trò màu (không phải giá trị hex)

| Vai trò M3 | Dùng ở đâu |
| --- | --- |
| `primary` / `onPrimary` | Nút chính, tab đang chọn, marker trạm trên bản đồ |
| `primaryContainer` | Chip đang bật, chip Nhà/Nơi làm việc |
| `secondaryContainer` | Thẻ phương án đang chọn |
| `surface` / `surfaceContainerLow` / `surfaceContainerHigh` | Nền màn, card, sheet |
| `onSurface` / `onSurfaceVariant` | Chữ chính / chữ phụ, nhãn khoảng cách |
| `outline` / `outlineVariant` | Viền card, divider, nét đứt đoạn minh hoạ |
| `error` / `errorContainer` | Cảnh báo dữ liệu giá vé, thông điệp lỗi |
| `tertiary` / `tertiaryContainer` | Chặng đi bộ (khác với chặng xe buýt dùng `primary`) |

**Màu ngữ nghĩa riêng của app (ghi chú, không thay thế màu M3):**

| Đối tượng | Cách thể hiện |
| --- | --- |
| Chặng đi bộ | Nét **nét đứt** màu `tertiary`, có icon `DirectionsWalk` |
| Chặng xe buýt | Nét **liền** màu `primary`, có icon `DirectionBus` và số tuyến |
| **Đoạn minh hoạ** | Nét đứt xám `outlineVariant`, có chú thích bắt buộc |
| Marker trạm lên/xuống | Pin `primary` / `error` với chip số thứ tự |
| Ghim chọn điểm trên bản đồ | Ghim **hồng cố định ở tâm** (không kéo ghim, kéo bản đồ) |

### 2.5 Kiểu chữ

Dùng type scale Material 3, chỉ 5 cấp:

| Style M3 | Size / line | Dùng cho |
| --- | --- | --- |
| `headlineSmall` | 24/32 | Tiêu đề màn (Tìm đường, Tuyến, Trạm) |
| `titleMedium` | 16/24 Medium | Số tuyến, tên trạm trong danh sách |
| `bodyLarge` | 16/24 | Nội dung chính, câu thông điệp |
| `bodyMedium` | 14/20 | Chữ phụ, khoảng cách, địa chỉ |
| `labelSmall` | 11/16 | Nhãn dạng viên (cảnh báo, chú thích đoạn minh hoạ) |

- Số tuyến và số phút dùng **tabular numerals** để cột thẳng hàng.
- Viết hoa đầu câu; không dùng toàn chữ hoa ngoài chip tiếng Việt chuẩn.
- Test dấu tiếng Việt ở mọi style, nhất là dấu ngã/hỏi trên `ễ ẩ ổ`.

### 2.6 Định dạng dữ liệu

| Loại | Định dạng | Ví dụ |
| --- | --- | --- |
| Giá vé | `#.##0đ` | `7.000đ`, `15.000đ` |
| Khoảng cách | mét làm tròn, có đơn vị | `Cách 240 m (chim bay)`, `Đi bộ 180 m` |
| Thời gian | phút làm tròn | `≈ 23 phút (ước tính)` |
| Giãn cách | khoảng phút | `12 – 18 phút` |
| Giờ hoạt động | `HH:mm – HH:mm` | `05:15 – 19:30` |
| Số tuyến | chuỗi nguyên văn | `04`, `60-1`, `D2`, `DL01` |

---

## 3. Cấu trúc khung ứng dụng (dùng chung mọi màn)

```
┌─────────────────────────────────────┐
│  [TopAppBar]  Tiêu đề màn           │  ← tuỳ chọn: chỉ màn con
├─────────────────────────────────────┤
│                                     │
│        Vùng nội dung                │
│        (cuộn dọc)                   │
│                                     │
├─────────────────────────────────────┤
│  Trang chính │ Bản đồ │ Tuyến │ Thêm│  ← NavigationBar 4 tab
└─────────────────────────────────────┘
```

**Kích thước theo Figma** (360 × 800 dp):

- `NavigationBar` cao 80 dp; mỗi `NavigationBarItem` 90 × 80 dp.
- Vùng nội dung: 360 × 720 dp, padding ngang 16 dp, top 8 dp.
- Bản đồ thu nhỏ trên Trang chính: cao cố định **200 dp**, bo 16 dp, có dòng ghi công OSM ở góc dưới phải.
- Bottom sheet chi tiết: `ModalBottomSheet` chiếm 70% chiều cao, kéo xuống để đóng.

**4 tab:** Trang chính · Bản đồ · Tuyến · Thêm.
Thứ tự tab cố định, không thêm tab khác.

Bố cục khung này vẽ **một lần** thành component, các màn khác tái sử dụng.

---

## 4. Persona & tình huống sử dụng

| Persona | Bối cảnh | Điều họ cần từ UI |
| --- | --- | --- |
| **Người đi làm hằng ngày** | Đứng ở trạm 6h50, một tay cầm ô, một tay cầm điện thoại. | Chọn "Vị trí hiện tại" một chạm, thấy tuyến trong 3 giây, chữ to đọc được ngoài nắng. |
| **Sinh viên năm đầu** | Không quen thành phố, phải chuyển tuyến lần đầu. | Thấy rõ "xuống ở đâu, lên ở đâu, chuyển ở trạm nào", có bản đồ. |
| **Người ít dùng công nghệ** | Dùng điện thoại với font hệ thống lớn. | Chữ không bị cắt ở font scale 1.3, nút chạm ≥ 48 dp, không có thao tác vuốt ẩn. |
| **Giảng viên chấm bài** | Xem demo 7–8 phút trên máy chiếu. | Màn hình trông đã hoàn thiện, dữ liệu thật (tuyến 60, Bến Thành), không có chỗ trống xấu hổ. |

**Kết luận thiết kế:** tối ưu cho người đi làm, nhưng đảm bảo 3 màn "điểm nhấn" của bài demo trông ấn tượng nhất: **Trang chính**, **Kết quả tìm đường**, **Chi tiết tuyến**.

---

## 5. Danh sách màn hình cần thiết kế

Tên frame trong Figma **phải đặt đúng tên kỹ thuật** dưới đây để dev đối chiếu.

| # | Frame name (Figma) | Màn hình | Vai trò | Mức ưu tiên |
| --- | --- | --- | --- | --- |
| 1 | `Home-Shell` | Khung chính + `NavigationBar` 4 tab | Chung | Vòng 1 |
| 2 | `HomeScreen` | **Trang chính**: ô tìm + bản đồ thu nhỏ + chip + yêu thích ⭐ | Chung | Vòng 1 |
| 3 | `MapScreen` | **Bản đồ** + danh sách trạm gần 500 m ⭐ | Chung | Vòng 1 |
| 4 | `RoutesScreen` | Danh sách 129 tuyến + ô tìm | Chung | Vòng 2 |
| 5 | `RouteDetailScreen` | **Chi tiết tuyến**: thông tin, hình dạng, trạm theo chiều ⭐ | Chung | Vòng 2 |
| 6 | `StationDetailScreen` | Chi tiết trạm + các tuyến đi qua | Chung | Vòng 2 |
| 7 | `RouteSearchScreen` | Chọn điểm đi/đến + đảo điểm | Chung | Vòng 2 |
| 8 | `RouteResultsScreen` | **Kết quả tìm đường**: 3 phương án + bộ xếp hạng ⭐ | Chung | Vòng 2 |
| 9 | `PlanDetailSheet` | Chi tiết phương án + bản đồ chặng | Chung | Vòng 3 |
| 10 | `FavoritesScreen` | Địa điểm yêu thích + nhãn dành riêng | Chung | Vòng 3 |
| 11 | `PlaceSearchSheet` | Tìm địa chỉ bằng nút Tìm | Chung | Vòng 3 |
| 12 | `MoreScreen` | Thêm: Giới thiệu, Nguồn dữ liệu, Phiên bản, Ghi công | Chung | Vòng 3 |
| — | `Dialog-*` | Xác nhận chuyển nhãn, xoá địa điểm, bật quyền vị trí | Chung | Vòng 2–3 |

Chi tiết từng màn: xem [`WIREFRAMES.md`](./WIREFRAMES.md).

---

## 6. Trạng thái bắt buộc cho từng loại màn

Người thiết kế thường chỉ vẽ trạng thái "đẹp" (có dữ liệu đầy đủ). App này cần cả trạng thái xấu — vì giảng viên sẽ bấm thử và mạng ngoài đường không ổn định.

### 6.1 Màn danh sách (Tuyến / Trạm gần / Yêu thích)
- **Bình thường**: có ~10 dòng dữ liệu thật của TravelGo.
- **Rỗng**: "Chưa có địa điểm yêu thích. Lưu một trạm hoặc địa chỉ để dùng lại." + nút gọi hành động.
- **Đang tìm, không có kết quả**: `"Không tìm thấy kết quả cho \"ben thah\"."` + gợi ý xoá từ khoá.
- **Đang tải dữ liệu lần đầu (nếu có)**: skeleton 3 dòng, không spinner giữa màn trắng.
- **Dòng có trạng thái đặc biệt**: trạm có `"* Bổ sung từ chiều ngược"`, tuyến **Đặc biệt** có nhãn "Không tham gia tìm đường".

### 6.2 Màn tìm đường
- **Bình thường**: điểm đi là "Vị trí hiện tại", điểm đến là "Chợ Bến Thành".
- **Thiếu một đầu**: nút **Tìm** ở trạng thái disabled (không ẩn nút).
- **Đang tìm**: nút Tìm → spinner + nút **Huỷ**; danh sách cũ ẩn.
- **Có kết quả**: 3 thẻ phương án, thẻ đầu được chọn, bản đồ vẽ phương án đã chọn.
- **Không có tuyến**: `"Không tìm thấy lộ trình phù hợp trên mạng tuyến nền. Thử đổi điểm đi hoặc điểm đến."`
- **Quá xa trạm**: `"Điểm đi cách trạm gần nhất hơn 800 m trên mạng tuyến nền."` + nút **Chọn lại**.
- **Thiếu đường đi bộ**: `"Chưa tính được đường đi bộ. Kiểm tra kết nối rồi thử lại."` + nút **Thử lại**.
- **Không có quyền vị trí**: banner hướng dẫn chọn thủ công + nút **Mở cài đặt**.
- **Đang đi bộ có cờ ước tính**: chặng có nhãn `"(ước tính)"` cạnh thời gian.

### 6.3 Chi tiết tuyến
- Tuyến hai chiều: `TabRow` 2 tab.
- Tuyến một chiều (`DL01`, `DL02`): `TabRow` 1 tab, không có nút tạo chiều ngược.
- Giá vé đủ / thiếu / mâu thuẫn → 3 biến thể.
- Đoạn hình dạng thiếu → nét đứt + chú thích + toggle bật/tắt.
- Tuyến thiếu **Giãn cách** (`62-4`, `DL02`): hiện `"Chưa có dữ liệu giãn cách"`.

### 6.4 Chi tiết phương án
- Phương án đi thẳng (1 chặng xe buýt).
- Phương án có **1 lần chuyển tuyến tại cùng trạm**.
- Phương án có **1 lần chuyển tuyến phải đi bộ sang trạm khác**.
- Phương án có đoạn **ước tính** (thiếu hình dạng).

### 6.5 Trạm gần
- Có quyền vị trí + có trạm trong 500 m.
- Có quyền vị trí + không có trạm nào → `"Không có trạm nào trong bán kính 500 m quanh bạn."` + gợi ý tăng bán kính.
- Chưa cấp quyền → danh sách trống + lời mời bật quyền.
- Đổi bán kính (100 / 300 / 500 / 1000 m).

---

## 7. Design System cần bàn giao

### 7.1 Trang `01-Styles`

- Ghi rõ **Material 3 + dynamic color** là nguồn màu; bảng dưới là **ánh xạ vai trò**, không phải bảng hex.
- Bảng vai trò màu (mục 2.4) với mẫu sáng và tối ở 2 bộ dynamic color khác nhau để chứng minh app không phụ thuộc một bảng màu.
- Type scale với tên style: `headlineSmall`, `titleMedium`, `bodyLarge`, `bodyMedium`, `labelSmall` (kèm số đo).
- Spacing scale: 4 / 8 / 12 / 16 / 24 / 32.
- Shape scale: 12 dp control, 16 dp card, 28 dp sheet, full-round chip.
- Quy tắc icon: đường nét 24 dp, `material-icons-extended`.

### 7.2 Trang `02-Components`

Dùng instance gốc của Material 3 cho control cơ bản; tạo component riêng chỉ cho mẫu giao diện nghiệp vụ. Mỗi component phải có **các biến thể trạng thái**:

| Component | Biến thể |
| --- | --- |
| Button | Filled / Tonal / Text / Disabled / Loading |
| Text field | Default / Focus / Error / Disabled / có icon |
| Search box | Trống / có từ khoá / không có kết quả |
| NavigationBar | Tab đang chọn / không chọn |
| Chip | Assist (Nhà→Nơi làm) / Filter đang bật / Filter tắt |
| Card phương án | Không chọn / đang chọn / đang tải |
| Thẻ trạm | Thường / có nhãn "bổ sung từ chiều ngược" |
| Badge trạng thái | Giá vé đủ / thiếu / mâu thuẫn; đoạn minh hoạ; ước tính; tuyến đặc biệt |
| Bottom sheet | Mở 70% / đang kéo / đóng |
| Dialog | Xác nhận chuyển nhãn / xoá địa điểm / bật quyền vị trí |
| Trạng thái rỗng | 3 loại thông điệp (không tuyến / quá xa / thiếu đi bộ) |
| Marker bản đồ | Trạm / trạm lên / trạm xuống / trạm chuyển tuyến / ghim tâm |

### 7.3 Trang `03-Screens` và `04-Dialogs`

- Mỗi màn một section, frame đặt tên theo bảng ở mục 5.
- Kèm **annotation** cho các chỗ nghiệp vụ đặc biệt, ví dụ:
  - `"Chip chỉ hiện khi cả Nhà và Nơi làm việc đã gán"`
  - `"Khoảng cách chim bay — không phải đi bộ"`
  - `"Chữ luôn kèm '(ước tính)'"`
  - `"Nét đứt = đoạn minh hoạ, không phải đường thật"`
  - `"Giá vé bị mâu thuẫn trong dữ liệu gốc — hiển thị nguyên văn + cảnh báo"`

### 7.4 Trang `05-Flows`

Vẽ 3 luồng chính dạng flow nhẹ (không cần đẹp, chỉ cần rõ):

- Luồng tìm đường: Trang chính → chọn điểm đi → chọn điểm đến → Kết quả → Chi tiết phương án → Bản đồ.
- Luồng lộ trình quen thuộc: gán Nhà → gán Nơi làm việc → chip một chạm → Kết quả.
- Luồng tra cứu: ô tìm hợp nhất → nhóm kết quả → Chi tiết tuyến / Chi tiết trạm.

---

## 8. Những điều KHÔNG được làm

1. Không đổi/vẽ màu thương hiệu cố định — app dùng **dynamic color**; chỉ trạng thái dùng màu ngữ nghĩa M3.
2. Không bỏ chữ trong thông điệp ước tính; không dùng cụm "nhanh nhất".
3. Không gộp 3 thông điệp rỗng thành một.
4. Không vẽ filter/tìm kiếm tuyến theo tên đầy đủ nếu không có ô tìm hợp nhất.
5. Không vẽ tab "Trạm" riêng — trạm nằm trong tab **Bản đồ** và trong kết quả tìm kiếm.
6. Không đưa thêm tính năng không có trong tài liệu (đăng nhập, thời gian thực, giờ xe tới trạm, thông báo nhắc xuống trạm, chọn giờ khởi hành, đa ngôn ngữ, offline bản đồ, ảnh trạm, đánh giá) — nếu thấy cần, **hỏi trước**, đừng tự thêm.
7. Không vẽ thanh tiến trình dạng "xe đang ở đâu" hay ETA động.
8. Không dùng chữ tiếng Anh trên UI (tên biến/label kỹ thuật trong annotation thì được).
9. Không dùng placeholder kiểu "Lorem ipsum" — dùng đúng dữ liệu mẫu ở mục 9.

---

## 9. Dữ liệu mẫu (dùng chính xác trong mockup)

Dùng đúng dữ liệu này để mockup khớp với bản demo thật và để đối chiếu khi review.

**Kịch bản tìm đường chính (màn 8 `RouteResultsScreen`)**
- Điểm đi: `Vị trí hiện tại` — toạ độ ~10.7725, 106.6980 (khu chợ Bến Thành).
- Điểm đến: `Chợ Bến Thành`, 10.7725, 106.6981... **thay bằng điểm khác**: `Suối Tiên`, 10.8600, 106.8080.
- Phương án 1 (ít chuyển tuyến, 0 chuyển, 1 tuyến):
  - `Đi bộ 210 m đến trạm Bến Thành` → tuyến `19` (Bến Thành – Suối Tiên) → `Đi bộ 150 m đến điểm đến`.
  - Tổng `≈ 46 phút (ước tính)`, giá vé `7.000đ`.
- Phương án 2 (1 chuyển tuyến tại cùng trạm):
  - tuyến `30` đến trạm Bến xe Miền Đông → chuyển tại cùng trạm → tuyến `93` đến Suối Tiên.
  - Tổng `≈ 52 phút (ước tính)`, 2 giá vé `7.000đ` + `6.000đ`.
- Phương án 3 (1 chuyển tuyến phải đi bộ sang trạm khác 180 m)
  - Tổng `≈ 55 phút (ước tính)`, `Đi bộ 180 m sang trạm Bến xe Miền Đông (chiều về) · ≈ 135 giây`.

**Tuyến mẫu (dùng đúng mã và tên)**
| RouteNo | Nội dung dùng trên mockup | Điểm nhấn |
| --- | --- | --- |
| `19` | Bến Thành – Suối Tiên | Giá vé `7.000đ`, giãn cách `10 – 15 phút` |
| `30` | Suối Tiên – Bến xe Miền Đông | Giá vé `6.000đ` |
| `93` | Bến xe Miền Đông – Suối Tiên | Giá vé `7.000đ` |
| `60` | Danh sách gõ "60" phải thấy nhánh `60-1`…`60-7` | Dùng cho `RoutesScreen` |
| `62-4` | Tuyến thiếu giãn cách | `"Chưa có dữ liệu giãn cách"` |
| `336` | Giá vé mâu thuẫn | `330.000đ` + cảnh báo |
| `DL02` | Một chiều + thiếu giá vé | `"Chưa có dữ liệu giá vé"` |
| `R8` | Có **Lượt trạm suy ra** | Nhãn `"* Bổ sung từ chiều ngược"` |

> Mã và tên trên lấy từ bộ dữ liệu thật của TravelGo; khi vẽ, mở `docs/data-report.md` để đối chiếu.

**Trạm mẫu (danh sách trạm gần)**
| Trạm | Khoảng cách chim bay |
| --- | --- |
| Chợ Bến Thành | `Cách 120 m` |
| Bến Thành (đường Lê Lợi) | `Cách 240 m` |
| Bưu điện Thành phố | `Cách 380 m` |
| Công viên 23/9 | `Cách 460 m` |

**Địa điểm yêu thích mẫu**
| Tên | Nhãn |
| --- | --- |
| Nhà — 123 Lê Lợi, Quận 1 | `Nhà` |
| Công ty — 45 Nguyễn Huệ, Quận 1 | `Nơi làm việc` |
| Trường Đại học Bách Khoa | `Trường học` |

**Thông tin dữ liệu (màn 12 `MoreScreen`)**
- Phiên bản dữ liệu: `1.0.0`
- Số tuyến: `129` · Số chiều tuyến: `256` · Số trạm: `4.343`
- Ghi công: `© OpenStreetMap contributors`

---

## 10. Quy trình làm việc

Chia **3 vòng**, chi tiết ở [`DELIVERY-PLAN.md`](./DELIVERY-PLAN.md).

| Vòng | Nội dung | Mục đích |
| --- | --- | --- |
| **Vòng 1** | Styles + Components + 3 màn lõi (`Home-Shell`, `HomeScreen`, `MapScreen`) | **Chốt phong cách.** Duyệt xong mới làm tiếp |
| **Vòng 2** | Tra cứu tuyến/trạm + màn tìm đường + các dialog cơ bản | Nhân bản bố cục đã chốt |
| **Vòng 3** | Chi tiết phương án, yêu thích, tìm địa chỉ, Thêm + polish | Hoàn thiện 3 màn điểm nhấn |

**Quy tắc phản hồi:** mỗi vòng gửi **link Figma có quyền xem** (không xuất ảnh) để dev inspect được khoảng cách và vai trò màu.

**Câu hỏi phải hỏi trước khi vẽ**, không tự quyết:
- Có màn nào bạn thấy thiếu trong danh sách không?
- Có chỗ nào nghiệp vụ chưa rõ (ví dụ: "người dùng chọn điểm đi là trạm nhưng không biết đó là lượt trạm của chiều nào" thì hiển thị thế nào)?
- Có component nào bạn định dùng mà không chắc Compose Material 3 có sẵn?

---

## 11. Tiêu chí nghiệm thu toàn bộ

Bộ Figma được coi là **đạt** khi:

- [ ] Có đủ 12 màn + các dialog, đặt tên đúng bảng ở mục 5.
- [ ] Có 2 mẫu sáng/tối ở 2 bộ dynamic color khác nhau; không có màu thương hiệu cố định nào.
- [ ] Mỗi màn danh sách có đủ trạng thái: bình thường, rỗng, không có kết quả, dòng có nhãn đặc biệt.
- [ ] Màn tìm đường có đủ: 3 phương án, đang tìm, 3 thông điệp rỗng + nhánh quyền vị trí.
- [ ] Chi tiết tuyến có đủ: 2 chiều, 1 chiều, giá vé 3 trạng thái, đoạn minh hoạ + toggle, giãn cách thiếu.
- [ ] Chi tiết phương án có đủ: đi thẳng, chuyển tại cùng trạm, chuyển phải đi bộ, có đoạn ước tính.
- [ ] Tất cả chữ tiếng Việt có dấu; tiền `#.##0đ`; giờ `HH:mm – HH:mm`.
- [ ] Không dùng cụm "nhanh nhất"; đã xuất hiện chữ "ước tính" ở mọi chỗ có thời gian.
- [ ] Khoảng cách chim bay và đi bộ được ghi khác nhau và có nhãn đúng.
- [ ] Có trang Styles + Components với đầy đủ biến thể trạng thái; control cơ bản bám component M3.
- [ ] Dev đọc Figma và **không cần hỏi lại** về khoảng cách, vai trò màu, kích thước chữ.

---

## 12. Câu chốt để gửi người thiết kế

> Đây là app **Android** cho **người đi xe buýt TP.HCM**, không phải web hay desktop. Dùng **Material 3** làm nguồn giao diện và **dynamic color** bắt buộc: nền theo `surface`, nhấn theo `primary` lấy từ hình nền máy — không được thiết kế một palette thương hiệu cố định. Chữ to, tương phản cao, chạm lớn vì người dùng đứng ngoài đường.
>
> Không bao giờ viết "nhanh nhất". Thời gian luôn kèm **"(ước tính)"**. Khoảng cách phải ghi rõ **chim bay** hay **đi bộ**. Giá vé có đủ 3 trạng thái; tuyến `336` có cảnh báo dữ liệu, `DL02` thiếu giá vé.
>
> **3 thông điệp rỗng khác nhau** — không gộp làm một: không có tuyến, quá xa trạm, thiếu đường đi bộ.
>
> Màn quan trọng nhất là **Trang chính** và **Kết quả tìm đường** — vẽ trước, chốt trước. Toàn bộ UI **tiếng Việt**.
>
> Làm theo 3 vòng: vòng 1 chỉ Styles + Components + 3 màn lõi để chốt phong cách, duyệt xong mới sang vòng 2. Dùng đúng dữ liệu mẫu trong brief.

---

## 13. Nguồn tham chiếu phong cách

- [Material 3 — m3.material.io](https://m3.material.io) (component, type scale, shape scale, color roles).
- [Android — Dynamic color](https://developer.android.com/develop/ui/views/theming/dynamic-colors) (dynamic color bắt buộc, `minSdk 26`; TravelGo đặt `minSdk 31`).
- [Compose Material 3](https://developer.android.com/develop/ui/compose/components) (component có sẵn).
- [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/) (ghi công, không tải ồ ạt).
- [Material Symbols](https://fonts.google.com/icons) (icon dùng qua `material-icons-extended`).
