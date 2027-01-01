# Vận hành Backend CMS & Web Admin TravelGo

Tài liệu này hướng dẫn cài đặt, nạp dữ liệu khởi tạo, chạy môi trường phát triển cục bộ và vận hành quy trình quản trị **Bộ dữ liệu nền** cho monorepo TravelGo (`backend/`, `admin-web/`, `app/`).

> **Triển khai Production miễn phí ($0):** Để đưa trọn bộ hệ thống lên Render Free + Turso Cloud + GitHub Pages/Releases + GitHub Actions ký số Android APK, chạy script tương tác [scripts/production-setup-wizard.sh](../scripts/production-setup-wizard.sh) và xem hướng dẫn chi tiết tại [docs/production-deploy.md](./production-deploy.md).

## 1. Kiến trúc tổng quan

```
Web Admin (React + Leaflet) ──(Cookie/Bearer)──▶ Backend API (Fastify + @libsql/client)
                                                        │
                                                        ├─ SQLite / Turso Cloud (Source of Truth: WAL + FK)
                                                        └─ ReleaseStorage (ổ đĩa / GitHub Releases + gh-pages / S3 / R2)
                                                               │  baseline-<version>.zip + SHA-256
                                                               ▼
Android App (com.travelgo.app) ◀──(HTTP public)── GET /api/releases/latest & package.zip
   ├─ Lần đầu mở app: InitialSyncScreen tải ~800 KB → kiểm SHA-256 → lưu cache cục bộ
   ├─ Các lần sau: mở ngay offline + kiểm tra ngầm bản mới
   └─ Dữ liệu cá nhân (Trạm/Tuyến yêu thích, Lịch sử, Cache đi bộ & địa chỉ): giữ cục bộ trong Room v6
```

- **`backend/`**: Node.js (`>= 22.0`), TypeScript, Fastify 5 (`@fastify/static` same-origin SPA), `@libsql/client` (SQLite cục bộ cho dev/test và Turso Cloud trên production), Zod, JSZip. Tổ chức dịch vụ theo miền trách nhiệm: `services/transit/{routeOps,stopOps,directionOps}.ts` sau facade `TransitService`, bộ đọc/đóng gói dữ liệu công bố dùng chung `services/publishedDataset.ts` cho cả `ValidationService` lẫn `ReleaseService`, dịch vụ Auto-snap `routingSnapService.ts`, và nhà máy `createReleaseStorage(config)` trong `storage/createReleaseStorage.ts` (lưu cục bộ hoặc xuất bản trực tiếp lên GitHub Releases + `gh-pages`).
- **`admin-web/`**: React 19, Vite 6, TypeScript, Tailwind CSS 4 (`@theme` semantic tokens), Leaflet (OpenStreetMap). Giao diện quản trị trực quan: CRUD Tuyến (`DRAFT`/`PUBLISHED`/`ARCHIVED`), bản đồ kéo-thả Trạm, biên tập Chiều tuyến + **Auto-snap** bám đường / chỉnh tay đỉnh polyline, kiểm định, **Publish** và **Rollback** một chạm.
- **`app/`**: Ứng dụng Android không nhúng JSON nền trong APK và không phụ thuộc Firebase; đồng bộ gói snapshot qua `HttpDataUpdateRemoteSource` (OkHttp).

## 2. Cấu hình môi trường (`backend/.env`)

Sao chép mẫu cấu hình và chỉnh giá trị bí mật trước khi chạy:

```bash
cp backend/.env.example backend/.env
```

| Biến môi trường | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `PORT` | `3001` | Cổng lắng nghe HTTP của Backend |
| `HOST` | `0.0.0.0` | Địa chỉ bind (`0.0.0.0` để máy ảo/điện thoại cùng LAN truy cập được) |
| `DATABASE_PATH` | `./data/travelgo.db` | Đường dẫn tệp SQLite (tự bật `WAL` và `PRAGMA foreign_keys = ON`) |
| `RELEASES_DIR` | `./storage/releases` | Thư mục lưu gói `baseline-<version>.zip` cho `LocalDiskReleaseStorage` |
| `ADMIN_PASSWORD` | `change-me-admin-password` | Mật khẩu quản trị chung cho Web Admin và Bearer API (bắt buộc đổi trên prod) |
| `SESSION_SECRET` | `change-me-session-secret` | Khoá ký HMAC cho cookie phiên `tg_admin_session` (bắt buộc đổi trên prod) |
| `ROUTING_SNAP_URL` | `https://valhalla1.openstreetmap.de/route` | Endpoint định tuyến đường bộ dùng cho tính năng Auto-snap |
| `CORS_ORIGIN` | `http://localhost:5173` | Origin được phép gửi credential cookie (có thể liệt kê nhiều origin cách nhau bởi dấu phẩy) |
| `COOKIE_SECURE` | `false` (`true` trên prod) | Đặt `true` khi chạy sau HTTPS trên production (đồng thời bật header HSTS) |
| `TRUST_PROXY` | `false` (`1` trên prod) | Số hop proxy tin cậy (`1` sau TLS proxy của Render), `true`/`false` hoặc IP/CIDR |
| `SEED_RAW_DIR` | `./seed/raw` | Thư mục chứa 3 tệp nguồn `.xyz` dùng cho lệnh `npm run seed` |

