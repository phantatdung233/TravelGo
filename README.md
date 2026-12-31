# TravelGo

Hệ thống tra cứu và tìm đường xe buýt hằng ngày tại TP.HCM gồm **ứng dụng Android** (`app/`), **Backend SQLite CMS API** (`backend/`) và **Web Admin CMS** (`admin-web/`) trong cùng một monorepo. Backend SQLite là nguồn chân lý duy nhất cho **Bộ dữ liệu nền** (khởi tạo 118 tuyến phổ thông); ứng dụng Android tải gói snapshot `.zip` (~800 KB) kèm kiểm tra `SHA-256` ở lần mở đầu tiên, sau đó lưu cache cục bộ để tra cứu và tìm đường hoàn toàn ngoại tuyến mà không yêu cầu đăng nhập.

## Tính năng chính

- **Tra cứu tuyến & chi tiết lộ trình (Android)**: Lọc tuyến theo nhóm (`Tất cả`, `Đã lưu`, `Trợ giá`, `VinBus`), tìm kiếm không dấu, xem bản đồ chiều đi/chiều về, giờ hoạt động, giá vé, giãn cách và danh sách trạm dừng.
- **Bản đồ & trạm gần (Android)**: Hiển thị các trạm quanh vị trí hiện tại trên nền OpenStreetMap, xem tuyến đi qua trạm, tìm trạm/tuyến/địa chỉ trực tiếp trên bản đồ và mở tìm đường nhanh.
- **Tìm đường A→B (Android)**: Tính tối đa 3 phương án xe buýt (tối đa 1 lần chuyển tuyến) kết hợp đường đi bộ thực tế (cache cục bộ 30 ngày), hỗ trợ 3 chế độ sắp xếp `Ít chuyển`, `Nhanh nhất`, `Đi bộ ít` và vẽ chi tiết từng chặng lên bản đồ.
- **Địa điểm & tuyến yêu thích (Android)**: Lưu cục bộ bằng Room v4; ghim `Nhà` và `Nơi làm` để tìm đường một chạm từ Trang chính, kèm lịch sử tìm đường gần đây, bảng hướng dẫn giá vé và giao diện `Theo hệ thống / Sáng / Tối`.
- **Đồng bộ Snapshot HTTP & ngoại tuyến (Android)**: Lần đầu khởi động hiển thị `InitialSyncScreen` tải gói dữ liệu từ Backend, đối chiếu `SHA-256` và cấu trúc trước khi kích hoạt; các lần sau mở ngay từ cache cục bộ và tự động kiểm tra bản mới ngầm (hỗ trợ kiểm tra thủ công trong **Cài đặt → Phiên bản dữ liệu** và đổi URL server trong bản debug).
- **Quản trị dữ liệu & phát hành (Backend + Web Admin)**: Đăng nhập bảo vệ bằng mật khẩu quản trị, CRUD **Tuyến** (`DRAFT`/`PUBLISHED`/`ARCHIVED`), quản lý **Trạm** kéo-thả trực tiếp trên bản đồ OpenStreetMap, biên tập **Chiều tuyến** / **Lượt trạm** với **Auto-snap bám đường** và chỉnh tay đỉnh polyline, kiểm định toàn vẹn, **Publish** SemVer và **Rollback** một chạm.

## Công nghệ sử dụng

| Thành phần | Công nghệ |
| --- | --- |
| Android (`app/`) | Kotlin 2.2, AGP 9.4 (`minSdk = 26`, `targetSdk = 37`, `com.travelgo.app`), Jetpack Compose Material 3, Navigation Compose, Dagger Hilt (KSP), `osmdroid`, Room v4, DataStore Preferences, OkHttp, `kotlinx.serialization` |
| Backend (`backend/`) | Node.js (`>= 22.5`), TypeScript 5.8, Fastify 5 (`@fastify/static` same-origin SPA), `@libsql/client` (SQLite cục bộ / Turso Cloud), Zod, JSZip, Vitest |
| Web Admin (`admin-web/`) | React 19, Vite 6, TypeScript 5.8, Tailwind CSS 4, Leaflet (OpenStreetMap), React Router 7, Vitest + Testing Library |
| Kiểm thử Android | JUnit 4, OkHttp `MockWebServer`, Robolectric, Hilt Testing, Compose UI Test, Android Lint |

