# Dữ liệu nền cố định, không đồng bộ theo mạng lưới hiện hành

TravelGo lấy tập con 118 tuyến phổ thông đầy đủ dữ liệu được lọc từ 129 tuyến gốc trong `tools/baseline-data/raw/` (trước đây là `data/raw/`) làm dữ liệu nền cố định và không cập nhật theo mạng lưới, giá vé hay chính sách miễn vé hiện hành của thành phố. Phần nghiên cứu thị trường trong PRD chỉ dùng làm bối cảnh, không dùng để sửa dữ liệu; các tuyến đặc biệt hoặc thiếu/lệch dữ liệu trong nguồn gốc (11 tuyến) và các trạm mồ côi không thuộc tuyến nào được loại bỏ ngay ở bước chuẩn hoá thay vì gánh logic xử lý ngoại lệ trong ứng dụng. Chỉ bộ dữ liệu nền mới kiểm chứng được trực tiếp, còn việc bám mạng lưới hiện hành cần nguồn dữ liệu mở mà đợt khảo sát không tìm thấy.

## Consequences

App luôn phải nói rõ kết quả là trên mạng tuyến nền; mọi tuyến trong bộ dữ liệu nền đảm bảo đầy đủ 2 chiều, giá vé, giãn cách, giờ hoạt động và hình dạng đường; cập nhật dữ liệu hiện hành là việc của giai đoạn sau MVP.
