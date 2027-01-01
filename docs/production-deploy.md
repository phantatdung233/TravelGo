# Hướng dẫn triển khai & vận hành Production miễn phí ($0)

Tài liệu này mô tả trọn bộ kiến trúc Production **$0/tháng** (không cần thẻ tín dụng) của TravelGo, cách chạy script wizard thiết lập tương tác và quy trình vận hành hàng ngày (Day-2 Operations).

> Xem thêm: [docs/backend-admin.md](./backend-admin.md) cho môi trường phát triển cục bộ và chi tiết Admin API; [GLOSSARY.md](../GLOSSARY.md) cho chuẩn thuật ngữ hệ thống.

---

## 1. Tổng quan kiến trúc Production ($0)

Kiến trúc tách bạch hoàn toàn **đường đọc công khai 24/7 của ứng dụng Android** khỏi **đường quản trị CMS**, nhờ vậy người dùng Android đồng bộ **Bộ dữ liệu nền** tức thì (0 ms cold-start) ngay cả khi máy chủ quản trị đang ngủ trên gói miễn phí:

```text
                        ┌──────────────────────────────────────────────────────┐
                        │  ĐƯỜNG QUẢN TRỊ CMS — https://admin.<domain>         │
                        │  Render Free (1 Docker container, nhánh main)        │
                        │  Fastify + @fastify/static (same-origin)             │
Quản trị viên ──HTTPS──▶│   • "/"            → Web Admin SPA (admin-web/dist)  │
                        │   • "/api/admin/*" → Admin API (HttpOnly cookie)     │
                        │   • "/health"      → Health check                    │
                        └───────────────┬──────────────────────┬───────────────┘
                                        │                      │
                     Đọc/ghi bền vững   │                      │ Khi Publish / Rollback
                    (@libsql/client)    ▼                      ▼ (GitHub REST API)
                        ┌──────────────────────┐   ┌───────────────────────────┐
                        │  Turso Cloud ($0)    │   │ GitHub Releases + Pages   │
                        │  libSQL / SQLite     │   │ • tag dataset-vX.Y.Z      │
                        │  (118 Tuyến, Trạm,   │   │   → baseline-X.Y.Z.zip    │
                        │   Chiều tuyến, ...)  │   │ • nhánh gh-pages + CNAME  │
                        └──────────────────────┘   │   → api/releases/latest   │
                                                   └─────────────┬─────────────┘
                                                                 │
                        ┌────────────────────────────────────────▼─────────────┐
                        │  ĐƯỜNG DỮ LIỆU CÔNG KHAI 24/7 — https://data.<domain>│
Ứng dụng Android ◀HTTPS─┤  0 ms cold-start · Tải manifest + .zip SHA-256       │
(Release APK ký số/R8)  │  (Xây dựng & phát hành tự động qua tag app-vX.Y.Z)   │
                        └──────────────────────────────────────────────────────┘
```

### Tóm tắt thành phần & bảo mật

