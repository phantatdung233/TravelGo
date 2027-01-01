# [Đã cập nhật] OSRM Foot FOSSGIS (chính) và Valhalla (dự phòng) cho dịch vụ đường đi bộ thực tế

> **Trạng thái hiện tại**: Đã cập nhật kiến trúc chuỗi dự phòng (`FallbackWalkRouteProvider` bọc sau `CachingWalkRouteProvider` trong `JourneyModule`): dùng **`OsrmFootWalkRouteProvider`** (`https://routing.openstreetmap.de/routed-foot`, hồ sơ đi bộ chuyên dụng do FOSSGIS vận hành) làm nhà cung cấp **chính (PRIMARY)** và **`RemoteWalkRouteProvider`** (Valhalla công khai `https://valhalla1.openstreetmap.de/route`, `costing = "pedestrian"`) làm nhà cung cấp **dự phòng (SECONDARY)** khi dịch vụ chính gặp lỗi mạng, timeout hoặc lỗi máy chủ.

## Bối cảnh lịch sử (TASK-08)

Ban đầu (23/12/2026), khi chạy đo spike 5 cặp toạ độ quanh khu vực Bến Thành (TP.HCM), máy chủ OSRM demo (`router.project-osrm.org`) tuy chấp nhận đường dẫn `/route/v1/foot/...` và trả HTTP `200`, nhưng thực tế chỉ định tuyến theo hồ sơ **ô tô** (tốc độ ~45 km/h và vòng theo đường một chiều). Điều này làm sai lệch khoảng cách đi bộ (ảnh hưởng trực tiếp ngưỡng `200 m` chuyển tuyến và `800 m` đầu/cuối) cũng như thời gian đi bộ ước tính.

Do đó dự án ban đầu chọn Valhalla công khai (`valhalla1.openstreetmap.de`) hỗ trợ `costing = "pedestrian"` thực thụ với `polyline6`. Về sau, máy chủ OSRM đi bộ chuyên dụng của FOSSGIS (`routing.openstreetmap.de/routed-foot`) vừa chạy đúng hồ sơ đi bộ vừa cho tốc độ phản hồi tốt hơn nên được đưa lên làm nguồn chính, còn Valhalla giữ vai trò nguồn dự phòng tự động để tăng độ tin cậy khi một trong hai máy chủ cộng đồng gặp sự cố.

## Kết quả đo spike ban đầu khi cache trống (23/12/2026)

> Lưu ý môi trường: số đo lịch sử dưới đây đối chiếu OSRM demo (hồ sơ ô tô) với Valhalla `pedestrian`, thu bằng script HTTP (Python `urllib`, `User-Agent: TravelGo/1.0`, nghỉ `1,1 s` giữa mỗi yêu cầu) trên mạng cố định.

| Cặp toạ độ (TP.HCM) | OSRM demo `/foot/` (ô tô) | Độ trễ OSRM demo | Valhalla `pedestrian` | Độ trễ Valhalla |
|---|---|---:|---|---:|
| Chợ Bến Thành → Công viên 23/9 | `660 m` / `50,2 s` (~47 km/h) | `744 ms` | `835 m` / `620 s` (~4,85 km/h) | `1 055 ms` |
| Chợ Bến Thành → Nhà hát TP | `1 484 m` / `146,9 s` (vòng ô tô) | `929 ms` | `799 m` / `634 s` (~4,54 km/h) | `1 050 ms` |
| Dinh Độc Lập → Nhà thờ Đức Bà | `1 643 m` / `176,8 s` (vòng ô tô) | `659 ms` | `724 m` / `633 s` (~4,12 km/h) | `1 147 ms` |
| Bưu điện Trung tâm → Phố đi bộ Nguyễn Huệ | `1 267 m` / `147,1 s` | `639 ms` | `965 m` / `705 s` (~4,93 km/h) | `1 977 ms` |
| Chợ Bến Thành → Bảo tàng Mỹ thuật TP | `751 m` / `64,2 s` (vòng ô tô) | `636 ms` | `254 m` / `194 s` (~4,71 km/h) | `948 ms` |

## Điều khoản sử dụng & giới hạn công khai

- Cả OSRM Foot FOSSGIS (`routing.openstreetmap.de/routed-foot`) và Valhalla công khai (`valhalla1.openstreetmap.de`) đều là máy chủ cộng đồng do FOSSGIS vận hành, không có SLA, không dùng để gửi lưu lượng cao đột biến và yêu cầu `User-Agent` định danh rõ ràng (`TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)`).
- Khi gặp HTTP `429` (giới hạn tần suất), cả hai client đều trả `WalkResult.Error(WalkErrorKind.Server)`, không tự retry liên tục và ghi log cảnh báo để theo dõi.
- Cache đường đi bộ trên thiết bị (`ADR-0002`, `CachingWalkRouteProvider` + Room `walk_route_cache`, TTL 30 ngày, ngưỡng khớp `8 m`) kết hợp chiến lược kiểm chứng lười theo lô của `JourneyPlanner` (`ADR-0001`) giúp giảm tối đa số lượt gọi ra máy chủ công khai.

## Hệ quả

- `JourneyModule` kết nối `CachingWalkRouteProvider` bọc ngoài `FallbackWalkRouteProvider(primary = OsrmFootWalkRouteProvider, secondary = RemoteWalkRouteProvider)`.
- `OsrmFootWalkRouteProvider` gọi `GET /route/v1/foot/{lng1},{lat1};{lng2},{lat2}?overview=full&geometries=polyline6`, giải mã `polyline6` và quy đổi mã `NoRoute` / `NoSegment` về `WalkErrorKind.NoRoute`.
- `FallbackWalkRouteProvider` giữ nguyên kết quả `WalkErrorKind.NoRoute` từ nguồn chính; chỉ chuyển sang `RemoteWalkRouteProvider` (Valhalla `POST /route`, `costing = "pedestrian"`, `units = "kilometers"`, mã lỗi `154, 170, 171, 172, 442..445` → `NoRoute`) khi nguồn chính gặp lỗi `Network`, `Timeout` hoặc `Server`.
- Khi cần vận hành production vượt giới hạn máy chủ cộng đồng, có thể thay adapter sau `WalkRouteProvider` bằng instance OSRM/Valhalla tự host hoặc nhà cung cấp trả phí mà không đổi `domain/` hay thuật toán tìm đường.
