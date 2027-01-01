# Tìm đường bằng Dijkstra có trạng thái (Lazy A* kiểm chứng lạc quan) trên đồ thị trạm–chiều tuyến

TravelGo tính phương án xe buýt trên máy bằng Dijkstra có trạng thái trên đồ thị trạm–chiều tuyến (`JourneyPlanner`): mỗi trạng thái gồm `(chiều tuyến, vị trí lượt trạm, số lần chuyển đã dùng)`, cạnh gồm đi bộ tới trạm, lên tuyến, chạy theo đúng thứ tự trạm của chiều, chuyển tuyến (cùng trạm hoặc đi bộ giữa hai trạm trong ngưỡng `200 m`) và đi bộ tới đích (ngưỡng `800 m`).

Để giữ tốc độ phản hồi nhanh mà không gọi thừa dịch vụ định tuyến đi bộ, `JourneyPlanner` dùng chiến lược **Lazy A* / kiểm chứng lạc quan**: `runOptimisticDijkstra` định giá tạm các đoạn đi bộ chưa có trong cache bằng khoảng cách chim bay lạc quan, sau đó dùng `LazyWalkSession` kiểm chứng song song các cặp đi bộ thực tế của những phương án dẫn đầu theo từng lô (tối đa `MAX_WALK_BATCH_SIZE = 8` cặp/vòng, tối đa `MAX_VERIFICATION_ROUNDS = 6` vòng) cho tới khi top `maxPlans` (3 phương án) đều đã được xác minh đầy đủ bằng đường đi bộ thực tế.

Tầng domain hỗ trợ tham số `maxTransfers` linh hoạt (`0..2`, tức tối đa 2 lần chuyển tuyến); trên giao diện Android hiện tại, người dùng chọn **Số tuyến tối đa** qua `MaxRoutesSelector` trong khoảng `1..2` tuyến (`MIN_MAX_ROUTES = 1`, `MAX_MAX_ROUTES = 2`, tương ứng `0..1` lần chuyển tuyến). Đã cân nhắc brute-force ghép trạm trước/sau với mọi cặp tuyến: đơn giản hơn nhưng phình nhanh khi thêm cạnh đi bộ và khó chứng minh đúng chiều; brute-force chỉ còn dùng làm oracle độc lập cho bộ **22 ca nghiệm thu** (20 ca chính thức + 2 ca biên tại `docs/qa/acceptance-cases.md`).

## Consequences

Thời gian ước tính, số lần chuyển tuyến và quãng đường đi bộ là chi phí của cùng một lần chạy. Giao diện Android hiện xếp hạng cố định các phương án theo `RankingMode.FEWEST_TRANSFERS` (ưu tiên ít lần chuyển, sau đó tổng thời gian ước tính nhỏ nhất, rồi tổng quãng đường đi bộ ngắn nhất) thông qua hàm `rankedBy` ở tầng domain.
