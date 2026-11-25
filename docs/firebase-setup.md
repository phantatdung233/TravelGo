# Cấu hình Firebase cho TravelGo

Ở giai đoạn `TASK-01`, dự án khai báo sẵn thư viện Firebase (`firebase-bom`, `firebase-storage`, `firebase-firestore`) và đặt tệp giữ chỗ `app/google-services.json` nhưng **chưa bật** plugin `com.google.gms.google-services` trong `app/build.gradle.kts` để mọi thành viên và CI đều build xanh khi chưa tạo project Firebase.

Khi thực hiện **`TASK-12` (Cập nhật dữ liệu nền theo phiên bản qua Firebase)**:

1. Tải tệp `google-services.json` thật của ứng dụng `com.example.travelgo` từ Firebase Console và đặt đè vào `app/google-services.json`.
2. Bật `alias(libs.plugins.google.services)` trong khối `plugins {}` của `app/build.gradle.kts`.
3. Không bao giờ đưa khoá service account (`*service-account*.json`) vào kho mã nguồn; chỉ dùng biến môi trường cho script phát hành `data/tools/publish.py`.
