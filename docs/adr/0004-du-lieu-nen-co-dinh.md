# Dữ liệu nền chuẩn hoá, quản trị tập trung tại Backend SQLite/Turso CMS

> **Cập nhật (Spec #81 & triển khai Production $0)**: Chuyển nguồn chân lý (Source of Truth) của **Bộ dữ liệu nền** từ tệp JSON nhúng cứng trong APK sang cơ sở dữ liệu quan hệ tại Backend (`backend/`) sử dụng `@libsql/client` (**SQLite cục bộ** cho dev/test và **Turso Cloud** trên production), quản trị qua Web Admin (`admin-web/`) với vòng đời trạng thái tuyến `DRAFT` / `PUBLISHED` / `ARCHIVED` và đồng bộ snapshot qua HTTP khi ứng dụng khởi động lần đầu (sau đó dùng cache cục bộ hoàn toàn ngoại tuyến). Bộ dữ liệu gốc `.xyz` và quy trình nạp khởi tạo 118 tuyến được chuyển vào `backend/seed/raw/` và `backend/src/seed/seedBaseline.ts`.

## Bối cảnh & nguyên tắc lọc dữ liệu

TravelGo lấy tập con **118 tuyến phổ thông** đầy đủ dữ liệu được lọc từ 129 tuyến gốc trong `backend/seed/raw/` làm dữ liệu nền khởi tạo (`1.0.0`, gồm 236 chiều tuyến, 4.279 trạm, 9.888 lượt trạm) và không tự động đồng bộ theo mạng lưới hay thời gian thực từ bên ngoài. Các tuyến đặc biệt hoặc thiếu/lệch dữ liệu trong nguồn gốc (11 tuyến) và các trạm mồ côi không thuộc tuyến nào được loại bỏ ngay ở bước chuẩn hoá/kiểm định thay vì gánh logic xử lý ngoại lệ trong ứng dụng.

## Consequences

- Mọi chỉnh sửa **Tuyến**, **Trạm**, **Chiều tuyến**, **Lượt trạm** và **Đoạn hình dạng** đều thực hiện qua Web Admin và lưu bền vững trên SQLite cục bộ / Turso Cloud (`@libsql/client`); tuyến `DRAFT` hoặc `ARCHIVED` không bị xuất vào snapshot phát hành.
- Trước mỗi lần phát hành, Backend đọc tập dữ liệu công bố qua `loadPublishedDataset` (`backend/src/services/publishedDataset.ts`) và chạy bộ kiểm định toàn vẹn đồ thị đảm bảo mọi tuyến `PUBLISHED` đều có đủ 2 chiều, ≥ 2 trạm mỗi chiều, thứ tự `StationOrder` liên tục, giá vé/giãn cách/giờ hoạt động hợp lệ, đủ đoạn hình dạng và 0 trạm mồ côi.
- Ứng dụng Android không còn nhúng sẵn JSON nền trong APK (giữ bản cài nhẹ và luôn nhận dữ liệu mới nhất từ CMS / CDN `gh-pages`), đồng thời vẫn giữ nguyên tốc độ tra cứu, tìm **Phương án** Dijkstra ngoại tuyến sau lần đồng bộ đầu tiên và luôn nêu rõ mọi thời lượng chuyến đi là ước tính.