| Thành phần | Dịch vụ miễn phí | Vai trò chính |
| --- | --- | --- |
| **Web Admin + Backend CMS** (`admin.<domain>`) | Render Free (`render.yaml`, Docker đa tầng chạy user non-root `node`, theo dõi nhánh `main`) | Phục vụ Web Admin và Admin API trên **cùng origin** (`SameSite=Lax`, `HttpOnly`, `Secure` cookie `tg_admin_session`). Tự động seed luỹ đẳng bản `1.0.0` (118 tuyến phổ thông) nếu DB còn trống (`AUTO_SEED_ON_START=true`). |
| **Cơ sở dữ liệu bền vững** | Turso Cloud Starter (libSQL) | Lưu nguồn chân lý **Bộ dữ liệu nền** và lịch sử phát hành; không mất dữ liệu khi container Render ngủ sau 15 phút hoặc deploy bản mới. |
| **Public Data CDN 24/7** (`data.<domain>`) | GitHub Pages (`gh-pages`) + GitHub Releases (`dataset-v*`) | Phục vụ `GET /api/releases/latest` tĩnh kèm URL tuyệt đối trỏ trực tiếp gói `baseline-<version>.zip` trên CDN GitHub Releases. |
| **Phát hành Android APK** | GitHub Actions (`.github/workflows/android-release.yml`) | Khi đẩy tag `app-vX.Y.Z`: chạy `./gradlew check`, build APK Release bật R8 (`isMinifyEnabled = true`, `isShrinkResources = true`), ký số keystore, xác minh bằng `apksigner verify`, tạo `.sha256` và đăng GitHub Releases. |
| **Bảo mật Production** | Tích hợp sẵn trong Backend & Android Release | Fail-fast khi `ADMIN_PASSWORD` / `SESSION_SECRET` mặc định hoặc `< 16` ký tự, hoặc dùng `TURSO_DATABASE_URL` `http://`/`ws://`; giới hạn 10 lần xác thực sai / 15 phút / IP (`429` + `Retry-After`) cho cả `/api/admin/auth/login` lẫn `Authorization: Bearer`, với `TRUST_PROXY=1` (1 hop sau Render TLS proxy); header `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin` (tương thích tile OpenStreetMap) và `Strict-Transport-Security` khi bật `COOKIE_SECURE=true`; bản Android Release đặt `usesCleartextTraffic="false"`, chặn chuyển hướng hạ cấp HTTPS → HTTP (`followSslRedirects = false`) và ẩn thẻ đổi máy chủ Debug. |

---

## 2. Thiết lập nhanh bằng Script Wizard tương tác

Thay vì cấu hình tay từng dịch vụ, hãy chạy script wizard chuẩn trong kho mã nguồn:

```bash
./scripts/production-setup-wizard.sh
```

### Điều kiện chuẩn bị trước khi chạy

- Công cụ cục bộ: `gh` (đã chạy `gh auth login`), `keytool` (từ JDK 17+/21), `openssl`, `base64`.
- Một tên miền riêng bạn quản lý DNS (ví dụ `travelgo.vn`) để trỏ hai subdomain:
  - `data.<domain>` → `CNAME` tới `phantatdung233.github.io` (GitHub Pages)
  - `admin.<domain>` → `CNAME` tới `<ten-service>.onrender.com` (Render Custom Domain)

### 9 chặng trong Wizard

1. **Kiểm tra công cụ & Tên miền (`DOMAIN`)**: kiểm tra `gh`, `keytool`, `openssl`, `base64`; nhập tên miền gốc và tự suy ra `ADMIN_HOST`, `DATA_HOST`, `CORS_ORIGIN`, `GITHUB_PAGES_CNAME`, `PROD_DATA_BASE_URL`, `GITHUB_STORAGE_REPO`.
2. **Turso Cloud (libSQL)**: mở Turso Dashboard, tạo DB `travelgo-prod` và thu thập `TURSO_DATABASE_URL`, `TURSO_AUTH_TOKEN`.
3. **GitHub Fine-Grained Token**: mở trang tạo PAT với phạm vi tối thiểu (`Only select repositories: phantatdung233/TravelGo`, quyền duy nhất `Contents: Read and write`) và lưu `GITHUB_STORAGE_TOKEN`.
4. **Mật khẩu quản trị & khóa phiên**: tự sinh bằng `openssl` (hoặc nhập tay) `ADMIN_PASSWORD` và `SESSION_SECRET` dài tối thiểu `16` ký tự.
5. **Tạo/chọn Android Release Keystore (`.jks`)**: sinh mới (hoặc xác minh lại) keystore tại `~/.travelgo-keys/travelgo-release.jks` (**ngoài kho Git**).
6. **Nạp 4 GitHub Secrets & biến `PROD_DATA_BASE_URL`**: mã hoá base64 keystore và nạp trực tiếp 4 Secrets + 1 Variable khớp 1-1 với `.github/workflows/android-release.yml`.
7. **Triển khai Render Free Blueprint & DNS `admin.<domain>`**: mở Render Blueprints kết nối `render.yaml` trên nhánh `main`, điền đủ 8 biến `sync: false` từ `.env.production.local`, đợi deploy xanh để Backend tự seed Turso + tạo `dataset-v1.0.0` + khởi tạo nhánh `gh-pages`, sau đó trỏ DNS `CNAME` cho `admin.<domain>`.
8. **Bật GitHub Pages (`gh-pages`) & DNS `data.<domain>`**: tạo bản ghi DNS `CNAME` `data → <owner>.github.io` và mở trang cài đặt Pages chọn nhánh `gh-pages` (đã có sẵn sau Chặng 7) rồi bật `Enforce HTTPS`.
9. **Smoke-test & phát hành APK đầu tiên**: in sẵn lệnh `curl` kiểm tra `/health`, `/api/releases/latest` và lệnh gắn tag `app-v1.0.0` trên nhánh `main`.

