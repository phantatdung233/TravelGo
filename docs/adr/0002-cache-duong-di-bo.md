# Cache đường đi bộ theo toạ độ làm tròn 4 chữ số

Kết quả đường đi bộ từ dịch vụ trực tuyến được lưu trên máy với khoá là toạ độ hai đầu mút làm tròn 4 chữ số thập phân (khoảng 11 m), dùng lại khi điểm đang tìm nằm trong 8 m của khoá, hết hạn sau 30 ngày, lưu kèm hình dạng, khoảng cách, thời gian, tên dịch vụ và thời điểm lấy. Khoá chính xác từng toạ độ GPS khiến cache gần như không bao giờ trúng vì mỗi lần mở app vị trí lệch vài mét; làm tròn quá thô thì dùng nhầm đường của điểm cách xa. Ngưỡng 8 m nhỏ hơn nhiều so với giới hạn 200 m khi chuyển trạm và 800 m mỗi đầu nên không làm sai kết luận về giới hạn đi bộ.

## Consequences

Cache chỉ được dùng khi khớp với điểm đang tìm; thiếu một đoạn nào thì không trả phương án, đúng quy tắc xử lý mất mạng của PRD.
