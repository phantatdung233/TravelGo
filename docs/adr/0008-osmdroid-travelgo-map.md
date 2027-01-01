# osmdroid cho TravelGoMap

Chấp nhận ngày 03/12/2026 theo TASK-03A và quyết định của người dùng. TravelGo hỗ trợ Android 8.0/API 26 và chọn osmdroid 6.1.20 nhúng qua Compose AndroidView. MapLibre 13.7.1 đã được thử trước, sau đó gỡ dependency và Activity spike khỏi app.

## Kết quả thực tế

| Thư viện và môi trường | Tile đầu tiên | Polyline | Zoom 3 giây |
|---|---|---|---|
| MapLibre Vulkan, Pixel_7 API 35, debug | 6213–6767 ms ở frame sau HTTP | CPU submit 2,79–5,87 ms | 120–154 callback frame |
| MapLibre OpenGL, Pixel_7 API 35, debug | 7491 ms ở frame sau HTTP | CPU submit 2,78 ms | 91 callback frame |
| MapLibre Vulkan, AVD API 26 | Crash No Vulkan compatible GPU found | Chưa đo hợp lệ | Chưa đo hợp lệ |
| MapLibre OpenGL, AVD API 26 | Native SIGSEGV lặp lại | Chưa đo hợp lệ | Chưa đo hợp lệ |
| osmdroid, Pixel_7 API 35, spikeBenchmark ART speed | 2839 / 551 / 571 ms | CPU draw đầu 1,4092 / 0,1937 / 0,6274 ms | 167 / 154 / 177 lượt vẽ |
| osmdroid, API 26, spikeBenchmark ART speed | 1221 ms | CPU draw đầu 0,1232 ms | 155 lượt vẽ |

osmdroid hiển thị tile, ba marker, polyline 100 điểm và attribution trên hai AVD. MapLibre chưa đáp ứng tính ổn định trên AVD API 26 sau khi thử hai backend, vì vậy chọn osmdroid theo phương án dự phòng của task.

## Cách diễn giải

Các lượt osmdroid dùng package riêng, isDebuggable=false và ART speed. Lượt đầu của package có cache riêng, các lượt sau tái sử dụng cache. Mốc tile đo sau lượt vẽ CPU có tile hợp lệ, chưa đo compositor trình bày pixel. Polyline đo thời gian draw trên CPU. Zoom tự động, chưa có ngưỡng jank nghiệm thu.

Phép đo debug trước đó có độ trễ lớn ở khởi tạo Compose. Cần đọc số đo cùng trạng thái build/ART. Crash API 26 của MapLibre ghi nhận trên emulator x86_64, chưa xác minh điện thoại ARM thật.

## Hệ quả

`TravelGoMap` quản lý lifecycle osmdroid, gửi `User-Agent` định danh `TravelGo` qua `OsmdroidConfig` (`TRAVELGO_OSM_TILE_SOURCE`) và ghi nhận nguồn bản đồ OpenStreetMap trong tài liệu dự án (`README.md`). Khi mất mạng hoặc lỗi tải tile, lớp phủ thông báo hiển thị trên nền `surfaceContainerLow` và giữ nguyên overlay vị trí. Logic camera, marker pool và quyền ở tầng domain/location được tách biệt rõ ràng.

Cần kiểm tra bản release trên thiết bị thật và mạng 4G/Wi-Fi trước khi cam kết hiệu năng sản phẩm.

Định vị dùng `LocationManager` của Android qua `core/location/` (`AndroidCurrentLocationProvider`, `LocationPermissionController`, `PlatformObservers`), phân biệt quyền `Granted`, `Denied` và `PermanentlyDenied`. Đăng ký các provider được phép truy cập, kể cả khi đang tắt, để khôi phục lấy vị trí khi provider bật lại trong lúc màn hình vẫn mở. Listener vị trí và `MapView` được giải phóng khi rời màn hình.
