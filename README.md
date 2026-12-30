# TravelGo

Ứng dụng Android tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM, viết bằng Kotlin, Jetpack Compose Material 3 và bản đồ OpenStreetMap. Ứng dụng nhúng sẵn bộ dữ liệu nền 118 tuyến xe buýt đầy đủ dữ liệu để dùng ngay khi ngoại tuyến, không yêu cầu đăng nhập.

## Tính năng chính

- **Tra cứu tuyến & chi tiết lộ trình**: Lọc 118 tuyến theo nhóm (`Tất cả`, `Đã lưu`, `Trợ giá`, `VinBus`), tìm kiếm không dấu, xem bản đồ chiều đi/chiều về, giờ hoạt động, giá vé, giãn cách và danh sách trạm dừng.
- **Bản đồ & trạm gần**: Hiển thị các trạm quanh vị trí hiện tại trên nền OpenStreetMap, xem tuyến đi qua trạm, tìm trạm/tuyến/địa chỉ trực tiếp trên bản đồ và mở tìm đường nhanh.
- **Tìm đường A→B**: Tính tối đa 3 phương án xe buýt (tối đa 1 lần chuyển tuyến) kết hợp đường đi bộ thực tế (cache cục bộ 30 ngày), hỗ trợ 3 chế độ sắp xếp `Ít chuyển`, `Nhanh nhất`, `Đi bộ ít` và vẽ chi tiết từng chặng lên bản đồ.
- **Địa điểm & tuyến yêu thích**: Lưu cục bộ bằng Room; ghim `Nhà` và `Nơi làm` để tìm đường một chạm từ Trang chính.
- **Tiện ích đi buýt**: Lịch sử tìm đường gần đây, bảng tóm tắt giá vé & hướng dẫn đi buýt, chuyển đổi giao diện `Theo hệ thống / Sáng / Tối`.
- **Cập nhật dữ liệu nền**: Kiểm tra và tải gói dữ liệu mới từ Firebase Storage/Firestore, đối chiếu mã `SHA-256` trước khi áp dụng và giữ nguyên bản hiện tại nếu có lỗi.

## Công nghệ sử dụng

| Thành phần | Công nghệ |
| --- | --- |
| Nền tảng | Kotlin 2.2, Android Gradle Plugin 9.4 (`minSdk = 26`, `targetSdk = 37`, `com.travelgo.app`) |
| Giao diện | Jetpack Compose Material 3, Navigation Compose, font Be Vietnam Pro nhúng offline |
| Dependency Injection | Dagger Hilt (KSP) + `hilt-navigation-compose` |
| Bản đồ | OpenStreetMap qua `osmdroid` |
| Lưu trữ cục bộ | Room (schema v4), DataStore Preferences |
| Mạng & cập nhật | OkHttp, `kotlinx.serialization`, Firebase Storage/Firestore |
| Kiểm thử | JUnit 4, Robolectric, Hilt Testing, Compose UI Test, Android Lint |

## Cấu trúc thư mục

