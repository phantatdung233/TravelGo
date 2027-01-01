# [Đã thay thế] Firebase chỉ đọc, dữ liệu phát theo một gói phiên bản

> **Trạng thái**: Đã thay thế ngày 31/12/2026 (Spec #81) bởi kiến trúc **Backend SQLite/Turso CMS + Đồng bộ Snapshot HTTP** với lớp lưu trữ trừu tượng `ReleaseStorage` và cơ chế rollback theo SemVer tăng tiến (xem [docs/backend-admin.md](../backend-admin.md) và [docs/production-deploy.md](../production-deploy.md)). Toàn bộ tệp JSON nhúng sẵn trong APK (`assets/baseline/`) và phụ thuộc Firebase (`google-services.json`, Firestore, Firebase Storage) đã được gỡ bỏ để tránh yêu cầu gói trả phí Firebase Blaze và cho phép quản trị quan hệ trực quan qua Web Admin.
>
> **Nguyên lý cốt lõi vẫn được giữ nguyên**: dữ liệu phát hành cho ứng dụng Android vẫn là **một gói nén `.zip` bất biến** kèm `manifest.json`, mã băm `SHA-256` ở cả cấp gói lẫn từng tệp JSON (`stops.json`, `directions.json`, `routes.json`), và kiểm tra toàn vẹn trước khi kích hoạt bản mới (lỗi ở bất kỳ bước nào đều giữ nguyên bản đang dùng).

## Bối cảnh & quyết định lịch sử (MVP)

Ở giai đoạn MVP ban đầu, dữ liệu tuyến/trạm được nhúng sẵn trong app; bản cập nhật do nhóm phát hành dưới dạng một gói nén (zip) kèm manifest gồm số phiên bản, mã băm và kích thước, đặt trên Firebase Storage. Firestore chỉ giữ một tài liệu "latest" trỏ tới gói đó, quy tắc bảo mật chỉ cho đọc. Cách chia mỗi tuyến một tài liệu đã bị loại vì số lượt đọc tăng theo số tuyến và không kiểm tra được tính toàn vẹn của cả bộ dữ liệu. App chỉ thay dữ liệu sau khi tải xong, kiểm mã băm và đọc được; lỗi ở bất kỳ bước nào thì giữ bản đang dùng.

## Hệ quả hiện tại

- Backend Node.js/TypeScript (`backend/`) dùng `@libsql/client` kết nối **SQLite cục bộ** cho dev/test và **Turso Cloud** trên production, phục vụ công khai `GET /api/releases/latest` và `GET /api/releases/:version/package.zip` (kèm `ETag` và `Cache-Control: immutable`).
- Lớp lưu trữ `ReleaseStorage` được khởi tạo tập trung qua `createReleaseStorage(config)` (`backend/src/storage/createReleaseStorage.ts`): dùng `LocalDiskReleaseStorage` cho môi trường cục bộ và tự động chuyển sang **`GitHubReleaseStorage` + nhánh `gh-pages`** trên production (đăng gói `.zip` dưới tag `dataset-v*` và xuất bản `api/releases/latest` tĩnh tại `data.<domain>` cho 0 ms cold-start); đồng thời vẫn dễ dàng hoán đổi sang S3/R2 bằng một adapter mới.
- Khi rollback về một bản cũ, Backend phát hành một phiên bản SemVer tăng tiến mới mang nguyên nội dung `stops.json`, `directions.json`, `routes.json` của bản cũ (ghi nhận `rollbackFromVersion`), giúp mọi máy Android tự động cập nhật lùi an toàn mà không cần cơ chế cho phép hạ phiên bản.
- Ứng dụng Android tải gói qua `HttpDataUpdateRemoteSource` (OkHttp), đồng bộ lần đầu trên `InitialSyncScreen`, sau đó lưu cache cục bộ và chạy hoàn toàn ngoại tuyến.
