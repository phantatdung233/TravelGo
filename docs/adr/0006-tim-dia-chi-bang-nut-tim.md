# Tìm địa chỉ bằng nút Tìm, không gợi ý khi gõ

Tìm địa điểm theo tên hoặc địa chỉ chỉ chạy khi người dùng bấm nút Tìm; không gọi dịch vụ theo từng ký tự. Cách này không phụ thuộc nhà cung cấp và giữ được khả năng dùng Nominatim công cộng, vốn cấm gợi ý tự động khi gõ và giới hạn một yêu cầu mỗi giây cho cả ứng dụng. Tìm tuyến và trạm vẫn gợi ý ngay khi gõ vì chạy hoàn toàn trên dữ liệu cục bộ.

## Consequences

Giao diện tìm kiếm hợp nhất có hai hành vi khác nhau cho hai nhóm kết quả; phần gợi ý cục bộ phải hiện trước và tách rõ với mục "Tìm địa chỉ" cần bấm nút.