> **An toàn tệp cấu hình:** Wizard lưu toàn bộ giá trị cục bộ vào `.env.production.local` với quyền `0600` (đã chặn trong `.gitignore`), **không bao giờ** ghi đè tệp `.env` phát triển cục bộ hay commit bí mật vào Git. Có thể dừng bất kỳ lúc nào bằng `Ctrl-C` và chạy lại để tiếp tục.

---

## 3. Bảng tham chiếu biến môi trường, Secrets & Variables

### 3.1 Biến môi trường Backend / Render (`render.yaml` & `backend/src/config.ts`)

| Biến môi trường | Nguồn cấu hình | Giá trị Production mẫu / Quy tắc | Mô tả |
| --- | --- | --- | --- |
| `NODE_ENV` | Cố định trong `render.yaml` | `production` | Bật kiểm tra fail-fast secret mạnh, `cookieSecure` và `trustProxy` mặc định |
| `AUTO_SEED_ON_START` | Cố định trong `render.yaml` | `"true"` | Tự nạp luỹ đẳng bản nền `1.0.0` (118 tuyến phổ thông) nếu DB Turso còn trống |
| `COOKIE_SECURE` | Cố định trong `render.yaml` | `"true"` | Đặt cờ `Secure` cho cookie phiên `tg_admin_session` qua HTTPS và bật header `Strict-Transport-Security` |
| `TRUST_PROXY` | Cố định trong `render.yaml` | `"1"` | Tin cậy đúng 1 hop reverse proxy TLS của Render để chống giả mạo `X-Forwarded-For` khi giới hạn đăng nhập |
| `GITHUB_PAGES_BRANCH` | Cố định trong `render.yaml` | `gh-pages` | Nhánh xuất bản tệp tĩnh `api/releases/latest` và `CNAME` |
| `ADMIN_PASSWORD` | `sync: false` (nhập trên Render) | Chuỗi ngẫu nhiên `>= 16` ký tự | Mật khẩu đăng nhập Web Admin và Bearer API (khác mặc định) |
| `SESSION_SECRET` | `sync: false` (nhập trên Render) | 64 ký tự hex (`>= 16` ký tự) | Khóa ký HMAC-SHA256 cho cookie phiên `tg_admin_session` |
| `CORS_ORIGIN` | `sync: false` (nhập trên Render) | `https://admin.<domain>` | Origin tường minh được phép gửi credential (từ chối `*`) |
| `TURSO_DATABASE_URL` | `sync: false` (nhập trên Render) | `libsql://travelgo-prod-<org>.turso.io` | Địa chỉ cơ sở dữ liệu Turso Cloud |
| `TURSO_AUTH_TOKEN` | `sync: false` (nhập trên Render) | Token Read & Write từ Turso | Bắt buộc khi `TURSO_DATABASE_URL` là URL từ xa trên production |
| `GITHUB_STORAGE_REPO` | `sync: false` (nhập trên Render) | `phantatdung233/TravelGo` | Kho GitHub (`owner/repo`) lưu GitHub Releases `dataset-v*` và nhánh `gh-pages` |
| `GITHUB_STORAGE_TOKEN` | `sync: false` (nhập trên Render) | Fine-Grained PAT (`github_pat_...`) | Chỉ cần quyền duy nhất `Contents: Read and write` trên kho mục tiêu |
| `GITHUB_PAGES_CNAME` | `sync: false` (nhập trên Render) | `data.<domain>` | Tự ghi tệp `CNAME` lên nhánh `gh-pages` mỗi lần xuất bản |
| `ADMIN_WEB_DIST_DIR` | Đặt sẵn trong `Dockerfile` | `/app/public` | Đường dẫn tệp build tĩnh của `admin-web` để Fastify phục vụ SPA tại `/` |
| `SEED_RAW_DIR` | Đặt sẵn trong `Dockerfile` | `/app/seed/raw` | Thư mục dữ liệu gốc `.xyz` dùng cho auto-seed `1.0.0` |
| `ROUTING_SNAP_URL` | Tuỳ chọn (`config.ts`) | `https://valhalla1.openstreetmap.de/route` | Endpoint định tuyến bám đường cho công cụ Auto-snap trên Web Admin |

