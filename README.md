# TravelGo

[![CI](https://github.com/phantatdung233/TravelGo/actions/workflows/ci.yml/badge.svg)](https://github.com/phantatdung233/TravelGo/actions/workflows/ci.yml)
[![Android APK](https://img.shields.io/github/v/release/phantatdung233/TravelGo?filter=app-v*&label=Android%20APK&color=0CA656)](https://github.com/phantatdung233/TravelGo/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](#chạy-local)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)](#công-nghệ)
[![Fastify](https://img.shields.io/badge/Fastify-5-000000?logo=fastify&logoColor=white)](#công-nghệ)
[![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=000000)](#công-nghệ)

Ứng dụng tra cứu và tìm đường xe buýt TP.HCM hoạt động ngoại tuyến (**118 tuyến · 4.279 trạm**), đi kèm **Backend CMS** và **Web Admin** trong cùng một monorepo.

## Tính năng chính

- **Tra cứu tuyến & bản đồ trạm**: Tìm tuyến/trạm/địa chỉ không dấu, xem lộ trình 2 chiều, vị trí xe buýt mô phỏng và dự báo xe tới (ETA) trên nền OpenStreetMap.
- **Tìm đường A→B**: Gợi ý tối đa 3 phương án (chọn tối đa `1–2 tuyến`, ưu tiên ít chuyển) kết hợp đường đi bộ thực tế (OSRM / Valhalla, cache cục bộ 30 ngày).
- **Cá nhân hoá ngoại tuyến**: Lưu **Trạm** & **Tuyến** yêu thích, lịch sử tìm đường, hướng dẫn sử dụng và giao diện Sáng/Tối (lưu cục bộ bằng Room).
- **Đồng bộ gói dữ liệu**: Tải gói snapshot `.zip` (~800 KB) kèm kiểm tra `SHA-256` ở lần mở đầu tiên, sau đó sử dụng hoàn toàn ngoại tuyến.
- **Web Admin CMS**: Quản lý tuyến, kéo-thả trạm trên bản đồ, tự động bám đường (auto-snap), kiểm định dữ liệu, **Publish** phiên bản mới và **Rollback** một chạm.

## Công nghệ

| Thư mục | Vai trò | Stack chính |
| --- | --- | --- |
| [`app/`](./app) | Ứng dụng Android | Kotlin 2.2, Jetpack Compose M3, Hilt, Room v6, `osmdroid`, OkHttp |
| [`backend/`](./backend) | CMS API & Snapshot | Node.js `>= 22`, TypeScript, Fastify 5, `@libsql/client`, Zod, JSZip |
| [`admin-web/`](./admin-web) | Trang quản trị | React 19, Vite 6, TypeScript, Tailwind CSS 4, Leaflet |

## Chạy Local

**Yêu cầu:** Node.js `>= 22`, Android Studio (AGP 9.4+, JDK 17+) và máy ảo hoặc điện thoại Android 8.0+ (`API 26+`).

### 1. Backend API & dữ liệu mẫu (`:3001`)

```bash
cp backend/.env.example backend/.env
cd backend && npm ci && npm run seed && npm run dev
```

### 2. Web Admin (`:5173`)

```bash
cd admin-web && npm ci && npm run dev
```

Truy cập `http://localhost:5173` và đăng nhập bằng `ADMIN_PASSWORD` trong `backend/.env`.

### 3. Ứng dụng Android (Debug)

```bash
./gradlew :app:installDebug
```

- **Máy ảo Android**: tự kết nối `http://10.0.2.2:3001`.
- **Điện thoại thật cùng Wi-Fi**: thêm `api.base.url=http://<IP-máy-tính>:3001` vào `local.properties` (hoặc đổi trực tiếp tại màn hình **Phiên bản dữ liệu** trong bản Debug).

## Kiểm thử

```bash
# Backend
cd backend && npm run typecheck && npm test && npm run build

# Web Admin
cd admin-web && npm run typecheck && npm test && npm run build

# Android (Unit/UI tests, Lint, 4 Gradle guards & Debug/Release APKs)
./gradlew check :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin
```

## Tài liệu

- Chi tiết kỹ thuật: [Backend & Web Admin](./docs/backend-admin.md) · [Báo cáo dữ liệu](./docs/data-report.md) · [Hệ thiết kế](./DESIGN.md) · [ADR](./docs/adr)
- Vị trí xe buýt và ETA được mô phỏng tất định trên thiết bị từ bộ dữ liệu nền (không theo dõi GPS xe thật).
- Bản đồ & địa chỉ sử dụng dữ liệu từ OpenStreetMap (`© OpenStreetMap contributors`).

## Đóng góp

- Minh Đức ([@mduc204](https://github.com/mduc204))
- LeeYooDak ([@didatium](https://github.com/didatium))
- Phan Tất Dũng ([@phantatdung233](https://github.com/phantatdung233))