## Cấu trúc thư mục

```text
TravelGo/
├── .github/workflows/                        # CI 3 stack (ci.yml) & phát hành APK ký số (android-release.yml)
├── app/                                      # Ứng dụng Android (single-module Package-by-Feature)
│   ├── build.gradle.kts                      # Cấu hình build, API_BASE_URL & 3 architecture guards
│   └── src/
│       ├── main/
│       │   ├── java/com/travelgo/app/
│       │   │   ├── TravelGoApplication.kt / MainActivity.kt  # Hilt root & điều phối InitialSyncScreen
│       │   │   ├── navigation/               # TravelGoAppEntry, MainScaffold, TravelGoBottomBar, TravelGoNavHost
│       │   │   ├── core/                     # model, domain, baseline, database, location, designsystem
│       │   │   └── feature/                  # 10 feature cô lập: home, map, routes, journey, favorites,
│       │   │                                 # placesearch, history, fareguide, dataupdate, settings
│       │   ├── keepRules/                    # Quy tắc giữ mã bản phát hành
│       │   └── res/                          # Font Be Vietnam Pro, biểu tượng & tài nguyên
│       ├── debug/                            # AndroidManifest (usesCleartextTraffic debug) & HiltTestActivity
│       ├── test/                             # Unit/Compose/Hilt tests, fixture nền test-only & 22 ca nghiệm thu
│       └── androidTest/                      # Kiểm thử tích hợp/hiệu năng trên thiết bị/máy ảo
├── backend/                                  # Backend SQLite CMS & Public Snapshot HTTP API
│   ├── .env.example                          # Mẫu biến môi trường (.env)
│   ├── seed/raw/                             # Dữ liệu nguồn gốc (.xyz) nạp khởi tạo 118 tuyến
│   ├── src/                                  # Fastify routes, auth, SQLite db, validation, publish/rollback, ReleaseStorage
│   └── test/                                 # Vitest integration tests (auth, CRUD, validation, snap, publish/rollback)
├── admin-web/                                # Web Admin CMS SPA (React + Leaflet)
│   └── src/                                  # Auth, Routes, Stops Map, Direction/Path Editor, Releases UI & tests
├── docs/
│   ├── adr/                                  # Quyết định kiến trúc (ADR 0001–0009)
│   ├── qa/acceptance-cases.md                # Bảng 22 ca nghiệm thu tìm đường chuẩn
│   ├── backend-admin.md                      # Hướng dẫn cài đặt, vận hành Backend & Web Admin
│   ├── production-deploy.md                  # Hướng dẫn triển khai & vận hành Production miễn phí ($0)
│   └── data-report.md                        # Báo cáo thống kê bộ dữ liệu nền 118 tuyến
├── scripts/
│   └── production-setup-wizard.sh            # Script wizard tương tác thiết lập hạ tầng Production ($0)
├── Dockerfile                                # Docker đa tầng gộp Backend CMS + Web Admin same-origin
├── render.yaml                               # Blueprint triển khai Render Free (nhánh main)
├── gradle/                                   # Version catalog (libs.versions.toml) & Gradle wrapper
├── AGENTS.md                                 # Hướng dẫn build & kiểm chứng cho monorepo
├── DESIGN.md                                 # Hệ thiết kế Material 3
├── GLOSSARY.md                               # Thuật ngữ chuẩn của hệ thống
└── README.md
```

## Cài đặt & khởi chạy

**Yêu cầu**:
- **Backend & Web Admin**: Node.js `>= 22.5` (khuyến nghị Node 24/26 có `node:sqlite`), npm.
- **Android**: Android Studio hỗ trợ AGP 9.4+, JDK 17+, thiết bị hoặc máy ảo Android 8.0+ (`API 26+`).

### 1. Khởi chạy Backend & nạp dữ liệu gốc (`1.0.0`)

```bash
cp backend/.env.example backend/.env
cd backend && npm ci && npm run seed && npm run dev
```

