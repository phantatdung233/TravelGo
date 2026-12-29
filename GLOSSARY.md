# TravelGo

Thuật ngữ cho việc tra cứu và tìm đường xe buýt trong phạm vi dữ liệu của TravelGo.

## Dữ liệu nền

**Bộ dữ liệu nền**:
Bộ dữ liệu tuyến và trạm cố định được chọn làm cơ sở cho TravelGo; không mặc nhiên đại diện cho mạng lưới xe buýt hiện hành.
_Avoid_: dữ liệu hiện hành, mạng lưới thành phố

**Tuyến**:
Một số hiệu tuyến (RouteNo) trong bộ dữ liệu nền, mang thông tin vận hành; không mặc nhiên đang hoạt động lúc người dùng tìm đường.
_Avoid_: line, chuyến

**Chiều tuyến**:
Một chiều di chuyển xác định bởi cặp (RouteId, StationDirection) với thứ tự trạm của nó; hai chiều của cùng tuyến là hai thực thể riêng, nguồn không bắt buộc có đủ hai chiều. Trên giao diện rút gọn dùng nhãn `Chiều đi` / `Chiều về` (kèm phụ đề trạm đầu → trạm cuối hoặc `Chiều đi: <trạm cuối>` khi tuyến chỉ có 1 chiều).

**Trạm**:
Một điểm dừng xác định duy nhất bởi StationId, có tên và toạ độ không phụ thuộc tuyến nào.
_Avoid_: bến, điểm dừng (khi đang nói về lượt trạm của chiều)

**Lượt trạm**:
Một lần một trạm xuất hiện trên một chiều tuyến, xác định duy nhất bởi (RouteId, StationDirection, StationOrder); giữ nguyên số thứ tự của nguồn, không đánh số lại.
_Avoid_: trạm của tuyến, stop-of-route

**Đoạn hình dạng**:
Chuỗi toạ độ pathPoints của một lượt trạm, mô tả đường đi từ lượt trạm ngay trước tới trạm đó trong chiều tuyến; đoạn này thuộc trạm đích, không thuộc trạm nguồn, và lượt trạm đầu của chiều tuyến không có đoạn hình dạng. Thiếu hoặc chưa xác minh thì là đoạn minh hoạ, không phải đường đi.

**Lượt trạm suy ra**:
Lượt trạm không có trong dữ liệu gốc nhưng được bổ sung vào bản chuẩn hoá từ một trạm thật phía chiều ngược của cùng tuyến; luôn mang dấu suy ra (`* Bổ sung từ chiều ngược`).

**Đoạn minh hoạ**:
Nét nối trực tiếp hai trạm thay cho đoạn hình dạng bị thiếu; chỉ để người dùng thấy được thứ tự trạm, không phải hình dạng đường và không bao giờ dùng làm đường đi bộ.

**Tuyến phổ thông**:
Tuyến thuộc nhóm vận hành "Phổ thông" hoặc "Công nhân" trong bộ dữ liệu nền, được dùng để tìm đường cho người đi lại hằng ngày. Có thể lọc nhanh theo nhóm `Trợ giá` và `VinBus`.

**Tuyến đặc biệt**:
Tuyến không thuộc nhóm phổ thông (buýt đường sông, phà, du lịch); vẫn tra cứu được nhưng không xuất hiện trong kết quả tìm đường.

## Tìm đường

**Đường đi bộ thực tế**:
Lộ trình theo mạng đường dành cho người đi bộ trong dữ liệu bản đồ, có hình dạng và khoảng cách của các đoạn đi qua; khác với đường nối thẳng giữa hai tọa độ. Không mặc nhiên phản ánh chướng ngại hoặc điều kiện tạm thời ngoài thực địa.

**Lần chuyển tuyến**:
Một lần xuống tuyến xe buýt đang đi để lên một tuyến xe buýt khác trong cùng hành trình; trạm xuống và trạm lên có thể là cùng một trạm, khác trạm thì khoảng cách đi bộ giữa hai trạm bị giới hạn.

**Phương án**:
Một hành trình hoàn chỉnh đề xuất cho một cặp điểm đi–đến, gồm các chặng đi bộ và chặng xe buýt theo đúng chiều tuyến; có thể sắp xếp theo `Ít chuyển`, `Nhanh nhất` (dựa trên tổng thời gian ước tính) hoặc `Đi bộ ít`.

**Chặng**:
Một đoạn liền mạch trong phương án: hoặc đi bộ, hoặc trên một chiều tuyến từ trạm lên đến trạm xuống.

**Thời gian ước tính**:
Tổng thời gian tính theo quy tắc công bố của TravelGo từ độ dài đoạn, tốc độ trung bình, giãn cách và kết quả đường đi bộ; không phải giờ xe tới trạm theo thời gian thực.

**Thời gian chờ**:
Thời gian dự phòng cho việc đợi xe ở mỗi lần lên tuyến, lấy bằng nửa giá trị giãn cách trung bình hoặc giá trị mặc định khi thiếu giãn cách.

**Giãn cách**:
Khoảng thời gian giữa hai chuyến liên tiếp của tuyến theo bộ dữ liệu nền; có thể là một khoảng chứ không phải một số.

**Khoảng cách chim bay**:
Khoảng cách đường thẳng giữa hai toạ độ, dùng cho việc xác định trạm gần nhất và ước lượng độ dài khi không có đoạn hình dạng; không được coi là khoảng cách đi bộ thực tế.

**Cache đường đi bộ**:
Kết quả đường đi bộ đã lấy từ dịch vụ trực tuyến và lưu trên máy, dùng lại theo khoá toạ độ làm tròn; chỉ được dùng khi khớp với điểm đang tìm.

**Phạm vi nghiệm thu tìm đường**:
Mạng tuyến đã được kiểm tra và xác minh dùng để đánh giá độ đúng của kết quả tìm đường, tách biệt với độ phủ toàn thành phố.

## Người dùng và dữ liệu cục bộ

**Địa điểm yêu thích**:
Một địa điểm do người dùng lưu trên máy, có tên, nhãn và toạ độ; không đồng bộ giữa các thiết bị.
_Avoid_: bookmark, favourite place

**Tuyến đã lưu**:
Một tuyến xe buýt được người dùng đánh dấu cục bộ để lọc nhanh ở mục `Đã lưu` trên màn `Tuyến` và quản lý trong `Địa điểm yêu thích`.

**Lịch sử tìm đường**:
Danh sách tối đa 20 cặp điểm đi–đến gần nhất đã tìm thành công, lưu cục bộ trên máy để mở lại nhanh.

**Nhãn dành riêng**:
Nhãn `"Nhà"` hoặc `"Nơi làm"` (tương thích ngược với nhãn cũ `"Nơi làm việc"`) mà mỗi nhãn chỉ gắn được cho một địa điểm yêu thích tại một thời điểm.

**Lộ trình quen thuộc**:
Một chạm tìm đường giữa `Nhà` và `Nơi làm` khi cả hai nhãn dành riêng đã được gán.
