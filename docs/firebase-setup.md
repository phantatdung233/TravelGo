# Cấu hình Firebase cho TravelGo

Ở `TASK-01`, dự án khai báo sẵn thư viện Firebase (`firebase-bom`, `firebase-storage`, `firebase-firestore`) và đặt tệp giữ chỗ `app/google-services.json`. Plugin `com.google.gms.google-services` trong `app/build.gradle.kts` tạm để tắt để cả nhóm và CI vẫn biên dịch được khi chưa tạo project Firebase.

Khi làm tới `TASK-12` (Cập nhật dữ liệu nền theo phiên bản qua Firebase):

1. Tải `google-services.json` thật của `com.example.travelgo` từ Firebase Console và ghi đè vào `app/google-services.json`.
2. `app/build.gradle.kts` tự động bật `com.google.gms.google-services` khi tệp `app/google-services.json` chứa `"project_info"`.
3. Không đưa khoá service account (`*service-account*.json`, `*-firebase-adminsdk-*.json`) vào kho mã nguồn; truyền qua biến môi trường khi chạy `data/tools/publish.py`.
4. Xem hướng dẫn quy tắc bảo mật chỉ đọc và phát hành chi tiết tại [docs/firebase.md](./firebase.md).