### 3.2 GitHub Actions Secrets & Variables (`.github/workflows/android-release.yml`)

| Tên cấu hình | Loại trên GitHub Actions | Mô tả |
| --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Repository **Secret** | Nội dung tệp keystore `.jks` mã hoá base64 một dòng (không ngắt dòng) |
| `ANDROID_KEYSTORE_PASSWORD` | Repository **Secret** | Mật khẩu mở tệp keystore (`storePassword`) |
| `ANDROID_KEY_ALIAS` | Repository **Secret** | Tên alias khóa ký (`keyAlias`, ví dụ `travelgo-release`) |
| `ANDROID_KEY_PASSWORD` | Repository **Secret** | Mật khẩu khóa riêng (`keyPassword`) |
| `PROD_DATA_BASE_URL` | Repository **Variable** | URL gốc công khai của **Bộ dữ liệu nền** (bắt buộc `https://...`, ví dụ `https://data.<domain>`) |

---

## 4. Quy trình vận hành hàng ngày (Day-2 Operations)

### 4.1 Luồng phát hành mã nguồn (`develop → main`) & CI

1. Mọi phát triển thường ngày thực hiện trên nhánh tính năng và mở Pull Request vào `develop`.
2. Workflow [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) tự chạy trên cả `develop` và `main` với 3 job song song:
   - **Backend (Node 22)**: `npm ci && npm run typecheck && npm test && npm run build`
   - **Web Admin (Node 22)**: `npm ci && npm run typecheck && npm test && npm run build`
   - **Android (JDK 21)**: `./gradlew check :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin`
3. Khi sẵn sàng đưa mã Backend / Web Admin mới lên Production, mở PR từ `develop` sang `main` và merge sau khi CI xanh. Render (`autoDeploy: true`, nhánh `main`) sẽ tự build Docker image mới và deploy không gián đoạn dữ liệu Turso.

### 4.2 Phát hành & Rollback Bộ dữ liệu nền (`dataset-v*`)

- Đăng nhập Web Admin tại `https://admin.<domain>`.
- Biên tập **Tuyến**, **Trạm**, **Chiều tuyến**, **Lượt trạm**, **Đoạn hình dạng** → chạy **Kiểm định (Validate)** → bấm **Publish** (chọn `patch` / `minor` / `major`).
- Backend tự động thực hiện trọn gói:
  1. Đóng gói `baseline-<version>.zip` kèm `SHA-256`.
  2. Tạo GitHub Release gắn tag `dataset-v<version>` và tải tệp `.zip` làm asset công khai.
  3. Cập nhật `api/releases/latest` (chứa URL tải tuyệt đối của GitHub Releases) và `CNAME` lên nhánh `gh-pages`.
