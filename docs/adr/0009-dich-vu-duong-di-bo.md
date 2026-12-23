# Valhalla công khai cho dịch vụ đường đi bộ thực tế

Chấp nhận ngày 23/12/2026 theo TASK-08. TravelGo chọn **Valhalla công khai** (`https://valhalla1.openstreetmap.de/route`, `costing = "pedestrian"`, `units = "kilometers"`) làm nhà cung cấp đường đi bộ thực tế phía sau interface `WalkRouteProvider`, thay vì OSRM demo server (`router.project-osrm.org`).

## Lý do chọn Valhalla

Khi chạy đo spike 5 cặp toạ độ quanh khu vực Bến Thành (TP.HCM), OSRM demo vẫn chấp nhận đường dẫn `/route/v1/foot/...` và trả HTTP `200`, nhưng thực tế chỉ định tuyến theo hồ sơ **ô tô** (tốc độ ~45 km/h và vòng theo đường một chiều). Điều này làm sai lệch khoảng cách đi bộ (ảnh hưởng trực tiếp ngưỡng `200 m` chuyển tuyến và `800 m` đầu/cuối ở `TASK-09`) cũng như thời gian đi bộ ước tính.

Valhalla hỗ trợ `costing = "pedestrian"` thực thụ, trả khoảng cách và thời gian phù hợp tốc độ đi bộ thực tế (~4,1–4,9 km/h) cùng chuỗi hình dạng `polyline6` gọn nhẹ (độ chính xác `10^-6` độ ≈ `0,11 m`).

## Kết quả đo spike khi cache trống

> Lưu ý môi trường: số đo dưới đây thu bằng script HTTP (Python `urllib`, `User-Agent: TravelGo/1.0`, nghỉ `1,1 s` giữa mỗi yêu cầu) trên máy phát triển qua mạng internet cố định ngày 23/12/2026. Chưa đo trên mạng 4G và thiết bị thật — cần bổ sung/đối chiếu lại trên `/debug/walk` trước đợt đo `TASK-13B`.

| Cặp toạ độ (TP.HCM) | OSRM demo `/foot/` | Độ trễ OSRM | Valhalla `pedestrian` | Độ trễ Valhalla |
|---|---|---:|---|---:|
| Chợ Bến Thành → Công viên 23/9 | `660 m` / `50,2 s` (bất thường ~47 km/h) | `744 ms` | `835 m` / `620 s` (~4,85 km/h) | `1 055 ms` |
| Chợ Bến Thành → Nhà hát TP | `1 484 m` / `146,9 s` (vòng ô tô) | `929 ms` | `799 m` / `634 s` (~4,54 km/h) | `1 050 ms` |
| Dinh Độc Lập → Nhà thờ Đức Bà | `1 643 m` / `176,8 s` (vòng ô tô) | `659 ms` | `724 m` / `633 s` (~4,12 km/h) | `1 147 ms` |
| Bưu điện Trung tâm → Phố đi bộ Nguyễn Huệ | `1 267 m` / `147,1 s` | `639 ms` | `965 m` / `705 s` (~4,93 km/h) | `1 977 ms` |
| Chợ Bến Thành → Bảo tàng Mỹ thuật TP | `751 m` / `64,2 s` (vòng ô tô) | `636 ms` | `254 m` / `194 s` (~4,71 km/h) | `948 ms` |

| Nhà cung cấp | Số mẫu thành công | `p50` | `p95` |
|---|---:|---:|---:|
| OSRM demo (`router.project-osrm.org`) | 5/5 | `659 ms` | `929 ms` |
| Valhalla công khai (`valhalla1.openstreetmap.de`) | 5/5 | `1 055 ms` | `1 977 ms` |

## Điều khoản sử dụng & giới hạn công khai

- Cả OSRM demo và Valhalla công khai (`valhalla1.openstreetmap.de` do FOSSGIS vận hành) đều là máy chủ cộng đồng dùng cho mục đích thử nghiệm/học tập, không có SLA, không dùng để gửi lưu lượng cao đột biến và yêu cầu `User-Agent` định danh rõ ràng.
- Khi gặp HTTP `429` (giới hạn tần suất), client phải trả `WalkResult.Error(WalkErrorKind.Server)`, không tự retry liên tục và ghi log cảnh báo để theo dõi.
- Cache đường đi bộ trên thiết bị (`ADR-0002`, TTL 30 ngày, ngưỡng khớp `8 m`) và giới hạn làm ấm cache tối đa `10` yêu cầu đồng thời (`warm()`) giúp giảm tối đa số lượt gọi ra máy chủ công khai.

## Hệ quả

- `RemoteWalkRouteProvider` gửi `POST /route` với `User-Agent: TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)`, giải mã `trip.legs[0].shape` (`polyline6`), quy đổi `trip.summary.length` (km → m) và `trip.summary.time` (giây).
- Chuỗi `polyline6` hợp lệ luôn được kiểm tra khác rỗng trước khi trả `WalkResult.Ok`; mảng/chuỗi rỗng hoặc mã lỗi không tìm thấy đường từ Valhalla (`154`, `170`, `171`, `172`, `442`) được quy về `WalkResult.Error(WalkErrorKind.NoRoute)`.
- Khi cần vận hành production vượt giới hạn máy chủ cộng đồng, có thể thay adapter sau `WalkRouteProvider` bằng instance Valhalla tự host hoặc nhà cung cấp trả phí mà không đổi `domain/` hay thuật toán tìm đường.
