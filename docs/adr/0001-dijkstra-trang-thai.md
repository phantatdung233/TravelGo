# Tìm đường bằng Dijkstra có trạng thái trên đồ thị trạm–chiều tuyến

TravelGo tính phương án xe buýt trên máy bằng Dijkstra trên đồ thị có trạng thái: mỗi nút là (trạm, chiều tuyến đang dùng) hoặc trạng thái "đang đi bộ", cạnh gồm đi bộ tới trạm, lên tuyến, chạy theo đúng thứ tự trạm của chiều, xuống tuyến. Giới hạn một lần chuyển tuyến nằm ở số lần cạnh "xuống → lên" trên đường đi. Đã cân nhắc brute-force ghép trạm trước/sau với mọi cặp tuyến: đơn giản hơn nhưng phình nhanh khi thêm cạnh đi bộ và khó chứng minh đúng chiều; brute-force chỉ còn dùng làm oracle cho bộ 20 ca nghiệm thu.

## Consequences

Thời gian ước tính và số lần chuyển tuyến là chi phí của cùng một lần chạy; đổi chế độ xếp hạng chỉ là đổi hàm so sánh trên kết quả đã dựng, không cần chạy lại.