- **Rollback một chạm**: khi chọn Rollback về một phiên bản cũ trên Web Admin, Backend tải lại đúng gói `.zip` của bản cũ từ GitHub Releases, giữ nguyên toàn bộ `stops.json` / `directions.json` / `routes.json`, đóng gói lại dưới số phiên bản SemVer **tăng tiến mới** (`rollbackFromVersion`) và cập nhật `dataset-v<mới>` + `gh-pages` để mọi máy Android tự cập nhật lùi an toàn.
- **Tách biệt tiền tố tag**:
  - `dataset-vX.Y.Z`: do Backend tự tạo cho **Bộ dữ liệu nền** — **không bao giờ** kích hoạt workflow build Android.
  - `app-vX.Y.Z`: do nhà phát triển tạo khi phát hành ứng dụng Android.

Kiểm tra nhanh sau khi deploy hoặc publish:

```bash
# Kiểm tra Backend CMS + phiên bản đang hoạt động
curl -fsS https://admin.<domain>/health

# Kiểm tra Public Data CDN 24/7 mà ứng dụng Android gọi
curl -fsS https://data.<domain>/api/releases/latest
```

### 4.3 Phát hành APK Android Release (`app-vX.Y.Z`)

1. Đồng bộ nhánh `main` và gắn tag chuẩn SemVer bắt đầu bằng `app-v`:
   ```bash
   git checkout main
   git pull --ff-only origin main
   git tag app-v1.0.0
   git push origin app-v1.0.0
   ```
   *(Hoặc chạy thủ công trong tab **Actions → Android Release APK → Run workflow** và nhập `version_name`, tuỳ chọn ghi đè `version_code`.)*
2. Workflow tự xác minh commit được gắn tag nằm trên `origin/main` (khi chạy theo `push` tag), tính `versionCode` đơn điệu tăng (`(major * 10000 + minor * 100 + patch) * 100 + offset`, với `minor, patch < 100`, bản chính thức `offset = 99` như `1.0.0` → `1000099`, bản prerelease `app-v1.1.0-rc.1` → `1010001` kèm cờ `--prerelease`), chạy `./gradlew check` với chính các tham số bản phát hành, truyền thông tin ký số qua biến môi trường (`env:`) khi build APK Release trỏ về `PROD_DATA_BASE_URL`, xác minh chữ ký bằng `apksigner verify` và đăng lên GitHub Releases 2 tệp:
   - `TravelGo-vX.Y.Z.apk`
   - `TravelGo-vX.Y.Z.apk.sha256`
3. Người dùng có thể xác minh toàn vẹn tệp trước khi cài đặt:
   ```bash
   sha256sum -c TravelGo-v1.0.0.apk.sha256
   ```

### 4.4 Build APK Release đã ký cục bộ (`keystore.properties`)

Để kiểm thử thực tế bản Release (có bật R8 + ký số thật) ngay trên máy tính trước khi gắn tag:

1. Tạo tệp `keystore.properties` ở thư mục gốc repo (tệp này **đã bị gitignore**, tuyệt đối không commit):
   ```properties
   storeFile=/home/<user>/.travelgo-keys/travelgo-release.jks
   storePassword=<mat-khau-keystore>
   keyAlias=travelgo-release
   keyPassword=<mat-khau-key>
   ```
   *(Hoặc truyền trực tiếp qua thuộc tính Gradle `-PTRAVELGO_KEYSTORE_FILE=...`, `-PTRAVELGO_KEYSTORE_PASSWORD=...`, `-PTRAVELGO_KEY_ALIAS=...`, `-PTRAVELGO_KEY_PASSWORD=...`.)*
2. Build APK Release trỏ về Public Data CDN:
   ```bash
   ./gradlew :app:assembleRelease \
     -PTRAVELGO_API_BASE_URL=https://data.<domain> \
     -PTRAVELGO_VERSION_NAME=1.0.0 \
     -PTRAVELGO_VERSION_CODE=1000099
   ```
3. Kiểm tra chữ ký APK đầu ra tại `app/build/outputs/apk/release/app-release.apk`:
   ```bash
   apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
   ```

### 4.5 Xoay khóa bí mật (Secret Rotation)