> **Lưu ý bảo mật:** Không commit `backend/.env`, tệp SQLite `backend/data/` hay kho gói `backend/storage/` (đều đã chặn trong `backend/.gitignore`).

## 3. Cài đặt, nạp dữ liệu khởi tạo & chạy server

### Cài dependencies và nạp dữ liệu gốc (`1.0.0`)

```bash
# Backend
cd backend
npm ci
npm run seed
```

Lệnh `npm run seed` có tính **luỹ đẳng (idempotent)**:
- Đọc 3 tệp nguồn gốc tại `backend/seed/raw/` (`routeinfo.xyz`, `routes.xyz`, `stations.xyz`) và lọc theo chuẩn dữ liệu nền TravelGo: **118 Tuyến**, **236 Chiều tuyến**, **4.279 Trạm**, **9.888 Lượt trạm**.
- Chèn toàn bộ dữ liệu vào SQLite và tự động phát hành bản `1.0.0` (`baseline-1.0.0.zip`) nếu chưa có bản phát hành nào. Chạy lại khi DB đã có dữ liệu sẽ bỏ qua an toàn mà không ghi đè chỉnh sửa của quản trị viên.

### Chạy môi trường phát triển (Dev)

```bash
# Terminal 1 — Backend API (http://localhost:3001)
cd backend && npm run dev

# Terminal 2 — Web Admin SPA (http://localhost:5173, tự proxy /api và /health sang :3001)
cd admin-web && npm ci && npm run dev
```

### Build & chạy môi trường sản xuất (Prod)

Cách khuyến nghị nhất cho Production miễn phí ($0) là triển khai bằng Docker đa tầng (`Dockerfile`) + Render Blueprint (`render.yaml`) + Turso Cloud + GitHub Pages/Releases theo [docs/production-deploy.md](./production-deploy.md) (thiết lập tự động qua `./scripts/production-setup-wizard.sh`).

Nếu tự chạy trên máy chủ riêng:

```bash
# Backend + Web Admin same-origin (Fastify phục vụ admin-web/dist tại "/")
cd admin-web && npm ci && npm run build
cd ../backend && npm ci && npm run build
NODE_ENV=production COOKIE_SECURE=true ADMIN_WEB_DIST_DIR=../admin-web/dist AUTO_SEED_ON_START=true npm start
```

## 4. Tóm tắt API

### Public API (chỉ đọc, không cần đăng nhập — Android sử dụng)

| Endpoint | Mô tả |
| --- | --- |
| `GET /health` | Trả về `{ "status": "ok", "activeVersion": "1.0.0" \| null }` |
| `GET /api/releases/latest` | Metadata bản đang hoạt động (`version`, `releasedAt`, `sizeBytes`, `sha256`, `url`, `notes`, `rollbackFromVersion`, `counts`); trả `404 NO_ACTIVE_RELEASE` nếu chưa có bản nào |
| `GET /api/releases/:version/package.zip` | Tải tệp `.zip` gồm 4 tệp JSON ở thư mục gốc (`manifest.json`, `stops.json`, `directions.json`, `routes.json`), kèm header `ETag` và `Cache-Control: public, max-age=31536000, immutable` |

### Admin API (bảo vệ bằng cookie `HttpOnly` `tg_admin_session` hoặc header `Authorization: Bearer <ADMIN_PASSWORD>`)

Mọi yêu cầu chưa xác thực vào `/api/admin/*` (trừ `/api/admin/auth/login`) đều trả `401 Unauthorized`.

