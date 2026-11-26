# TravelGo — Ứng Dụng Tìm Đường & Tra Cứu Xe Buýt TP.HCM

[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF)](https://kotlinlang.org)
[![Android SDK](https://img.shields.io/badge/Android-API%2031%2B%20(12%2B)-3DDC84)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Compose%20BOM-2026.02.01-4285F4)](https://developer.android.com/compose)
[![Material 3](https://img.shields.io/badge/UI-Material%203%20Dynamic-6750A4)](./DESIGN.md)
[![Room & DataStore](https://img.shields.io/badge/Local%20Storage-Room%202.8.5-00897B)](https://developer.android.com/training/data-storage/room)
[![Tests](https://img.shields.io/badge/Tests-JUnit%204%20%2B%20Robolectric-25A162)](./app/src/test)
[![Design System](https://img.shields.io/badge/Design%20System-Google%20DESIGN.md-1A73E8)](./DESIGN.md)

Ứng dụng di động **TravelGo** xây dựng trên nền tảng **Kotlin + Jetpack Compose Material 3 (Dynamic Color)** kết hợp bản đồ **OpenStreetMap**, giúp người đi lại hằng ngày tại TP.HCM tra cứu tuyến/trạm và tìm hành trình xe buýt trên **Bộ dữ liệu nền cố định 129 tuyến** với giao diện tiếng Việt gọn nhẹ, thao tác chính không quá ba bước:

> `Mở app có sẵn 129 tuyến offline → Xem trạm gần 500 m / Tìm kiếm hợp nhất → Chọn điểm A→B → Nhận ≤ 3 phương án (≤ 1 lần chuyển tuyến + đường đi bộ thực tế) → Vẽ hành trình đa chặng lên bản đồ`

---

## Mục lục

- [Tính năng cốt lõi](#tính-năng-cốt-lõi)
- [Công nghệ sử dụng](#công-nghệ-sử-dụng)
- [Kiến trúc & Cấu trúc thư mục](#kiến-trúc--cấu-trúc-thư-mục)
- [Cài đặt & Khởi chạy](#cài-đặt--khởi-chạy)
- [Bộ dữ liệu nền & Phạm vi công bố](#bộ-dữ-liệu-nền--phạm-vi-công-bố)
- [Kiểm thử & Kiểm định chất lượng](#kiểm-thử--kiểm-định-chất-lượng)
- [Quy trình phát triển & Đóng góp](#quy-trình-phát-triển--đóng-góp)
- [Lộ trình 3 Milestones & Phân công](#lộ-trình-3-milestones--phân-công)
- [Thông tin đồ án & Ghi công](#thông-tin-đồ-án--ghi-công)

---

## Tính năng cốt lõi

| Phân hệ | Mô tả nghiệp vụ |
| --- | --- |
| **Tìm đường A→B bằng xe buýt** | Thuật toán **Dijkstra có trạng thái** (`ADR-0001`) trên `124` **Tuyến phổ thông**, tối đa `1` **Lần chuyển tuyến**, trả tối đa `3` **Phương án** đã khử trùng và chuyển đổi tức thời giữa 2 chế độ xếp hạng (`Ưu tiên ít chuyển tuyến` / `Ưu tiên nhanh`). |
| **Đường đi bộ & Vẽ bản đồ đa chặng** | Kết hợp **Đường đi bộ thực tế** ở hai đầu (`≤ 800 m`) và giữa hai trạm chuyển (`≤ 200 m`) kèm **Cache đường đi bộ** cục bộ 30 ngày (`ADR-0002`); vẽ phân biệt chặng đi bộ và từng chặng buýt trên bản đồ. |
| **Tra cứu Tuyến & Chiều tuyến** | Danh sách `129` **Tuyến** sắp xếp tự nhiên (`04 < 60-1 < 101`, `D2 < DL01`), tìm không dấu; chi tiết từng **Chiều tuyến** thật, minh bạch 3 trạng thái giá vé, công tắc bật/tắt **Đoạn minh hoạ** và gắn nhãn cho 3 **Lượt trạm suy ra** (`ADR-0007`). |
| **Trạm gần vị trí hiện tại** | Liệt kê các **Trạm** duy nhất theo `StationId` trong bán kính **Khoảng cách chim bay** mặc định `500 m` (tuỳ chọn `100 / 300 / 500 / 1000 m` lưu bằng DataStore), đồng bộ với marker trên bản đồ. |
| **Địa điểm yêu thích & Lộ trình quen thuộc** | Lưu cục bộ trên thiết bị qua Room; quản lý 2 **Nhãn dành riêng** (`Nhà`, `Nơi làm việc` — gán duy nhất, chuyển nhãn có xác nhận) và tìm đường một chạm `Nhà ↔ Nơi làm việc`. |
| **Tìm kiếm hợp nhất & Tìm địa chỉ** | Một ô tìm tức thời trong bộ nhớ cho Tuyến, Trạm, Địa điểm yêu thích; tách riêng tìm địa chỉ trực tuyến qua **Nominatim** bằng nút `Tìm` tường minh với giới hạn toàn cục `1 yêu cầu/giây` (`ADR-0006`). |
| **Cập nhật dữ liệu nền qua Firebase** | Nhúng sẵn gói dữ liệu nền trong APK để dùng ngay khi không có mạng; kiểm tra ngầm gói zip phiên bản mới từ Firebase Storage/Firestore, đối chiếu `sha256` trước khi kích hoạt và tự giữ bản cũ khi lỗi (`ADR-0003`). |

---

## Công nghệ sử dụng

| Tầng | Công nghệ / Thư viện | Vai trò |
| --- | --- | --- |
| **Ngôn ngữ & Build** | Kotlin `2.2.10`, AGP `9.4.1`, KSP `2.3.14` (`minSdk = 31`, `targetSdk = 37`) | Biên dịch ứng dụng Android đơn module từ Android 12+ (`ADR-0005`) |
| **UI Framework** | Jetpack Compose (`compose-bom 2026.02.01`) + Navigation-Compose `2.9.8` | Giao diện khai báo Material 3, khung điều hướng 4 tab (`NavigationBar`) và quản lý trạng thái `UiState` |
| **Design System** | Chuẩn Google [`DESIGN.md`](./DESIGN.md) + Material 3 **Dynamic Color** | Hệ token YAML chuẩn hoá vai trò màu động (`dynamicLightColorScheme` / `dynamicDarkColorScheme`), 5 kiểu chữ, lưới `4dp/8dp` & 4 trạng thái UI bắt buộc |
| **Bản đồ & Định vị** | OpenStreetMap (`MapLibre GL 13.7.1` / `osmdroid 6.1.20` — chốt qua `ADR-0008`) | Hiển thị bản đồ nền TP.HCM, marker trạm, **Đoạn hình dạng**, **Đoạn minh hoạ** và hành trình đa chặng |
| **Lưu trữ cục bộ** | Room `2.8.5` + DataStore Preferences `1.2.1` | Lưu **Địa điểm yêu thích**, **Cache đường đi bộ** 30 ngày, bán kính trạm gần và metadata phiên bản dữ liệu |
| **Mạng & Đám mây** | Retrofit `3.0.0`, OkHttp `5.3.2`, `kotlinx.serialization` `1.9.0`, Firebase BoM `35.2.0` | Truy vấn dịch vụ đi bộ, tìm địa chỉ Nominatim và tải gói cập nhật dữ liệu chỉ đọc từ Firebase Storage/Firestore |
| **Kiểm thử & Cổng chất lượng** | JUnit 4, Robolectric `4.16.1`, Compose UI Test, Android Lint, Gradle Custom Guards | Kiểm thử đơn vị, kiểm thử giao diện host ở cỡ chữ `1.0`/`1.3`, kiểm định `:app:verifyDomainPurity` và `:app:verifyUiAntiSlop` |

---

## Kiến trúc & Cấu trúc thư mục

Dự án tổ chức theo kiến trúc **Single-Module phân tầng (`domain` → `data` → `ui`)**, trong đó tầng `domain/` thuần Kotlin hoàn toàn độc lập với Android SDK, kết hợp bộ tài liệu *Single Source of Truth* ngay tại thư mục gốc:

```text
TravelGo/
├── DESIGN.md                            # Hệ thống thiết kế & Tokens chuẩn Google DESIGN.md
├── GLOSSARY.md                          # Từ điển thuật ngữ miền nghiệp vụ thống nhất
├── AGENTS.md                            # Quy tắc thực thi 2 Pha bắt buộc cho Agent & Developer
├── .github/
│   └── scripts/sync-issues.js           # Script đồng bộ docs/tasks/TASK-*.md lên GitHub Issues
├── data/
│   ├── raw/                             # 3 tệp dữ liệu gốc bất biến (.xyz) của 129 tuyến
│   └── tools/                           # Công cụ Python chuẩn hoá asset JSON & kiểm định toàn vẹn (#40)
├── docs/
│   ├── adr/                             # Quyết định kiến trúc (ADR-0001 → ADR-0007+)
│   ├── data/gap-fills.md                # Bằng chứng chốt sẵn 3 Lượt trạm suy ra từ chiều ngược
│   ├── tasks/                           # Nguồn chuẩn 18 hướng dẫn thực thi (TASK-01 → TASK-13B)
│   ├── agents/                          # Cấu hình Issue Tracker (gh CLI), Triage Labels & Domain Docs
│   └── firebase-setup.md                # Hướng dẫn thay thế google-services.json thật ở TASK-12
└── app/
    ├── google-services.json             # Tệp cấu hình giữ chỗ cho build cục bộ (xem docs/firebase-setup.md)
    └── src/
        ├── main/java/com/example/travelgo/
        │   ├── domain/                  # Model & thuật toán thuần Kotlin (cấm import android.*)
        │   ├── data/                    # Repository đọc asset, Room DAO, DataStore, Retrofit & Firebase
        │   └── ui/                      # Theme/Tokens (M3 Dynamic Color), MainScaffold 4 tab & ViewModels
        ├── test/                        # Unit tests & Host Compose UI tests (Robolectric)
        └── androidTest/                 # Instrumented tests & đo hiệu năng ≤ 3 giây trên thiết bị thật
```

---

## Cài đặt & Khởi chạy

### Yêu cầu môi trường

- **Android Studio** (tương thích Android Gradle Plugin `9.4+`) và **JDK 17+** (tự động tải qua Foojay Toolchain nếu chưa cài sẵn).
- **Thiết bị Android thật hoặc máy ảo (AVD)** chạy **Android 12 trở lên (`API 31+`)**.
- **Python `≥ 3.11`**: dùng khi chạy lại pipeline chuẩn hoá và kiểm định dữ liệu nền tại `data/tools/`.
- **Node.js `≥ 20` + GitHub CLI (`gh`)**: chỉ cần khi đồng bộ thay đổi từ `docs/tasks/` lên GitHub Issues.

### Các bước thiết lập

1. **Clone kho mã nguồn và chuyển sang nhánh phát triển**:
   ```bash
   git clone https://github.com/phantatdung233/TravelGo.git
   cd TravelGo
   git switch develop
   ```

2. **Kiểm tra dữ liệu nền & cấu hình Firebase**:
   - Dữ liệu gốc bất biến đã có sẵn tại `data/raw/{routes,routeinfo,stations}.xyz`; ứng dụng hoạt động offline ngay từ lần mở đầu mà **không cần đăng nhập** hay khóa API trả phí.
   - Tệp `app/google-services.json` hiện là cấu hình giữ chỗ phục vụ biên dịch cục bộ. Khi thực hiện cập nhật dữ liệu từ đám mây (`TASK-12` / `#45`), làm theo [`docs/firebase-setup.md`](./docs/firebase-setup.md).

3. **Biên dịch và cài đặt lên thiết bị / máy ảo**:
   ```bash
   # Biên dịch APK bản Debug
   ./gradlew :app:assembleDebug

   # Cài đặt trực tiếp lên thiết bị/AVD đang kết nối
   ./gradlew :app:installDebug
   ```

---

## Bộ dữ liệu nền & Phạm vi công bố

Theo [`ADR-0004`](./docs/adr/0004-du-lieu-nen-co-dinh.md) và [`ADR-0007`](./docs/adr/0007-bo-sung-tram-tu-chieu-nguoc.md), TravelGo công bố minh bạch phạm vi dữ liệu sử dụng trong đồ án:

| Chỉ số / Thuộc tính | Giá trị chuẩn hoá | Ghi chú nghiệp vụ |
| --- | --- | --- |
| **Tổng số Tuyến** | `129` tuyến | Gồm `124` **Tuyến phổ thông** (tham gia tìm đường) và `5` **Tuyến đặc biệt** (chỉ tra cứu). |
| **Tổng số Chiều tuyến** | `256` chiều tuyến | Hai chiều của cùng tuyến là hai thực thể độc lập; không giả định đối xứng (`GLOSSARY.md`). |
| **Tổng số Trạm duy nhất** | `4.343` trạm | Định danh duy nhất theo `StationId`, toạ độ độc lập với tuyến. |
| **Tổng số Lượt trạm** | `10.462` lượt trạm | Gồm `10.459` lượt gốc + `3` **Lượt trạm suy ra** (`synthesized = true` tại `R8/0`, `R57/0`, `R130/1` — xem [`docs/data/gap-fills.md`](./docs/data/gap-fills.md)). |
| **Tài khoản & Quyền riêng tư** | Không đăng nhập | Mọi dữ liệu cá nhân (**Địa điểm yêu thích**, cấu hình bán kính) chỉ lưu cục bộ trên máy người dùng. |
| **Giới hạn công bố** | Dữ liệu cố định | Không đại diện cho mạng lưới/biểu giá hiện hành ngoài thực địa; không có vị trí xe thời gian thực; mọi thời lượng là **Thời gian ước tính**. |

---

## Kiểm thử & Kiểm định chất lượng

Mọi thay đổi trước khi mở Pull Request đều phải vượt qua đầy đủ các cổng kiểm định tự động:

```bash
# 1. Chạy toàn bộ Unit Tests và Host Compose UI Tests (Robolectric ở fontScale 1.0 & 1.3)
./gradlew :app:testDebugUnitTest

# 2. Kiểm định độ tinh khiết tầng domain/ (cấm android.*) và chống AI Slop UI (cấm hardcode màu/typography/CTA thừa)
./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop

# 3. Cổng kiểm tra tổng hợp bắt buộc trước khi mở PR (Tests + Android Lint + Purity + Anti-Slop + Build APK)
./gradlew check :app:assembleDebug

# 4. Kiểm thử tích hợp & đo hiệu năng trên thiết bị/máy ảo kết nối (khi làm việc với Room/Map/20 ca nghiệm thu)
./gradlew :app:connectedDebugAndroidTest
```

---

## Quy trình phát triển & Đóng góp

### Nguồn sự thật duy nhất (*Single Sources of Truth*)

- **Thuật ngữ miền nghiệp vụ**: [`GLOSSARY.md`](./GLOSSARY.md)
- **Đặc tả tổng thể & User Stories**: [SPEC `#17`](https://github.com/phantatdung233/TravelGo/issues/17)
- **Quyết định kiến trúc**: [`docs/adr/`](./docs/adr/) (`ADR-0001` → `ADR-0007`+)
- **Hệ thống thiết kế & Chống AI Slop**: [`DESIGN.md`](./DESIGN.md)
- **Quy tắc thực thi Agent & Developer**: [`AGENTS.md`](./AGENTS.md)
- **Backlog thực thi (18 Tracer-Bullet Tickets)**: [`docs/tasks/TASK-01.md`](./docs/tasks/TASK-01.md) … [`TASK-13B.md`](./docs/tasks/TASK-13B.md) (đồng bộ một chiều lên [GitHub Issues `#39`–`#56`](https://github.com/phantatdung233/TravelGo/issues) qua `node .github/scripts/sync-issues.js`)

### Quy tắc thực thi 2 Pha bắt buộc

Mỗi ticket bắt buộc triển khai tuần tự qua **2 pha tách biệt** (chi tiết trong [`AGENTS.md`](./AGENTS.md); tuyệt đối không đọc thiết kế thô từ Figma MCP):

1. **Pha 1 — Logic & State First**: Hoàn thiện model/thuật toán ở `domain/`, repository/adapter ở `data/`, cùng `UiState` / `ViewModel` của màn hình và chạy xanh `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` **trước khi** lắp ghép giao diện Compose.
2. **Pha 2 — UI Assembly & Verification**: Đọc [`DESIGN.md`](./DESIGN.md), dựng giao diện thuần bằng `androidx.compose.material3` primitives và các token động (`MaterialTheme.colorScheme`, `MaterialTheme.typography`, `Shapes`, `Spacing`), bao phủ đủ **4 trạng thái bắt buộc** (`Loading`, `Empty`, `Error`, `Success`), tối đa **1 Primary CTA** mỗi màn hình và chạy xanh `./gradlew check :app:assembleDebug`.

### Chiến lược nhánh Git & Đồng bộ Issue

- **`main`**: Nhánh ổn định phục vụ nghiệm thu từng Milestone và nộp đồ án.
- **`develop`**: Nhánh tích hợp phát triển chung của nhóm.
- **`feature/<ten-nhanh>`**: Tách từ `develop` theo đúng tên nhánh quy định trong từng tệp `docs/tasks/TASK-*.md` (ví dụ: `git switch -c feature/baseline-data-pipeline develop`).
- **Pull Request**: Mở PR từ `feature/*` về `develop` sau khi vượt qua `./gradlew check :app:assembleDebug` và thực hiện review chéo giữa các thành viên. Không sửa tay nội dung Issue trên web GitHub — mọi cập nhật phạm vi phải chỉnh tại `docs/tasks/TASK-*.md` rồi chạy `node .github/scripts/sync-issues.js`.

---

## Lộ trình 3 Milestones & Phân công

Backlog gồm **18 Tracer-Bullet Issues** (`#39`–`#56`, con của [SPEC `#17`](https://github.com/phantatdung233/TravelGo/issues/17)) chia thành **3 Mốc bàn giao hướng kết quả Demo**:

| Milestone | Mục tiêu bàn giao có thể Demo | Issues |
| --- | --- | --- |
| **Mốc 1: Dữ Liệu Nền, Khung Ứng Dụng & Bản Đồ** *(24/11 – 07/12)* | Khung Compose M3 Dynamic Color 4 tab, chuẩn hoá & nạp 129 tuyến vào bộ nhớ, chốt thư viện bản đồ (`ADR-0008`), hoàn thiện `MapScreen` & `HomeScreen` | `#39`, `#40`, `#52`, `#41`, `#53` |
| **Mốc 2: Tra Cứu, Bản Đồ, Yêu Thích & Dịch Vụ Nền** *(08/12 – 21/12)* | Tra cứu danh sách/chi tiết 129 tuyến, trạm gần `500 m`, địa điểm yêu thích Room, tìm kiếm hợp nhất, đường đi bộ + cache 30 ngày, cập nhật Firebase và bộ 20 ca đáp án chuẩn (`cases.json`) | `#47`, `#54`, `#48`, `#49`, `#50`, `#51`, `#45`, `#55` |
| **Mốc 3: Tìm Đường A→B & Nghiệm Thu Tổng Thể** *(22/12 – 31/12)* | Thuật toán Dijkstra trạng thái A→B, `RouteSearchScreen`, `PlanDetailSheet` + vẽ phương án đa chặng, tìm địa chỉ Nominatim và nghiệm thu `20/20` ca trong `≤ 3 giây` | `#42`, `#43`, `#56`, `#44`, `#46` |

### Phân công thành viên

| Thành viên | Mảng phụ trách chính | Issues đảm nhận |
| --- | --- | --- |
| **Minh Đức** ([@mduc204](https://github.com/mduc204)) | Khung nền tảng M3, Pipeline & Repository dữ liệu nền 129 tuyến, Bản đồ nền & Màn chính, Tra cứu Tuyến & Trạm gần | `#39`, `#40` *(+`#52`)*, `#41` *(+`#53`)*, `#47` *(+`#54`)*, `#48` |
| **LeeYooDak** ([@didatium](https://github.com/didatium)) | Địa điểm yêu thích & Lộ trình quen thuộc, Tìm kiếm hợp nhất một ô, Dịch vụ & Cache đường đi bộ thực tế, Thuật toán Dijkstra A→B | `#49`, `#50`, `#51`, `#42` |
| **Phan Tất Dũng** ([@phantatdung233](https://github.com/phantatdung233)) | Giao diện Tìm đường A→B & Vẽ phương án đa chặng, Tìm địa chỉ Nominatim, Cập nhật dữ liệu nền Firebase, Bộ 20 ca chuẩn & Nghiệm thu tổng thể | `#43` *(+`#56`)*, `#44`, `#45`, `#46` *(+`#55`)* |

---

## Thông tin đồ án & Ghi công

- **Mục đích sử dụng**: Mã nguồn, bộ dữ liệu chuẩn hoá và tài liệu kiến trúc của **TravelGo** phục vụ mục đích học tập, giảng dạy và nghiên cứu học thuật.
- **Ghi công bản đồ & dữ liệu địa lý**: Bản đồ nền và dịch vụ tìm kiếm địa chỉ sử dụng dữ liệu từ **OpenStreetMap** — `© OpenStreetMap contributors`, tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/).
