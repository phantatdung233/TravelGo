# Bổ sung trạm thiếu từ chiều ngược, có cờ suy ra

Ba chiều trong bộ dữ liệu nền bị thiếu một trạm so với chiều ngược của cùng tuyến: R8/chiều 0, R57/chiều 0 và R130/chiều 1. Mỗi gap đi kèm một đoạn hình dạng bị cắt gần như không gặp ở phần còn lại của dữ liệu, và chiều ngược có một trạm thật nằm đúng trong khoảng trống đó. Bản chuẩn hoá vì vậy thêm ba lượt trạm này, mỗi lượt mang cờ `synthesized` kèm chiều đối chiếu và mã script đã sinh ra nó; `data/raw/` không bị sửa. Cách khác là coi ba chiều này là hỏng và loại khỏi tìm đường, nhưng khi đó thuật toán đúng sẽ không bao giờ trả được phương án đi qua ba chiều đó cho người dùng — trong khi mã trạm và toạ độ của trạm thiếu đều đã có thật trong dữ liệu gốc.

## Consequences

Báo cáo dữ liệu phải đếm và nêu tên từng lượt trạm suy ra, app phải gắn nhãn khi hiển thị, và trạm suy ra không có đoạn hình dạng nên đoạn nối quanh nó vẽ bằng nét minh hoạ.
