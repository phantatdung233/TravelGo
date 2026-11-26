# TravelGo

Ứng dụng Android tra cứu tuyến, trạm và tìm đường xe buýt hằng ngày tại TP.HCM trên **Bộ dữ liệu nền cố định 129 tuyến**, xây dựng bằng **Kotlin + Jetpack Compose Material 3 (Dynamic Color)**.

> **Phạm vi dữ liệu & Giới hạn công bố**: TravelGo vận hành trên bộ dữ liệu nền cố định (`129` tuyến, `256` chiều tuyến, `4.343` trạm) phục vụ kiểm chứng thuật toán và trải nghiệm người dùng — **không** đại diện cho mạng lưới hay biểu giá xe buýt hiện hành ngoài thực địa (`ADR-0004`). Ứng dụng không yêu cầu đăng nhập, không theo dõi xe thời gian thực, và mọi thông số thời gian đều là **Thời gian ước tính**.

---

## 1. Tính năng chính (MVP)

- **Tìm đường A→B bằng xe buýt (`≤ 1` Lần chuyển tuyến)**:
  - Thuật toán **Dijkstra có trạng thái** trên đồ thị trạm–chiều tuyến (`ADR-0001`), chỉ xét nhóm **Tuyến phổ thông** (`124` tuyến).
  - Kết hợp **Đường đi bộ thực tế** ở hai đầu (`≤ 800 m`) và khi chuyển trạm (`≤ 200 m`), lưu **Cache đường đi bộ** cục bộ 30 ngày theo khoá toạ độ làm tròn 4 chữ số (`ADR-0002`).
  - Trả tối đa `3` **Phương án**, hỗ trợ đổi tức thời giữa 2 chế độ xếp hạng (`Ưu tiên ít chuyển tuyến` / `Ưu tiên nhanh`) và vẽ lộ trình đa chặng lên bản đồ.
- **Tra cứu Tuyến & Trạm**:
  - Danh sách `129` **Tuyến** sắp xếp tự nhiên (`04 < 60-1 < 101`, `D2 < DL01`), tìm kiếm tiếng Việt không dấu theo số hiệu và tên tuyến/trạm.
  - Chi tiết tuyến theo từng **Chiều tuyến** thật (`trạm đầu → trạm cuối`), hiển thị minh bạch 3 trạng thái giá vé (đủ dữ liệu / thiếu giá vé / giá vé chưa thống nhất), phân biệt **Đoạn hình dạng** với **Đoạn minh hoạ** (có công tắc bật/tắt) và gắn nhãn rõ cho 3 **Lượt trạm suy ra** (`ADR-0007`).
- **Trạm gần vị trí hiện tại**:
  - Liệt kê các **Trạm** duy nhất theo `StationId` trong bán kính **Khoảng cách chim bay** (mặc định `500 m`, tuỳ chỉnh `100 / 300 / 500 / 1000 m` lưu qua DataStore) đồng bộ với marker trên bản đồ.
- **Địa điểm yêu thích & Lộ trình quen thuộc**:
  - Lưu trữ cục bộ bằng Room; quản lý hai **Nhãn dành riêng** (`Nhà`, `Nơi làm việc` — chuyển nhãn có xác nhận, không nhân bản) và mở tìm đường một chạm `Nhà ↔ Nơi làm việc`.
- **Tìm kiếm hợp nhất & Tìm địa chỉ**:
  - Tìm tức thời trong bộ nhớ cho Tuyến, Trạm và Địa điểm yêu thích; tách riêng hành động tìm địa chỉ qua Nominatim bằng nút `Tìm` tường minh kèm bộ giới hạn `1 yêu cầu/giây` toàn cục (`ADR-0006`).
- **Cập nhật dữ liệu nền chỉ đọc qua Firebase**:
  - Nhúng sẵn bộ dữ liệu nền trong APK để dùng ngay từ lần mở đầu không cần mạng; kiểm tra ngầm gói cập nhật zip từ Firebase Storage/Firestore, xác thực `sha256` và cấu trúc trước khi chuyển nguồn, tự động giữ bản cũ nếu có lỗi (`ADR-0003`).

