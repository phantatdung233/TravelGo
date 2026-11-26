# TravelGo — Ứng dụng tìm đường & tra cứu xe buýt TP.HCM

[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF)](https://kotlinlang.org)
[![Android SDK](https://img.shields.io/badge/Android-API%2031%2B%20(12%2B)-3DDC84)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Compose%20BOM-2026.02.01-4285F4)](https://developer.android.com/compose)
[![Material 3](https://img.shields.io/badge/UI-Material%203%20Dynamic-6750A4)](./DESIGN.md)
[![Room & DataStore](https://img.shields.io/badge/Local%20Storage-Room%202.8.5-00897B)](https://developer.android.com/training/data-storage/room)
[![Tests](https://img.shields.io/badge/Tests-JUnit%204%20%2B%20Robolectric-25A162)](./app/src/test)
[![Design System](https://img.shields.io/badge/Design%20System-Google%20DESIGN.md-1A73E8)](./DESIGN.md)

TravelGo là ứng dụng Android viết bằng Kotlin và Jetpack Compose Material 3 (Dynamic Color), dùng bản đồ OpenStreetMap để tra cứu tuyến, trạm và tìm đường xe buýt hằng ngày tại TP.HCM trên bộ dữ liệu nền cố định 129 tuyến với thao tác chính không quá ba bước:

> `Mở app có sẵn 129 tuyến offline → Xem trạm gần 500 m / Tìm kiếm hợp nhất → Chọn điểm A→B → Nhận ≤ 3 phương án (≤ 1 lần chuyển tuyến + đường đi bộ thực tế) → Vẽ phương án đa chặng lên bản đồ`

---

## Mục lục

- [Tính năng cốt lõi](#tính-năng-cốt-lõi)
- [Công nghệ sử dụng](#công-nghệ-sử-dụng)
- [Kiến trúc & cấu trúc thư mục](#kiến-trúc--cấu-trúc-thư-mục)
- [Cài đặt & khởi chạy](#cài-đặt--khởi-chạy)
- [Bộ dữ liệu nền & phạm vi công bố](#bộ-dữ-liệu-nền--phạm-vi-công-bố)
- [Kiểm thử & kiểm định chất lượng](#kiểm-thử--kiểm-định-chất-lượng)
- [Quy trình phát triển & đóng góp](#quy-trình-phát-triển--đóng-góp)
- [Lộ trình 3 milestones & phân công](#lộ-trình-3-milestones--phân-công)
- [Thông tin đồ án & ghi công](#thông-tin-đồ-án--ghi-công)

---

## Tính năng cốt lõi

| Phân hệ | Mô tả nghiệp vụ |
| --- | --- |
| **Tìm đường A→B bằng xe buýt** | Chạy Dijkstra có trạng thái (`ADR-0001`) trên `124` tuyến phổ thông với tối đa `1` lần chuyển tuyến; trả tối đa `3` phương án đã khử trùng và đổi tức thời giữa 2 chế độ xếp hạng (`Ưu tiên ít chuyển tuyến` / `Ưu tiên nhanh`). |
| **Đường đi bộ & bản đồ đa chặng** | Tính đường đi bộ thực tế ở hai đầu (`≤ 800 m`) và giữa hai trạm chuyển (`≤ 200 m`), lưu cache cục bộ 30 ngày (`ADR-0002`); vẽ tách biệt chặng đi bộ, chặng xe buýt và đoạn minh hoạ trên bản đồ. |
| **Tra cứu tuyến & chiều tuyến** | Liệt kê `129` tuyến theo thứ tự tự nhiên (`04 < 60-1 < 101`, `D2 < DL01`), tìm không dấu; xem từng chiều tuyến thật, phân biệt 3 trạng thái giá vé, bật/tắt đoạn minh hoạ và gắn nhãn cho 3 lượt trạm suy ra (`ADR-0007`). |
| **Trạm gần vị trí hiện tại** | Liệt kê các trạm duy nhất theo `StationId` trong bán kính chim bay mặc định `500 m` (đổi được giữa `100 / 300 / 500 / 1000 m`, lưu qua DataStore), khớp danh sách với marker trên bản đồ. |
| **Địa điểm yêu thích & lộ trình quen thuộc** | Lưu cục bộ bằng Room; quản lý 2 nhãn dành riêng (`Nhà`, `Nơi làm việc`: mỗi nhãn chỉ gắn một địa điểm, chuyển nhãn có xác nhận) và mở tìm đường một chạm `Nhà ↔ Nơi làm việc`. |
| **Tìm kiếm hợp nhất & tìm địa chỉ** | Tìm tức thời trong bộ nhớ cho tuyến, trạm và địa điểm yêu thích trên một ô nhập; tách riêng hành động tìm địa chỉ qua Nominatim bằng nút `Tìm` với giới hạn `1 yêu cầu/giây` cho toàn ứng dụng (`ADR-0006`). |
| **Cập nhật dữ liệu nền qua Firebase** | Nhúng sẵn bộ dữ liệu nền trong APK để dùng ngay khi không có mạng; kiểm tra ngầm gói zip phiên bản mới từ Firebase Storage/Firestore, kiểm mã băm `sha256` trước khi đổi nguồn và giữ bản đang dùng nếu có lỗi (`ADR-0003`). |

---

## Công nghệ sử dụng

| Tầng | Công nghệ / Thư viện | Vai trò |
| --- | --- | --- |
| **Ngôn ngữ & build** | Kotlin `2.2.10`, AGP `9.4.1`, KSP `2.3.14` (`minSdk = 31`, `targetSdk = 37`) | Biên dịch ứng dụng Android đơn module từ Android 12 trở lên (`ADR-0005`) |
| **UI framework** | Jetpack Compose (`compose-bom 2026.02.01`) + Navigation-Compose `2.9.8` | Giao diện khai báo Material 3, khung điều hướng 4 tab (`NavigationBar`) và quản lý `UiState` |
| **Design system** | Chuẩn Google [`DESIGN.md`](./DESIGN.md) + Material 3 Dynamic Color | Token YAML cho vai trò màu động (`dynamicLightColorScheme` / `dynamicDarkColorScheme`), 5 cấp chữ, lưới `4dp/8dp` và 4 trạng thái UI |
| **Bản đồ & định vị** | OpenStreetMap (`MapLibre GL 13.7.1` hoặc `osmdroid 6.1.20`, chốt qua `ADR-0008`) | Hiển thị bản đồ nền TP.HCM, marker trạm, đoạn hình dạng, đoạn minh hoạ và phương án đa chặng |
| **Lưu trữ cục bộ** | Room `2.8.5` + DataStore Preferences `1.2.1` | Lưu địa điểm yêu thích, cache đường đi bộ 30 ngày, bán kính trạm gần và thông tin phiên bản dữ liệu |
| **Mạng & đám mây** | Retrofit `3.0.0`, OkHttp `5.3.2`, `kotlinx.serialization` `1.9.0`, Firebase BoM `35.2.0` | Gọi dịch vụ đường đi bộ, tìm địa chỉ Nominatim và tải gói dữ liệu chỉ đọc từ Firebase Storage/Firestore |
| **Kiểm thử & kiểm định** | JUnit 4, Robolectric `4.16.1`, Compose UI Test, Android Lint, Gradle tasks | Chạy unit test, host UI test ở cỡ chữ `1.0`/`1.3`, `:app:verifyDomainPurity` và `:app:verifyUiAntiSlop` |

---

## Kiến trúc & cấu trúc thư mục

Ứng dụng tổ chức theo một module phân ba tầng (`domain` → `data` → `ui`). Tầng `domain/` chỉ dùng Kotlin thuần và không phụ thuộc Android SDK. Các tài liệu chuẩn của dự án đặt ngay tại thư mục gốc:

```text
TravelGo/
├── DESIGN.md                            # Hệ thống thiết kế & tokens chuẩn Google DESIGN.md
├── GLOSSARY.md                          # Từ điển thuật ngữ nghiệp vụ
├── AGENTS.md                            # Quy tắc thực thi 2 pha cho agent & developer
├── .github/
│   └── scripts/sync-issues.js           # Script đồng bộ docs/tasks/TASK-*.md lên GitHub Issues
├── data/
│   ├── raw/                             # 3 tệp dữ liệu gốc bất biến (.xyz) của 129 tuyến
│   └── tools/                           # Công cụ Python chuẩn hoá asset JSON & kiểm định (#40)
├── docs/
│   ├── adr/                             # Quyết định kiến trúc (ADR-0001 đến ADR-0007+)
│   ├── data/gap-fills.md                # Bằng chứng 3 lượt trạm suy ra từ chiều ngược
│   ├── tasks/                           # 18 hướng dẫn thực thi (TASK-01 đến TASK-13B)
│   ├── agents/                          # Cấu hình issue tracker (gh CLI), nhãn triage & domain docs
│   └── firebase-setup.md                # Hướng dẫn đặt google-services.json thật ở TASK-12
└── app/
    ├── google-services.json             # Tệp cấu hình giữ chỗ cho build cục bộ (xem docs/firebase-setup.md)
    └── src/
        ├── main/java/com/example/travelgo/
        │   ├── domain/                  # Model & thuật toán thuần Kotlin (cấm import android.*)
        │   ├── data/                    # Repository đọc asset, Room DAO, DataStore, Retrofit & Firebase
        │   └── ui/                      # Theme/tokens (M3 Dynamic Color), MainScaffold 4 tab & ViewModels
        ├── test/                        # Unit tests & host Compose UI tests (Robolectric)
        └── androidTest/                 # Instrumented tests & đo hiệu năng ≤ 3 giây trên thiết bị thật
```

---

## Cài đặt & khởi chạy

### Yêu cầu môi trường

- Android Studio (hỗ trợ Android Gradle Plugin `9.4+`) và JDK 17+ (tự tải qua Foojay Toolchain nếu chưa cài).
- Thiết bị Android thật hoặc máy ảo (AVD) chạy Android 12 trở lên (`API 31+`).
- Python `≥ 3.11`: dùng khi chạy pipeline chuẩn hoá và kiểm định dữ liệu ở `data/tools/`.
- Node.js `≥ 20` và GitHub CLI (`gh`): dùng khi đồng bộ `docs/tasks/` lên GitHub Issues.

### Các bước thiết lập

1. Clone kho mã nguồn và chuyển sang nhánh `develop`:
   ```bash
   git clone https://github.com/phantatdung233/TravelGo.git
   cd TravelGo
   git switch develop
   ```

2. Kiểm tra dữ liệu nền & cấu hình Firebase:
   - Ba tệp gốc đã nằm sẵn tại `data/raw/{routes,routeinfo,stations}.xyz`. Ứng dụng chạy offline ngay từ lần mở đầu, không cần đăng nhập hay khoá API trả phí.
   - Tệp `app/google-services.json` hiện là bản giữ chỗ để biên dịch cục bộ. Khi làm tới cập nhật dữ liệu từ xa (`TASK-12` / `#45`), xem [`docs/firebase-setup.md`](./docs/firebase-setup.md).

3. Biên dịch và cài đặt lên thiết bị hoặc máy ảo:
   ```bash
   # Biên dịch APK bản debug
   ./gradlew :app:assembleDebug

   # Cài đặt trực tiếp lên thiết bị/AVD đang kết nối
   ./gradlew :app:installDebug
   ```

---

## Bộ dữ liệu nền & phạm vi công bố

Phạm vi dữ liệu cố định của TravelGo theo [`ADR-0004`](./docs/adr/0004-du-lieu-nen-co-dinh.md) và [`ADR-0007`](./docs/adr/0007-bo-sung-tram-tu-chieu-nguoc.md):

| Chỉ số / Thuộc tính | Giá trị chuẩn hoá | Ghi chú nghiệp vụ |
| --- | --- | --- |
| **Tổng số tuyến** | `129` tuyến | Gồm `124` tuyến phổ thông (dùng để tìm đường) và `5` tuyến đặc biệt (chỉ tra cứu). |
| **Tổng số chiều tuyến** | `256` chiều tuyến | Hai chiều của cùng tuyến là hai thực thể riêng, không giả định đối xứng (`GLOSSARY.md`). |
| **Tổng số trạm duy nhất** | `4.343` trạm | Định danh duy nhất theo `StationId`, toạ độ độc lập với tuyến. |
| **Tổng số lượt trạm** | `10.462` lượt trạm | Gồm `10.459` lượt gốc và `3` lượt trạm suy ra (`synthesized = true` tại `R8/0`, `R57/0`, `R130/1`; xem [`docs/data/gap-fills.md`](./docs/data/gap-fills.md)). |
| **Tài khoản & lưu trữ cá nhân** | Không đăng nhập | Địa điểm yêu thích và tuỳ chọn bán kính chỉ lưu cục bộ trên máy người dùng. |
| **Giới hạn công bố** | Dữ liệu cố định | Không đại diện cho mạng lưới hay biểu giá hiện hành ngoài thực địa; không theo dõi xe thời gian thực; mọi thời lượng đều là thời gian ước tính. |

---

## Kiểm thử & kiểm định chất lượng

Trước khi mở Pull Request, chạy các lệnh kiểm tra sau:

```bash
# 1. Unit tests và host Compose UI tests (Robolectric ở fontScale 1.0 & 1.3)
./gradlew :app:testDebugUnitTest

# 2. Kiểm tra tầng domain/ không phụ thuộc android.* và UI không vi phạm luật anti-slop
./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop

# 3. Kiểm tra tổng hợp trước khi mở PR (tests + Android Lint + purity + anti-slop + build APK)
./gradlew check :app:assembleDebug

# 4. Kiểm thử tích hợp & đo hiệu năng trên thiết bị/máy ảo kết nối
./gradlew :app:connectedDebugAndroidTest
```

---

## Quy trình phát triển & đóng góp

### Tài liệu chuẩn của dự án

- Thuật ngữ miền nghiệp vụ: [`GLOSSARY.md`](./GLOSSARY.md)
- Đặc tả tổng thể & User Stories: [SPEC `#17`](https://github.com/phantatdung233/TravelGo/issues/17)
- Quyết định kiến trúc: [`docs/adr/`](./docs/adr/) (`ADR-0001` đến `ADR-0007`+)
- Hệ thống thiết kế: [`DESIGN.md`](./DESIGN.md)
- Quy tắc thực thi cho agent & developer: [`AGENTS.md`](./AGENTS.md)
- Hướng dẫn từng ticket (18 vé): [`docs/tasks/TASK-01.md`](./docs/tasks/TASK-01.md) … [`TASK-13B.md`](./docs/tasks/TASK-13B.md), đồng bộ lên [GitHub Issues `#39`–`#56`](https://github.com/phantatdung233/TravelGo/issues) bằng `node .github/scripts/sync-issues.js`

### Quy trình 2 pha bắt buộc

Mỗi ticket thực hiện lần lượt qua 2 pha tách biệt theo [`AGENTS.md`](./AGENTS.md), không đọc thiết kế thô từ Figma MCP:

1. **Pha 1 (Logic & state first)**: Viết và kiểm thử model/thuật toán ở `domain/`, repository/adapter ở `data/`, cùng `UiState` / `ViewModel` của màn hình; chạy pass `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` trước khi dựng giao diện Compose.
2. **Pha 2 (UI assembly & verification)**: Đọc [`DESIGN.md`](./DESIGN.md), ghép giao diện bằng `androidx.compose.material3` primitives và các token động (`MaterialTheme.colorScheme`, `MaterialTheme.typography`, `Shapes`, `Spacing`), xử lý đủ 4 trạng thái (`Loading`, `Empty`, `Error`, `Success`), giữ tối đa 1 Primary CTA mỗi màn hình và chạy pass `./gradlew check :app:assembleDebug`.

### Nhánh Git & đồng bộ Issue

- `main`: nhánh ổn định để nghiệm thu từng mốc và nộp đồ án.
- `develop`: nhánh tích hợp chung của nhóm.
- `feature/<ten-nhanh>`: tách từ `develop` theo tên nhánh ghi trong từng tệp `docs/tasks/TASK-*.md` (ví dụ `git switch -c feature/baseline-data-pipeline develop`).
- Pull Request: mở PR từ `feature/*` về `develop` sau khi pass `./gradlew check :app:assembleDebug` và review chéo giữa các thành viên. Không sửa trực tiếp nội dung Issue trên web GitHub; chỉnh tại `docs/tasks/TASK-*.md` rồi chạy `node .github/scripts/sync-issues.js`.

---

## Lộ trình 3 milestones & phân công

Backlog gồm 18 issues (`#39`–`#56`, con của [SPEC `#17`](https://github.com/phantatdung233/TravelGo/issues/17)) chia thành 3 mốc bàn giao:

| Milestone | Mục tiêu bàn giao | Issues |
| --- | --- | --- |
| **Mốc 1: Dữ liệu nền, khung ứng dụng & bản đồ** *(24/11 – 07/12)* | Khung Compose M3 Dynamic Color 4 tab, chuẩn hoá & nạp 129 tuyến vào bộ nhớ, chốt thư viện bản đồ (`ADR-0008`), hoàn thiện `MapScreen` và `HomeScreen` | `#39`, `#40`, `#52`, `#41`, `#53` |
| **Mốc 2: Tra cứu, bản đồ, yêu thích & dịch vụ nền** *(08/12 – 21/12)* | Danh sách & chi tiết 129 tuyến, trạm gần `500 m`, địa điểm yêu thích Room, tìm kiếm hợp nhất, đường đi bộ + cache 30 ngày, cập nhật Firebase và bộ 20 ca đáp án chuẩn (`cases.json`) | `#47`, `#54`, `#48`, `#49`, `#50`, `#51`, `#45`, `#55` |
| **Mốc 3: Tìm đường A→B & nghiệm thu tổng thể** *(22/12 – 31/12)* | Thuật toán Dijkstra trạng thái A→B, `RouteSearchScreen`, `PlanDetailSheet` + vẽ phương án đa chặng, tìm địa chỉ Nominatim và nghiệm thu `20/20` ca trong `≤ 3 giây` | `#42`, `#43`, `#56`, `#44`, `#46` |

### Phân công thành viên

| Thành viên | Mảng phụ trách chính | Issues đảm nhận |
| --- | --- | --- |
| **Minh Đức** ([@mduc204](https://github.com/mduc204)) | Khung nền tảng M3, pipeline & repository dữ liệu nền 129 tuyến, bản đồ nền & màn chính, tra cứu tuyến & trạm gần | `#39`, `#40` *(+`#52`)*, `#41` *(+`#53`)*, `#47` *(+`#54`)*, `#48` |
| **LeeYooDak** ([@didatium](https://github.com/didatium)) | Địa điểm yêu thích & lộ trình quen thuộc, tìm kiếm hợp nhất một ô, dịch vụ & cache đường đi bộ thực tế, thuật toán Dijkstra A→B | `#49`, `#50`, `#51`, `#42` |
| **Phan Tất Dũng** ([@phantatdung233](https://github.com/phantatdung233)) | Màn tìm đường A→B & vẽ phương án đa chặng, tìm địa chỉ Nominatim, cập nhật dữ liệu nền Firebase, bộ 20 ca chuẩn & nghiệm thu tổng thể | `#43` *(+`#56`)*, `#44`, `#45`, `#46` *(+`#55`)* |

---

## Thông tin đồ án & ghi công

- Mục đích sử dụng: mã nguồn, dữ liệu chuẩn hoá và tài liệu của TravelGo phục vụ học tập và nghiên cứu học thuật.
- Bản đồ & dữ liệu địa lý: sử dụng dữ liệu từ OpenStreetMap (`© OpenStreetMap contributors`), tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/).
