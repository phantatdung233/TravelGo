# TravelGo

Thuật ngữ cho việc tra cứu và tìm đường xe buýt trong phạm vi dữ liệu của TravelGo.

## Dữ liệu nền

**Bộ dữ liệu nền**:
Bộ dữ liệu tuyến và trạm cố định được chọn làm cơ sở cho TravelGo; không mặc nhiên đại diện cho mạng lưới xe buýt hiện hành.
_Avoid_: dữ liệu hiện hành, mạng lưới thành phố

**Tuyến**:
Một số hiệu tuyến (RouteNo) trong bộ dữ liệu nền, mang thông tin vận hành; không mặc nhiên đang hoạt động lúc người dùng tìm đường. Trên màn `Tuyến` của Android, người dùng tìm kiếm trực tiếp theo từ khoá không dấu (số hiệu, tên tuyến, tên trạm) và đánh dấu lưu tuyến.
_Avoid_: line, chuyến

**Chiều tuyến**:
Một chiều di chuyển xác định bởi cặp (RouteId, StationDirection) với thứ tự trạm liên tục của nó; hai chiều của cùng tuyến là hai thực thể riêng và mọi tuyến trong bộ dữ liệu nền đều có đủ hai chiều. Trên giao diện rút gọn dùng nhãn `Chiều đi` / `Chiều về` kèm phụ đề trạm đầu → trạm cuối.

**Trạm**:
Một điểm dừng xác định duy nhất bởi StationId, có tên và toạ độ không phụ thuộc tuyến nào.
_Avoid_: bến, điểm dừng (khi đang nói về lượt trạm của chiều)

**Lượt trạm**:
Một lần một trạm xuất hiện trên một chiều tuyến, xác định duy nhất bởi (RouteId, StationDirection, StationOrder); giữ nguyên số thứ tự của nguồn, không đánh số lại.
_Avoid_: trạm của tuyến, stop-of-route

**Đoạn hình dạng**:
Chuỗi toạ độ pathPoints của một lượt trạm, mô tả đường đi từ lượt trạm ngay trước tới trạm đó trong chiều tuyến; đoạn này thuộc trạm đích, không thuộc trạm nguồn, và lượt trạm đầu của chiều tuyến không có đoạn hình dạng. Mọi lượt trạm tiếp theo trong bộ dữ liệu nền đều có đủ đoạn hình dạng.

**Tuyến phổ thông**:
Tuyến thuộc nhóm vận hành "Phổ thông" hoặc "Công nhân" đủ toàn bộ thông tin vận hành, hai chiều tuyến và đoạn hình dạng trong bộ dữ liệu nền (gồm cả tuyến trợ giá và tuyến xe buýt điện VinBus; trên Web Admin CMS có bộ lọc phân loại theo nhóm). Các tuyến đặc biệt hoặc thiếu dữ liệu trong nguồn gốc được loại bỏ ở bước chuẩn hoá.

## Tìm đường

**Đường đi bộ thực tế**:
Lộ trình theo mạng đường dành cho người đi bộ trong dữ liệu bản đồ, có hình dạng và khoảng cách của các đoạn đi qua; khác với đường nối thẳng giữa hai tọa độ. Không mặc nhiên phản ánh chướng ngại hoặc điều kiện tạm thời ngoài thực địa.

**Lần chuyển tuyến**:
Một lần xuống tuyến xe buýt đang đi để lên một tuyến xe buýt khác trong cùng hành trình; trạm xuống và trạm lên có thể là cùng một trạm, khác trạm thì khoảng cách đi bộ giữa hai trạm bị giới hạn.

**Phương án**:
Một hành trình hoàn chỉnh đề xuất cho một cặp điểm đi–đến trong màn `Tìm đường`, gồm các chặng đi bộ và chặng xe buýt theo đúng chiều tuyến theo giới hạn `Số tuyến tối đa` (`1 tuyến` đi thẳng hoặc `2 tuyến`, tối đa 1 lần chuyển) và được xếp hạng cố định theo `Ít chuyển` (`FEWEST_TRANSFERS`: ưu tiên ít lần chuyển, sau đó tổng thời gian ước tính nhỏ nhất, rồi quãng đường đi bộ ngắn nhất).

**Chặng**:
Một đoạn liền mạch trong phương án: hoặc đi bộ, hoặc trên một chiều tuyến từ trạm lên đến trạm xuống.

**Thời gian ước tính**:
Tổng thời gian tính theo quy tắc công bố của TravelGo từ độ dài đoạn, tốc độ trung bình, giãn cách và kết quả đường đi bộ; không phải giờ xe tới trạm theo thời gian thực.

**Mô phỏng xe buýt & Dự báo xe tới (ETA)**:
Vị trí xe buýt đang di chuyển theo chiều tuyến và dự báo thời gian xe sắp tới trạm (`Đang tới` / `~N phút` trên thẻ trạm Bản đồ; `Xe đang tới` / `Xe tới ~N phút` trên Chi tiết trạm) tính tất định hoàn toàn trên thiết bị từ `Bộ dữ liệu nền` (`Đoạn hình dạng`, `Lượt trạm`, `Giãn cách`, thời gian chuyến) và đồng hồ hệ thống; không phải luồng GPS trực tiếp từ máy chủ và không thay thế `Thời gian ước tính` của thuật toán tìm đường.
_Avoid_: GPS trực tiếp, dữ liệu thời gian thực từ máy chủ

**Thời gian chờ**:
Thời gian dự phòng cho việc đợi xe ở mỗi lần lên tuyến, lấy bằng nửa giá trị giãn cách trung bình của tuyến.

**Giãn cách**:
Khoảng thời gian giữa hai chuyến liên tiếp của tuyến theo bộ dữ liệu nền; có thể là một khoảng chứ không phải một số.

**Khoảng cách chim bay**:
Khoảng cách đường thẳng giữa hai toạ độ, dùng cho việc xác định trạm gần nhất; không được coi là khoảng cách đi bộ thực tế.

**Cache đường đi bộ**:
Kết quả đường đi bộ đã lấy từ dịch vụ trực tuyến và lưu trên máy, dùng lại theo khoá toạ độ làm tròn; chỉ được dùng khi khớp với điểm đang tìm.

**Phạm vi nghiệm thu tìm đường**:
Mạng tuyến đã được kiểm tra và xác minh dùng để đánh giá độ đúng của kết quả tìm đường, tách biệt với độ phủ toàn thành phố.

## Người dùng và dữ liệu cục bộ

**Trạm yêu thích**:
Một trạm dừng do người dùng đánh dấu lưu cục bộ trên máy (từ Bản đồ hoặc Chi tiết trạm), quản lý ở tab `Yêu thích → Trạm` và xuất hiện trong tìm kiếm Trang chủ; không đồng bộ giữa các thiết bị.
_Avoid_: bookmark, favourite stop, địa điểm yêu thích

**Tuyến yêu thích** (hoặc **Tuyến đã lưu**):
Một tuyến xe buýt được người dùng đánh dấu cục bộ để truy cập nhanh ở tab `Yêu thích → Tuyến` và trên Trang chủ; không đồng bộ giữa các thiết bị.

**Lịch sử tìm đường**:
Danh sách tối đa 20 cặp điểm đi–đến gần nhất đã tìm thành công, lưu cục bộ trên máy để mở lại nhanh từ Trang chủ hoặc `Cài đặt → Lịch sử tìm đường`.