---

## 2. Công nghệ & Kiến trúc

### Ngăn xếp kỹ thuật

| Thành phần | Công nghệ / Phiên bản |
| :--- | :--- |
| Ngôn ngữ & Build | Kotlin `2.2.10`, Android Gradle Plugin `9.4.1`, KSP `2.3.14` |
| SDK mục tiêu | `minSdk = 31` (Android 12+), `targetSdk = 37`, `compileSdk = 37` |
| Giao diện & Chủ đề | Jetpack Compose (`compose-bom 2026.02.01`), Material 3 **Dynamic Color** bắt buộc (`ADR-0005`), Navigation-Compose |
| Lưu trữ cục bộ | Room `2.8.5` (yêu thích & cache đường đi bộ), DataStore Preferences `1.2.1` |
| Mạng & Dữ liệu | Retrofit `3.0.0`, OkHttp `5.3.2`, `kotlinx.serialization` `1.9.0`, Firebase BoM `35.2.0` (Storage, Firestore) |
| Bản đồ | OpenStreetMap (`MapLibre GL` / `osmdroid` — chốt qua spike `ADR-0008`) |
| Kiểm thử & Chất lượng | JUnit 4, Robolectric `4.16.1`, Compose UI Test, Android Lint, `:app:verifyDomainPurity`, `:app:verifyUiAntiSlop` |

### Cấu trúc thư mục

```text
TravelGo/
├── app/
│   ├── google-services.json              # Tệp giữ chỗ cho TASK-01 (xem docs/firebase-setup.md)
│   └── src/
│       ├── main/java/com/example/travelgo/
│       │   ├── domain/                   # Model & thuật toán thuần Kotlin (cấm import android.*)
│       │   ├── data/                     # Adapter đọc asset, Room, DataStore, dịch vụ mạng
│       │   └── ui/                       # Theme/tokens, điều hướng 4 tab và các màn hình Compose M3
│       ├── test/                         # Unit tests & host Compose UI tests (Robolectric)
│       └── androidTest/                  # Instrumented tests & đo hiệu năng trên thiết bị thật
├── data/
│   └── raw/                              # 3 tệp dữ liệu gốc bất biến (.xyz) của 129 tuyến
├── docs/
│   ├── adr/                              # Quyết định kiến trúc (ADR-0001 → ADR-0007+)
│   ├── data/gap-fills.md                 # Bằng chứng 3 lượt trạm suy ra từ chiều ngược
│   ├── tasks/                            # Nguồn chuẩn 18 hướng dẫn thực thi (TASK-01 → TASK-13B)
│   ├── agents/                           # Cấu hình issue tracker, nhãn triage và quy ước miền
│   └── firebase-setup.md                 # Hướng dẫn đặt google-services.json thật ở TASK-12
├── .github/scripts/sync-issues.js        # Đồng bộ docs/tasks/TASK-*.md lên GitHub Issues
├── DESIGN.md                             # Đặc tả Design System chuẩn Google DESIGN.md
├── GLOSSARY.md                           # Từ điển thuật ngữ miền nghiệp vụ thống nhất
└── AGENTS.md                             # Quy tắc thực thi 2 pha dành cho coding agents
```

---

## 3. Cài đặt & Lệnh kiểm tra

### Yêu cầu môi trường
- **Android Studio** (hỗ trợ AGP `9.4+`) và **JDK 17+** (Gradle tự động tải qua Foojay Toolchain nếu thiếu).
- Thiết bị thật hoặc máy ảo chạy **Android 12 trở lên (`API 31+`)**.
- **Python `≥ 3.11`** (dành cho bộ công cụ chuẩn hoá & kiểm định dữ liệu ở `data/tools/`).
- **Node.js `≥ 20`** và **`gh` CLI** (nếu cần đồng bộ `docs/tasks/` lên GitHub Issues).

### Các lệnh Gradle thường dùng

