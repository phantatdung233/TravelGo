# Dữ liệu nền cố định, không đồng bộ theo mạng lưới hiện hành

TravelGo lấy bộ 129 tuyến trong `data/raw/` làm dữ liệu nền cố định và không cập nhật theo mạng lưới, giá vé hay chính sách miễn vé hiện hành của thành phố. Phần nghiên cứu thị trường trong PRD chỉ dùng làm bối cảnh, không dùng để sửa dữ liệu; các giá trị thiếu hoặc mâu thuẫn được hiển thị rõ là thiếu hoặc mâu thuẫn thay vì suy đoán. Chỉ bộ dữ liệu nền mới kiểm chứng được trực tiếp, còn việc bám mạng lưới hiện hành cần nguồn dữ liệu mở mà đợt khảo sát không tìm thấy.

## Consequences

App luôn phải nói rõ kết quả là trên mạng tuyến nền; cập nhật dữ liệu hiện hành là việc của giai đoạn sau MVP.
