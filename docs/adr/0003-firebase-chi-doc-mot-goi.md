# Firebase chỉ đọc, dữ liệu phát theo một gói phiên bản

Dữ liệu tuyến/trạm được nhúng sẵn trong app; bản cập nhật do nhóm phát hành dưới dạng một gói nén (zip) kèm manifest gồm số phiên bản, mã băm và kích thước, đặt trên Firebase Storage. Firestore chỉ giữ một tài liệu "latest" trỏ tới gói đó, quy tắc bảo mật chỉ cho đọc. Cách chia mỗi tuyến một tài liệu đã bị loại vì số lượt đọc tăng theo số tuyến và không kiểm tra được tính toàn vẹn của cả bộ dữ liệu. App chỉ thay dữ liệu sau khi tải xong, kiểm mã băm và đọc được; lỗi ở bất kỳ bước nào thì giữ bản đang dùng.