```bash
# Biên dịch APK bản debug
./gradlew :app:assembleDebug

# Chạy toàn bộ unit tests và host Compose UI tests (Robolectric)
./gradlew :app:testDebugUnitTest

# Kiểm tra độ tinh khiết tầng domain/ và luật chống hardcode UI (anti-slop)
./gradlew :app:verifyDomainPurity :app:verifyUiAntiSlop

# Kiểm tra tổng hợp trước khi mở PR (tests + lint + purity + anti-slop)
./gradlew check

# Chạy kiểm thử tích hợp trên thiết bị/máy ảo đang kết nối
./gradlew :app:connectedDebugAndroidTest
```

---

## 4. Quy trình phát triển & Quản lý nhánh

### Mô hình nhánh Git
- **`main`**: Nhánh ổn định phục vụ nghiệm thu theo từng mốc (Milestone).
- **`develop`**: Nhánh tích hợp phát triển chung. Mọi nhánh tính năng mới được tách ra từ `develop` và mở Pull Request gộp ngược về `develop`.
- **`feature/<ten-nhanh>`**: Nhánh làm việc riêng cho từng ticket theo đúng trường **Nhánh làm việc** ghi trong `docs/tasks/TASK-*.md` (ví dụ `feature/baseline-data-pipeline`).

### Quy trình 2 Pha cho mỗi Ticket (xem chi tiết tại [`AGENTS.md`](./AGENTS.md))
1. **Pha 1 — Logic & State First**: Xây dựng và kiểm thử xong tầng `domain/`, `data/`, `UiState` / `ViewModel` (`./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` xanh) trước khi dựng giao diện.
2. **Pha 2 — UI Assembly & Verification**: Lắp ghép giao diện bám sát [`DESIGN.md`](./DESIGN.md) bằng các thành phần `androidx.compose.material3` và token động, đảm bảo đủ 4 trạng thái (`Loading`, `Empty`, `Error`, `Success`) và vượt qua `./gradlew check :app:assembleDebug` ở cả cỡ chữ `1.0` và `1.3`.

### Lộ trình 3 Mốc thực hiện

| Mốc | Thời gian | Phạm vi Ticket | Mục tiêu bàn giao |
| :--- | :--- | :--- | :--- |
| **Mốc 1** | `24/11 – 07/12` | `TASK-01`, `02A`, `02B`, `03A`, `03B` | Khung ứng dụng M3 động, chuẩn hoá & nạp 129 tuyến, chốt thư viện bản đồ (`ADR-0008`), `MapScreen` & `HomeScreen`. |
| **Mốc 2** | `08/12 – 21/12` | `TASK-04A`, `04B`, `05`, `06`, `07`, `08`, `12`, `13A` | Tra cứu tuyến/trạm, trạm gần 500 m, yêu thích, tìm kiếm hợp nhất, đường đi bộ + cache, cập nhật Firebase, bộ 20 ca đáp án chuẩn. |
| **Mốc 3** | `22/12 – 31/12` | `TASK-09`, `10A`, `10B`, `11`, `13B` | Thuật toán Dijkstra A→B, màn tìm đường & vẽ lộ trình đa chặng, tìm địa chỉ Nominatim, nghiệm thu `20/20` ca với thời gian `≤ 3 giây`. |

---

## 5. Tài liệu tham chiếu & Ghi công

- **Đặc tả tổng thể (Spec)**: [GitHub Issue #17](https://github.com/phantatdung233/TravelGo/issues/17)
- **Từ điển miền nghiệp vụ**: [`GLOSSARY.md`](./GLOSSARY.md)
- **Hệ thống thiết kế (Google `DESIGN.md`)**: [`DESIGN.md`](./DESIGN.md)
- **Quyết định kiến trúc**: [`docs/adr/`](./docs/adr/)
- **Ghi công bản đồ & dữ liệu địa lý**: Bản đồ nền và dịch vụ tìm kiếm địa chỉ sử dụng dữ liệu từ **OpenStreetMap** — `© OpenStreetMap contributors` (tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/)).
