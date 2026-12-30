# Phát hành và cập nhật bộ dữ liệu nền qua Firebase

Tài liệu này mô tả cấu hình Firebase chỉ đọc (`ADR-0003`, `PRD #15`) và quy trình phát hành gói dữ liệu nền phiên bản mới cho `TASK-12`. Ứng dụng Android **không bật Firebase Authentication** và **không có quyền ghi** lên Firestore hay Storage.

## 1. Cấu trúc dữ liệu trên Firebase

- **Cloud Firestore** — 1 tài liệu duy nhất tại `datasets/latest`:
  ```json
  {
    "version": "1.0.1",
    "releasedAt": "2026-12-16T00:00:00+07:00",
    "sizeBytes": 623456,
    "sha256": "<64 ký tự hex chữ thường của baseline.zip>",
    "url": "gs://<bucket>/baseline/baseline-1.0.1.zip"
  }
  ```
- **Firebase Storage** — 1 gói nén cho mỗi phiên bản tại:
  `gs://<bucket>/baseline/baseline-<version>.zip`
  Gói zip gồm 4 tệp ở thư mục gốc: `manifest.json`, `stops.json`, `directions.json`, `routes.json`.

## 2. Quy tắc bảo mật chỉ đọc

### Firestore Rules
```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /datasets/latest {
      allow read: if true;
      allow write: if false;
    }
    match /{document=**} {
      allow read, write: if false;
    }
  }
}
```

### Firebase Storage Rules
```
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /baseline/{file} {
      allow read: if true;
      allow write: if false;
    }
    match /{allPaths=**} {
      allow read, write: if false;
    }
  }
}
```

> Lưu ý: Tương ứng yêu cầu gọn trong `TASK-12.md`:
> ```
> match /datasets/{file} { allow read: if true; allow write: if false; }
> match /latest        { allow read: if true; allow write: if false; }
> ```
> Bản rule triển khai thực tế ở trên khoá toàn bộ các đường dẫn khác (`allow read, write: if false`) và không cho phép bất kỳ client nào ghi.

## 3. Cấu hình ứng dụng Android

1. Tạo project Firebase (không bật Auth), kích hoạt Cloud Firestore và Firebase Storage, áp dụng hai bộ rule ở mục 2.
2. Đăng ký ứng dụng Android package `com.travelgo.app`, tải `google-services.json` thật và ghi đè vào `app/google-services.json`.
3. `app/build.gradle.kts` tự động áp dụng plugin `com.google.gms.google-services` khi phát hiện trường `"project_info"` trong `app/google-services.json`. Khi vẫn đang dùng tệp giữ chỗ cục bộ, bản build debug/CI vẫn biên dịch bình thường và ứng dụng tiếp tục dùng **Bản nhúng sẵn**.

## 4. Phát hành gói mới bằng `tools/baseline-data/scripts/publish.py`

> **Bảo mật khoá:** Không bao giờ commit tệp khoá service account (`*service-account*.json`, `*-firebase-adminsdk-*.json` đã bị chặn trong `.gitignore`). Luôn truyền đường dẫn qua biến môi trường.

Cài dependency Python (chỉ cần khi upload thật):
```bash
pip install firebase-admin
```

### Kiểm tra đóng gói cục bộ (`--dry-run`, không cần khoá hay upload)
```bash
python3 tools/baseline-data/scripts/publish.py \
  --assets app/src/main/assets/baseline \
  --bucket <ten-bucket>.appspot.com \
  --version 1.0.1 \
  --released-at 2026-12-16T00:00:00+07:00 \
  --output-zip /tmp/baseline-1.0.1.zip \
  --dry-run
```

### Tải lên Firebase Storage và cập nhật Firestore `datasets/latest`
```bash
export GOOGLE_APPLICATION_CREDENTIALS="/duong-dan-ngoai-repo/travelgo-firebase-adminsdk.json"
python3 tools/baseline-data/scripts/publish.py \
  --assets app/src/main/assets/baseline \
  --bucket <ten-bucket>.appspot.com \
  --version 1.0.1 \
  --released-at 2026-12-16T00:00:00+07:00
```
Script cũng chấp nhận biến môi trường `FIREBASE_SERVICE_ACCOUNT` nếu không đặt `GOOGLE_APPLICATION_CREDENTIALS`.

## 5. Kịch bản kiểm chứng trực quan khi demo
1. Mở app với bản nhúng `1.0.0`, vào **Cài đặt → Phiên bản dữ liệu**, xác nhận nhãn `"Bản nhúng sẵn"`.
2. Phát hành gói hợp lệ `1.0.1` bằng lệnh ở mục 4, bấm **Kiểm tra cập nhật** trên app và xác nhận màn chuyển sang `Phiên bản 1.0.1` cùng nhãn `"Cập nhật từ xa (dd/MM/yyyy)"`.
3. Tạm sửa trường `sha256` của `datasets/latest` sang một chuỗi hex 64 ký tự sai và nâng `version` lên `1.0.2`, bấm **Kiểm tra cập nhật** lại: ứng dụng từ chối gói, xoá thư mục tạm `pending/`, ghi log tag `DataUpdater` và giữ nguyên `1.0.1`.
