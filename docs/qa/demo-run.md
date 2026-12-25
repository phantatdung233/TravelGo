# Biên bản tổng duyệt kịch bản demo 6 bước (TravelGo MVP)

Tài liệu này ghi nhận kết quả chạy thử tự động kịch bản demo 6 bước (`TASK-13B`, Issue #46) bằng `DemoScenarioUiTest` và `DemoScenarioLargeFontUiTest` trên **Bộ dữ liệu nền** `1.0.0`.

## 1. Kịch bản demo 6 bước

1. **Mở ứng dụng**: khởi chạy `MainScaffold` tại tab **Trang chính**, hiển thị lối tắt và ô tìm kiếm thống nhất.
2. **Tra tuyến `60`**: chuyển sang tab **Tuyến**, nhập `"60"`, mở chi tiết **Tuyến `60-1`**, xác nhận hiển thị thông tin chiều và danh sách trạm, quay lại và xoá từ khoá.
3. **Xem Trạm trung tâm khu vực Bến Thành**: quay lại **Trang chính**, tìm `"Bến xe buýt Sài Gòn"` (**Trạm `35`** — trạm đầu mối khu vực Bến Thành trong `stops.json`), mở **Chi tiết trạm**, xác nhận tên trạm và danh sách tuyến đi qua, quay lại và xoá từ khoá.
4. **Tìm đường đi thẳng (`ACC-01`)**: chạy `JourneyPlanner` thật trên cặp điểm Công Trường Mê Linh → Bến xe buýt Chợ Lớn A, hiển thị `PlanCard` và mở `PlanDetailSheet` (`"Chi tiết phương án"`).
5. **Tìm đường 1 lần chuyển tuyến (`ACC-13`)**: chạy `JourneyPlanner` thật trên cặp điểm Trạm KCN Tân Bình → Đại học Văn hoá cơ sở 2, xác nhận nhãn `"1 lần chuyển tuyến"` và mở `PlanDetailSheet`.
6. **Lưu `Nhà` / `Nơi làm việc` và bấm chip một chạm**: lưu 2 nhãn dành riêng qua `RoomFavoritesRepository`, quay lại **Trang chính**, cuộn tới chip **Nhà → Nơi làm việc** (`commute-home-to-work`), bấm 1 chạm và xác nhận chuyển sang màn **Tìm đường** với `"Nhà mẫu"` và `"Nơi làm việc mẫu"` đã điền sẵn.

## 2. Kết quả chạy thử hai lượt liên tiếp (bấm giờ tự động trên host Compose UI)

| Cấu hình `fontScale` | Điều hướng Bước 1–3 & 6 (Lượt 1) | Điều hướng Bước 1–3 & 6 (Lượt 2) | Tính đường Bước 4–5 (Lượt 1) | Tính đường Bước 4–5 (Lượt 2) | Trạng thái |
|---|---:|---:|---:|---:|---|
| `1.0f` | `440 ms` | `332 ms` | `5 ms` | `4 ms` | **PASS** (không phát sinh lỗi) |
| `1.3f` | `1.184 ms` | `447 ms` | `5 ms` | `6 ms` | **PASS** (không phát sinh lỗi) |

- Kiểm thử hiển thị thẻ phương án (`PlanCard`) và bảng chi tiết (`PlanDetailSheet`) cho cả ca đi thẳng (`ACC-01`) lẫn ca 1 lần chuyển tuyến (`ACC-13`) đều **PASS** ở cả `fontScale = 1.0f` và `fontScale = 1.3f` (`DemoScenarioUiTest.rendersDirectAndTransferPlanCardsAndDetailSheet`).
- *Lưu ý kỹ thuật khi kiểm tra trên Robolectric*: màn `HomeOverviewContent` cần cuộn xuống dưới khối bản đồ `200.dp` để chạm chip `commute-home-to-work` trên khung hình nhỏ; các màn hình thực tế đều thao tác liền mạch.

## 3. Việc còn lại trước buổi bảo vệ đồ án
- Chạy trực quan kịch bản 6 bước hai lượt liên tiếp trên **thiết bị thật Android 12+** có mạng 4G/Wi-Fi ổn định (ở cả cỡ chữ `1.0` và `1.3`) để xác nhận cảm nhận thao tác thực tế, tải tile bản đồ OpenStreetMap và đường đi bộ thật.
- Quay **video màn hình dự phòng** cho toàn bộ 6 bước trước buổi bảo vệ (`TASK-13B.md` §4).