Ứng dụng tổ chức theo kiến trúc **Package-by-Feature** trong một Gradle module duy nhất (`:app`) với các hợp đồng dùng chung nằm tại `core/` và 10 feature cô lập trong `feature/`:

    TravelGo/
    ├── app/
    │   ├── build.gradle.kts                  # Cấu hình build & 3 guard: purity, anti-slop, feature isolation
    │   ├── google-services.json              # Tệp giữ chỗ Firebase (thay bằng tệp thật khi bật cập nhật)
    │   └── src/
    │       ├── main/
    │       │   ├── assets/baseline/          # Dữ liệu nền chuẩn hoá (118 tuyến, 236 chiều, 4.279 trạm)
    │       │   ├── java/com/travelgo/app/
    │       │   │   ├── TravelGoApplication.kt / MainActivity.kt  # Điểm khởi tạo Hilt
    │       │   │   ├── navigation/           # MainScaffold, TravelGoBottomBar, TravelGoNavHost
    │       │   │   ├── core/                 # model, domain, baseline, database, location, designsystem
    │       │   │   └── feature/              # 10 feature cô lập: home, map, routes, journey, favorites,
    │       │   │                             # placesearch, history, fareguide, dataupdate, settings
    │       │   ├── keepRules/                # Quy tắc giữ mã khi tối ưu bản phát hành
    │       │   └── res/                      # Font Be Vietnam Pro, biểu tượng & cấu hình tài nguyên
    │       ├── debug/                        # HiltTestActivity dùng cho Compose + Hilt tests
    │       ├── test/                         # Cây kiểm thử phản chiếu 1-1 + 22 ca nghiệm thu (acceptance)
    │       └── androidTest/                  # Kiểm thử hiệu năng trên thiết bị/máy ảo
    ├── tools/
    │   └── baseline-data/
    │       ├── raw/                          # Dữ liệu nguồn gốc (.xyz)
    │       └── scripts/                      # Bộ chuẩn hoá, kiểm định & phát hành Python
    ├── docs/
    │   ├── adr/                              # Quyết định kiến trúc (ADR 0001–0009)
    │   ├── qa/acceptance-cases.md            # Bảng 22 ca nghiệm thu tìm đường chuẩn
    │   ├── data-report.md                    # Báo cáo thống kê dữ liệu nền sau chuẩn hoá
    │   └── firebase.md                       # Hướng dẫn cấu hình & phát hành gói dữ liệu Firebase
    ├── gradle/                               # Version catalog (libs.versions.toml) & Gradle wrapper
    ├── AGENTS.md                             # Hướng dẫn build & quy trình kiểm chứng
    ├── DESIGN.md                             # Hệ thiết kế Material 3
    ├── GLOSSARY.md                           # Thuật ngữ chuẩn của ứng dụng
    └── README.md

## Cài đặt & khởi chạy

**Yêu cầu**: Android Studio hỗ trợ AGP 9.4+, JDK 17+, thiết bị hoặc máy ảo Android 8.0+ (`API 26+`).

1. Tải mã nguồn về máy bằng lệnh `git clone https://github.com/phantatdung233/TravelGo.git` rồi mở thư mục dự án trong Android Studio.
2. Biên dịch bản debug bằng lệnh `./gradlew :app:assembleDebug` hoặc cài thẳng lên thiết bị đang kết nối bằng `./gradlew :app:installDebug`.
3. Ứng dụng hoạt động ngay với dữ liệu nhúng sẵn và tệp giữ chỗ `app/google-services.json`. Nếu cần bật cập nhật dữ liệu từ xa qua Firebase, xem hướng dẫn tại [docs/firebase.md](./docs/firebase.md).

## Kiểm thử

- Chạy toàn bộ unit test và host Compose UI test: `./gradlew :app:testDebugUnitTest`
- Kiểm tra toàn diện trước khi tạo PR (tests, Android Lint, 3 guard `verifyDomainPurity` / `verifyUiAntiSlop` / `verifyFeatureIsolation`, đóng gói APK): `./gradlew check :app:assembleDebug`
- Kiểm định bộ dữ liệu nền Python: `python3 -B tools/baseline-data/scripts/validate.py && python3 -B -m unittest discover -s tools/baseline-data/scripts`
- Chạy kiểm thử tích hợp trên thiết bị/máy ảo kết nối: `./gradlew :app:connectedDebugAndroidTest`

## Dữ liệu nền & ghi công

- Bộ dữ liệu nền cố định gồm **118 tuyến phổ thông** đầy đủ dữ liệu (đã lọc bỏ các tuyến đặc biệt hoặc thiếu dữ liệu ở bước chuẩn hoá), **236 chiều tuyến**, **4.279 trạm** và **9.888 lượt trạm** (xem [docs/data-report.md](./docs/data-report.md)).
- Ứng dụng không theo dõi vị trí xe thời gian thực; mọi thời lượng chuyến đi đều là ước tính phục vụ học tập và nghiên cứu.
- Thành viên thực hiện: Minh Đức ([@mduc204](https://github.com/mduc204)), LeeYooDak ([@didatium](https://github.com/didatium)), Phan Tất Dũng ([@phantatdung233](https://github.com/phantatdung233)).
- Bản đồ và dữ liệu địa chỉ sử dụng nguồn từ OpenStreetMap (`© OpenStreetMap contributors`), tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/).
