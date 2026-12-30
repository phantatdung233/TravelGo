# [Đã thay thế] Bổ sung trạm thiếu từ chiều ngược, có cờ suy ra

> **Trạng thái**: Đã thay thế bởi chính sách lọc nghiêm ngặt dữ liệu nền (cập nhật `ADR-0004`). Thay vì bổ sung trạm suy ra và vẽ nét minh hoạ cho 3 tuyến có khoảng trống `StationOrder` (`08`, `36`, `90`), quy trình nạp dữ liệu nền (`backend/src/seed/seedBaseline.ts`) loại bỏ hoàn toàn các tuyến bị đứt thứ tự trạm hoặc thiếu đoạn hình dạng, đồng thời gỡ bỏ toàn bộ cờ `synthesized` và nhánh đoạn minh hoạ trong ứng dụng.

Ba chiều trong dữ liệu gốc bị thiếu một trạm so với chiều ngược của cùng tuyến: R8/chiều 0, R57/chiều 0 và R130/chiều 1. Trước đây bản chuẩn hoá bổ sung ba lượt trạm suy ra và gắn nhãn `* Bổ sung từ chiều ngược`; nay cả ba tuyến này đều được lọc bỏ cùng các tuyến đặc biệt/thiếu dữ liệu khác để đảm bảo 100% tuyến trong ứng dụng có đủ dữ liệu chuẩn.

## Consequences

Không còn lượt trạm suy ra hay đoạn minh hoạ trong bộ dữ liệu nền (`118` tuyến, `236` chiều, `4.279` trạm, `9.888` lượt trạm) và trong mã nguồn Android; bộ tệp nguồn gốc `.xyz` được lưu tại `backend/seed/raw/`.