Backend mặc định lắng nghe tại `http://localhost:3001` (sẵn sàng phục vụ bản `1.0.0` tại `/api/releases/latest`).

### 2. Khởi chạy Web Admin

```bash
cd admin-web && npm ci && npm run dev
```

Mở `http://localhost:5173` và đăng nhập bằng `ADMIN_PASSWORD` trong `backend/.env`. Xem hướng dẫn vận hành chi tiết (API, Publish/Rollback, sao lưu SQLite, hoán đổi `ReleaseStorage` sang S3/R2) tại [docs/backend-admin.md](./docs/backend-admin.md).

### 3. Biên dịch & chạy ứng dụng Android

```bash
./gradlew :app:assembleDebug
# Hoặc cài trực tiếp lên máy ảo / thiết bị đang kết nối:
./gradlew :app:installDebug
```

- Bản **debug** mặc định kết nối tới `http://10.0.2.2:3001` (localhost máy host từ Android Emulator).
- Khi chạy trên thiết bị thật cùng Wi-Fi, đặt `api.base.url=http://<LAN-IP>:3001` trong `local.properties`, truyền `-PTRAVELGO_API_BASE_URL=...`, hoặc đổi trực tiếp trong thẻ **Địa chỉ máy chủ (Debug)** trên `InitialSyncScreen` / **Cài đặt → Phiên bản dữ liệu**.

## Triển khai Production miễn phí ($0)

Hệ thống hỗ trợ triển khai Production **$0/tháng** (không cần thẻ tín dụng): **Render Free** (1 Docker container gộp Web Admin + Backend CMS tại `admin.<domain>`) + **Turso Cloud** (libSQL) + **GitHub Pages & Releases** (`data.<domain>`, 0 ms cold-start cho Android) + **GitHub Actions** tự build và ký số APK Release khi gắn tag `app-vX.Y.Z`.

- Chạy wizard thiết lập tương tác từng bước:
  ```bash
  ./scripts/production-setup-wizard.sh
  ```
- Xem tài liệu kiến trúc, bảng biến môi trường, quy trình phát hành `dataset-v*` / `app-v*`, xoay khóa và sao lưu tại [docs/production-deploy.md](./docs/production-deploy.md) (xem thêm [scripts/production-setup-wizard.sh](./scripts/production-setup-wizard.sh)).

## Kiểm thử

- **Backend**:
  ```bash
  cd backend && npx tsc --noEmit && npm test && npm run build
  ```
- **Web Admin**:
  ```bash
  cd admin-web && npx tsc --noEmit && npm test && npm run build
  ```
- **Android** (unit/Compose/Hilt tests, 22 ca nghiệm thu, Android Lint, 3 architecture guards, đóng gói APK & biên dịch `androidTest`):
  ```bash
  ./gradlew check :app:assembleDebug :app:compileDebugAndroidTestKotlin
  ```
- **Kiểm thử tích hợp trên thiết bị/máy ảo kết nối**:
  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

## Dữ liệu nền & ghi công

- Bộ dữ liệu khởi tạo (`1.0.0`) gồm **118 tuyến phổ thông** đầy đủ dữ liệu (đã lọc bỏ 11 tuyến đặc biệt hoặc thiếu dữ liệu), **236 chiều tuyến**, **4.279 trạm** và **9.888 lượt trạm** (xem [docs/data-report.md](./docs/data-report.md)).
- Ứng dụng không theo dõi vị trí xe thời gian thực; mọi thời lượng chuyến đi đều là ước tính phục vụ học tập và nghiên cứu.
- Thành viên thực hiện: Minh Đức ([@mduc204](https://github.com/mduc204)), LeeYooDak ([@didatium](https://github.com/didatium)), Phan Tất Dũng ([@phantatdung233](https://github.com/phantatdung233)).
- Bản đồ và dữ liệu địa chỉ sử dụng nguồn từ OpenStreetMap (`© OpenStreetMap contributors`), tuân thủ [OSM Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) và [Nominatim Usage Policy](https://operations.osmfoundation.org/policies/nominatim/).