| Bí mật cần xoay | Quy trình an toàn không gián đoạn |
| --- | --- |
| `ADMIN_PASSWORD` / `SESSION_SECRET` | Sinh giá trị mới (`openssl rand -base64 24` / `openssl rand -hex 32`), cập nhật trong Render → **Environment** → **Save Changes** (Render tự redeploy). Đổi `SESSION_SECRET` sẽ tự đăng xuất mọi phiên Web Admin đang mở. |
| `GITHUB_STORAGE_TOKEN` | Tạo Fine-Grained PAT mới (`Contents: Read and write` chỉ trên repo TravelGo) → cập nhật trên Render → đợi deploy xanh và thử kiểm định/publish → thu hồi (Revoke) token cũ trên GitHub. |
| `TURSO_AUTH_TOKEN` | Tạo token Read & Write mới trong Turso Dashboard (`turso db tokens create travelgo-prod`) → cập nhật trên Render → kiểm tra `GET /health` trả về `status: ok` → thu hồi token cũ trên Turso. |

> Cập nhật đồng bộ tệp `.env.production.local` (nếu còn giữ cục bộ) hoặc xoá tệp này khỏi máy sau khi đã lưu toàn bộ bí mật vào trình quản lý mật khẩu.

### 4.6 Sao lưu dữ liệu Turso & Keystore ký số `.jks`

- **Sao lưu Turso định kỳ** (ngoài cơ chế lưu snapshot `.zip` bất biến trên GitHub Releases `dataset-v*`):
  ```bash
  turso db shell travelgo-prod .dump > "travelgo-prod-$(date +%F).sql"
  ```
- **Sao lưu Keystore Android (`~/.travelgo-keys/travelgo-release.jks`)**:
  - Giữ tối thiểu **2 bản sao ngoại tuyến** (ví dụ ổ USB mã hoá + kho lưu trữ bảo mật riêng) kèm alias và mật khẩu trong trình quản lý mật khẩu.
  - **Không bao giờ** commit tệp `.jks`, `.keystore`, `keystore.properties` hay `.env.production.local` vào Git.
  - Nếu mất keystore, mọi bản APK ký bằng khóa mới sẽ bị Android từ chối cài đè, buộc người dùng phải gỡ cài đặt (mất **Trạm yêu thích**, **Tuyến yêu thích** và **Lịch sử tìm đường** trong Room).

### 4.7 Xử lý sự cố thường gặp

- **Render báo lỗi ngay khi khởi động**: kiểm tra log Render — `backend/src/config.ts` sẽ chặn khởi động nếu `ADMIN_PASSWORD` hoặc `SESSION_SECRET` ngắn hơn 16 ký tự, còn giá trị mặc định, hoặc thiếu `TURSO_AUTH_TOKEN` / `GITHUB_STORAGE_TOKEN` khi đã khai báo URL/repo tương ứng.
- **Đăng nhập Web Admin bị `429 Too Many Requests`**: cơ chế chống brute-force khóa tạm IP sau 10 lần nhập sai mật khẩu trong cửa sổ 15 phút; đợi hết thời gian trong header `Retry-After` rồi đăng nhập lại (đăng nhập thành công tự xóa bộ đếm).
- **Mở Web Admin lần đầu mất ~30–50 giây**: bình thường trên Render Free sau 15 phút không có truy cập; ứng dụng Android hoàn toàn không bị ảnh hưởng vì đọc trực tiếp từ `https://data.<domain>`.
- **Chưa thấy nhánh `gh-pages` khi cấu hình GitHub Pages**: luôn hoàn tất Chặng 7 (deploy Render xanh với `AUTO_SEED_ON_START=true`) trước Chặng 8 để Backend tự khởi tạo nhánh `gh-pages` cùng `api/releases/latest` và `CNAME`. Nếu lần khởi tạo trước từng gặp lỗi mạng tạm thời tới GitHub, chỉ cần khởi động lại (Manual Deploy / Restart) trên Render — Backend sẽ tự đồng bộ phục hồi `api/releases/latest` lên `gh-pages`.