| Nhóm | Endpoint | Mô tả |
| --- | --- | --- |
| **Xác thực** | `POST /api/admin/auth/login` · `POST /api/admin/auth/logout` · `GET /api/admin/auth/me` | Đăng nhập so sánh mật khẩu hằng thời gian, cấp/xoá cookie phiên `tg_admin_session` |
| **Tuyến** | `GET/POST /api/admin/routes` · `GET/PUT/DELETE /api/admin/routes/:id` | Lọc theo `q`, `status` (`DRAFT`/`PUBLISHED`/`ARCHIVED`), `category` (`subsidized`/`vinbus`); tạo mới tự sinh đủ 2 chiều `R<id>:0` và `R<id>:1` |
| **Trạm** | `GET/POST /api/admin/stops` · `GET/PUT/DELETE /api/admin/stops/:id` | Tìm kiếm, tạo/sửa toạ độ (tự tính lại `searchKey`), xem `routeRefs`; xoá trạm đang được tham chiếu trả `409 STOP_IN_USE` kèm danh sách tuyến liên quan |
| **Chiều & Lộ trình** | `GET /api/admin/directions/:id` · `PUT /api/admin/directions/:id/visits` | Đọc/cập nhật danh sách **Lượt trạm** và `pathPoints`; tự chuẩn hoá `stationOrder` liên tục, buộc lượt đầu `pathPoints = ""`, tính `lengthMeters` và cập nhật tên chiều `Trạm đầu → Trạm cuối` |
| **Auto-snap đường bộ** | `POST /api/admin/routing/snap` | Bám đường bộ cho danh sách điểm `{ lat, lng }` qua `ROUTING_SNAP_URL`; tự fallback đường thẳng kèm `snapped: false` và `warning` nếu dịch vụ ngoài lỗi/timeout |
| **Phát hành** | `POST /api/admin/releases/validate` · `POST /api/admin/releases/publish` · `GET /api/admin/releases` · `POST /api/admin/releases/:version/rollback` | Kiểm định đồ thị, phát hành bản mới, xem lịch sử và rollback |

## 5. Quy trình Draft → Validate → Publish → Rollback

1. **Chỉnh sửa an toàn với `DRAFT` / `ARCHIVED`**:
   - Tuyến mới hoặc đang biên tập dang dở đặt trạng thái `DRAFT`; tuyến ngừng khai thác đặt `ARCHIVED`.
   - Khi kiểm định và phát hành, backend chỉ xuất các tuyến `PUBLISHED`, nên tuyến `DRAFT` không bao giờ chặn việc phát hành bản sửa gấp cho các tuyến đang hoạt động.
2. **Kiểm định (`Validate`)**:
   - Đọc tập dữ liệu công bố một lần qua `loadPublishedDataset` (`backend/src/services/publishedDataset.ts`) và kiểm tra toàn bộ bất biến mà `BaselineDataParser` trên Android yêu cầu: mỗi tuyến `PUBLISHED` có đúng 2 chiều, mỗi chiều ≥ 2 trạm, `stationOrder` liên tục, toạ độ nằm trong vùng TP.HCM (`lat 10.3..11.7`, `lng 105.8..107.6`), giá vé / giãn cách / giờ hoạt động hợp lệ, lượt đầu `pathPoints` rỗng và mọi lượt sau có ≥ 2 điểm `lng,lat`.
   - Mọi trạm mồ côi (không thuộc chiều tuyến `PUBLISHED` nào) tự động bị loại khỏi snapshot xuất ra.
   - Nếu còn lỗi, `POST /api/admin/releases/publish` từ chối với `422 Unprocessable Entity` kèm danh sách lỗi chi tiết theo tuyến/chiều/thứ tự trạm.
3. **Phát hành (`Publish`)**:
   - Chọn mức tăng SemVer (`patch` / `minor` / `major`) và nhập ghi chú phát hành.
   - Backend tái sử dụng ngay tập `PublishedDataset` đã kiểm định trong cùng transaction để tạo snapshot qua `buildPublishedSnapshot`, tính `sizeBytes` và `SHA-256` cho từng tệp JSON (`stops.json`, `directions.json`, `routes.json`), tạo `manifest.json`, nén `.zip`, tính `SHA-256` cho gói `.zip`, lưu qua `ReleaseStorage` rồi đánh dấu bản mới là `is_active = 1`.
4. **Khôi phục (`Rollback`) theo SemVer tăng tiến**:
   - Khi rollback về một bản cũ (ví dụ `1.0.0` khi hiện tại đang là `1.0.1`), backend đọc lại gói lưu trữ của `1.0.0`, giữ nguyên từng byte của `stops.json`, `directions.json`, `routes.json`, cập nhật `manifest.json` sang số phiên bản **tăng tiến mới** (`1.0.2`), ghi `rollbackFromVersion = "1.0.0"` và kích hoạt `1.0.2`.
   - Nhờ SemVer luôn tăng tiến (`1.0.2 > 1.0.1`), mọi máy Android tự động cập nhật lùi về dữ liệu cũ mà không vi phạm quy tắc chống hạ phiên bản.

## 6. Kết nối ứng dụng Android (`API_BASE_URL` & ghi đè Debug)

### Cấu hình lúc build (`BuildConfig.API_BASE_URL`)

