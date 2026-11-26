# Lượt trạm suy ra

Ba gap số thứ tự trong bộ dữ liệu nền đã được điều tra và kết luận là **thiếu trạm thật** trong dữ liệu gốc, không phải lỗi đánh số. Theo ADR-0007, bản chuẩn hoá bổ sung ba lượt trạm dưới đây, mỗi lượt mang cờ `synthesized=true`. `data/raw/` **không bị sửa**.

Bằng chứng dùng để chọn trạm bổ sung: đối chiếu chiều ngược của cùng tuyến, độ dài đoạn hình dạng bị cắt bất thường (marker "truncated segment"), và khoảng cách tới dây cung giữa hai trạm kề gap. Danh sách này **chốt sẵn**, không do thuật toán tự chọn, để kết quả tái lập được.

| Tuyến / chiều | Ô trống | Trạm trước | Trạm sau | Lượt trạm suy ra | Mã trạm | Toạ độ | Chiều đối chiếu | Bằng chứng |
|---|---|---|---|---|---|---|---|---|
| R8 / chiều 0 | `StationOrder = 13` | 12 · Ngã ba Chương Dương (405) | 14 · Trạm Cầu ngang (575) | **Chợ Thủ Đức** | 535 | 10.850158, 106.754372 | R8 / chiều 1, ô 56 | Đoạn của trạm sau chỉ dài 464 m trên dây cung 1016 m, có nhánh cụt 221 m. Trạm 535 chỉ có ở chiều 1, cách trạm gần nhất của chiều 0 tới 448 m. Chiều 0 vốn đã ít hơn chiều 1 năm trạm khác. |
| R57 / chiều 0 | `StationOrder = 37` | 36 · Chợ Tân Định (234) | 38 · Điện Biên Phủ (2565) | **Công viên Lê Văn Tám** | 43 | 10.787427, 106.692599 | R57 / chiều 1, ô 13 | Đánh số chiều 0 chiếm 52 ô (0..51) cho 51 trạm; chiều 1 có 51 trạm. Trạm 43 nằm trên dây cung của gap, không có trạm đối ứng ở chiều 0. Đoạn của trạm sau bị cắt (242 m trên dây cung 561 m). |
| R130 / chiều 1 | `StationOrder = 12` | 11 · Cây xăng Đức Thanh (3673) | 13 · Ngã 3 Phan Đức (6930) | **Ngã Tư 30/4** | 3678 | 10.395621, 106.919551 | R130 / chiều 0, ô 13 | Chiều 0 đánh số liền 1..24 và có trạm 3678 nằm trong đúng khoảng gap (17 m khỏi dây cung). Các cặp trạm đối ứng giữa hai chiều khớp nhau ở tất cả vị trí còn lại. |

## Ghi chú triển khai

- Ba lượt trạm suy ra **không có đoạn hình dạng**. Hai đoạn kề chúng (trước → suy ra, suy ra → sau) vẽ bằng đoạn minh hoạ nét đứt xám, và thời gian chạy trên hai đoạn đó tính bằng khoảng cách chim bay nhân hệ số cấu hình, có đánh dấu "ước tính".
- App gắn nhãn "* Bổ sung từ chiều ngược" ở chi tiết tuyến khi có ít nhất một lượt trạm suy ra.
- Ba chiều có gap **được đưa vào tìm đường** sau khi bổ sung (quyết định vòng 2, Q39).
- Ứng viên bổ sung đã chốt sẵn, không do thuật toán tự chọn (Q37, Q64): R8/0 ← Chợ Thủ Đức (535), R57/0 ← Công viên Lê Văn Tám (43), R130/1 ← Ngã Tư 30/4 (3678).
- Tổng số lượt trạm sau chuẩn hoá: 10.459 + 3 = **10.462**; trong đó 3 là suy ra.
