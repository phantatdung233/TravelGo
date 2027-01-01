# [Đã cập nhật] Tự động tìm địa chỉ có debounce 500 ms kèm giới hạn tốc độ 1 req/s

> **Trạng thái**: Đã cập nhật so với quyết định ban đầu ("chỉ tìm khi bấm nút Tìm"). Để trải nghiệm tìm kiếm hợp nhất mượt mà hơn trên Trang chủ, Bản đồ và bảng chọn điểm, TravelGo tự động truy vấn địa chỉ khi người dùng ngừng gõ **`500 ms`** (`DEFAULT_ADDRESS_DEBOUNCE_MS = 500L`) khi chuỗi nhập đạt tối thiểu **`3` ký tự** (`GEOCODE_MIN_QUERY_LENGTH = 3`) thông qua bộ điều phối dùng chung `DebouncedGeocoder` (`core/domain/DebouncedGeocoder.kt`, dùng tại `HomeViewModel`, `MapViewModel` và `PlaceSearchViewModel`), đồng thời vẫn cho phép gửi ngay không chờ debounce khi bấm nút Tìm trong `PlaceSearchViewModel.submitSearch`.

## Bảo vệ giới hạn nhà cung cấp (Nominatim)

Dù chuyển sang tự động gợi ý có debounce thay vì chờ bấm nút ở mọi màn hình, TravelGo vẫn giữ các lớp kiểm soát nghiêm ngặt để bảo vệ máy chủ Nominatim công cộng và không gửi yêu cầu theo từng phím bấm:
- **Debounce `500 ms` + huỷ yêu cầu cũ**: `DebouncedGeocoder` chỉ gửi yêu cầu sau khi người dùng dừng gõ `500 ms`, huỷ ngay coroutine cũ nếu chuỗi thay đổi và bỏ qua chuỗi `< 3` ký tự.
- **Giới hạn tần suất `1 req/s` toàn ứng dụng**: `GeocodeRateLimiter` (`GEOCODE_RATE_LIMIT_MILLIS = 1_000L`, singleton trong `PlaceSearchModule`) điều tiết mọi yêu cầu mạng đi qua `NominatimGeocodingProvider`, không tự retry khi nhận HTTP `429`.
- **Cache cục bộ Room (`geocode_cache`, TTL 7 ngày)**: `CachingGeocodingProvider` lưu kết quả theo khoá chuẩn hoá + vùng lân cận để tái sử dụng không cần gọi lại mạng, và lọc kết quả trong bán kính `25 km` quanh TP.HCM (`HCMC_VIEWBOX`, `bounded = 1`).

## Consequences

- Trong giao diện tìm kiếm hợp nhất (`Trang chủ` và `Bản đồ`), nhóm gợi ý cục bộ (Tuyến, Trạm, Trạm yêu thích — debounce `200 ms`) hiển thị ngay lập tức trước; nhóm địa chỉ trực tuyến (debounce `500 ms`) tự động tải và hiển thị ngay bên dưới mà không cần thao tác bấm nút riêng.
- Khi mất mạng hoặc dịch vụ quá tải, phần tìm tuyến/trạm cục bộ vẫn hoạt động đầy đủ và nhóm địa chỉ chỉ hiển thị thông báo ngắn gọn theo `GeocodeErrorKind`.