`app/build.gradle.kts` đọc URL máy chủ theo thứ tự ưu tiên:
1. Thuộc tính Gradle: `-PTRAVELGO_API_BASE_URL=https://api.example.com`
2. Biến môi trường: `TRAVELGO_API_BASE_URL=https://api.example.com`
3. Khoá `api.base.url` trong `local.properties` (bản Release chỉ nhận giá trị `https://...`, tuyệt đối không rò `http://...` từ máy phát triển)
4. Giá trị mặc định theo build type:
   - **Debug**: `http://10.0.2.2:3001` (địa chỉ loopback host máy tính từ Android Emulator). Kết nối HTTP không mã hoá (`usesCleartextTraffic="true"`) chỉ được bật trong `app/src/debug/AndroidManifest.xml` (ghi đè `usesCleartextTraffic="false"` trong `app/src/main/AndroidManifest.xml`).
   - **Release**: `https://api.travelgo.app` (bắt buộc HTTPS cả trong manifest, guard `:app:verifyReleaseApiBaseUrl` trong `app/build.gradle.kts`, lẫn `HttpDataUpdateRemoteSource` với `followSslRedirects = false`).

### Đổi địa chỉ máy chủ ngay trong bản Debug (không cần build lại APK)

Khi chạy trên điện thoại thật cùng mạng Wi-Fi với máy chạy Backend (`HOST=0.0.0.0`), bạn có thể đổi địa chỉ sang `http://<LAN-IP>:3001` trực tiếp trong thẻ **Địa chỉ máy chủ (Debug)** tại:
- Màn hình khởi tạo đồng bộ `InitialSyncScreen` (khi đồng bộ lần đầu gặp lỗi kết nối), hoặc
- **Cài đặt → Dữ liệu tuyến ngoại tuyến** (màn **Phiên bản dữ liệu**, lưu vào DataStore Preferences qua `ServerEndpointStore`, bấm **Mặc định** để quay về `BuildConfig.API_BASE_URL`).

## 7. Sao lưu SQLite & chuyển đổi `ReleaseStorage` (GitHub Releases / S3 / R2)

### Sao lưu nhất quán SQLite + gói phát hành

Vì bảng `dataset_releases` lưu `storage_key` trỏ tới tệp `.zip` trong `RELEASES_DIR`, hãy sao lưu cả hai đồng thời:

```bash
# 1. Tạo bản sao lưu SQLite an toàn khi server đang chạy (hỗ trợ WAL)
sqlite3 backend/data/travelgo.db ".backup /duong-dan-backup/travelgo-$(date +%F).db"

# 2. Đồng bộ thư mục gói nén bất biến
rsync -a backend/storage/releases/ /duong-dan-backup/releases/
```

### Chuyển `ReleaseStorage` sang GitHub Releases + `gh-pages` hoặc S3 / Cloudflare R2

Lớp trừu tượng lưu trữ nằm tại `backend/src/storage/releaseStorage.ts` và được khởi tạo tập trung qua hàm `createReleaseStorage(config)` tại `backend/src/storage/createReleaseStorage.ts` (được gọi trong `bootstrapServer` / `buildApp` của `backend/src/app.ts` và trong `backend/src/seed.ts`). Adapter `GitHubReleaseStorage` tại `backend/src/storage/githubReleaseStorage.ts` tự động kích hoạt khi cấu hình `GITHUB_STORAGE_REPO` và `GITHUB_STORAGE_TOKEN` (xem [docs/production-deploy.md](./production-deploy.md)).

```ts
export interface ReleaseStorage {
  save(key: string, buffer: Buffer): Promise<void>;
  read(key: string): Promise<Buffer | null>;
  getPublicUrl?(key: string): string | null;
  publishLatest?(latest: PublicReleaseDto): Promise<void>;
}
```

Để mở rộng sang S3/R2:
1. Tạo một adapter mới (ví dụ `S3ReleaseStorage implements ReleaseStorage`) thực thi 2 phương thức bắt buộc `save` (`PutObject`) và `read` (`GetObject`), cùng tuỳ chọn `getPublicUrl` / `publishLatest`.
2. Trả adapter đó từ `createReleaseStorage(config)` trong `backend/src/storage/createReleaseStorage.ts` (hoặc truyền qua `bootstrapServer({ config, releaseStorage })` / `buildApp({ config, releaseStorage })`).
3. (Tuỳ chọn) Nếu muốn Android tải trực tiếp từ CDN/R2 thay vì qua Backend proxy, trả URL tuyệt đối `https://...` từ `getPublicUrl(key)` — `HttpDataUpdateRemoteSource` trên Android hỗ trợ sẵn cả đường dẫn tương đối lẫn URL tuyệt đối.
