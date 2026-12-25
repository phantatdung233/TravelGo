# Báo cáo kiểm định dữ liệu nền TravelGo

129 tuyến · 256 chiều · 4.343 trạm · 10.462 lượt trạm.

**Phạm vi dữ liệu nền:** Bộ dữ liệu nền cố định (129 tuyến: 124 Tuyến phổ thông và 5 Tuyến đặc biệt), không theo dõi xe thời gian thực; mọi thời lượng di chuyển và thời gian chờ đều là ước tính.

- R8 chiều 0 bổ sung trạm 535 Chợ Thủ Đức ở ô 13, đối chiếu chiều 1 ô 56.
- R57 chiều 0 bổ sung trạm 43 Công viên Lê Văn Tám ở ô 37, đối chiếu chiều 1 ô 13.
- R130 chiều 1 bổ sung trạm 3678 Ngã Tư 30/4 ở ô 12, đối chiếu chiều 0 ô 13.
- 3 tuyến thiếu giãn cách: 62-4, DL02, Water Bus 01 (dùng thời gian chờ mặc định khi tìm đường cho tuyến phổ thông `62-4`).

Bỏ StationCode vì toàn bộ rỗng. Bỏ StationType vì chưa rõ ý nghĩa và có 445 giá trị null.
Số địa chỉ rỗng trong snapshot: 0 (ticket dự kiến 9). Địa chỉ lấy nguyên văn từ nguồn.
Giữ các lượt liên tiếp có cùng tọa độ. Ngày thu thập nguồn chưa được xác minh.
Hai đoạn kề mỗi lượt suy ra được để rỗng theo ADR-0007. Các đoạn khác lệch đầu đoạn quá 150 m được giữ nguyên và ghi cảnh báo.

| RouteNo | RouteId | Nhóm | Chiều và đầu cuối | Giá vé (VNĐ) | Giãn cách (phút) | Giờ hoạt động | Độ phủ hình dạng theo chiều | Cảnh báo |
|---|---:|---|---|---|---|---|---|---|
| 01 | 1 | Phổ thông | R1:0 Bến xe Chợ Lớn → Công Trường Mê Linh<br>R1:1 Công Trường Mê Linh → Bến xe Chợ Lớn | 5000 | [18, 26] | 05:00–20:30 | R1:0 33/33 (100.0%)<br>R1:1 28/28 (100.0%) | — |
| 03 | 3 | Phổ thông | R3:0 THẠNH LỘC → Bến xe buýt Sài Gòn<br>R3:1 Bến xe buýt Sài Gòn → THẠNH LỘC | 6000 | [6, 12] | 04:55–20:45 | R3:0 55/55 (100.0%)<br>R3:1 52/52 (100.0%) | — |
| 04 | 4 | Phổ thông | R4:0 Bến xe An Sương → Bến xe buýt Sài Gòn<br>R4:1 Bến xe buýt Sài Gòn → Bến xe An Sương | 6000 | [13, 18] | 05:30–20:30 | R4:0 38/38 (100.0%)<br>R4:1 46/46 (100.0%) | — |
| 05 | 5 | Phổ thông | R5:0 Bến xe Biên Hòa → Bến xe Chợ Lớn<br>R5:1 Bến xe Chợ Lớn → Bến xe Biên Hòa | 10000 | [40, 60] | 05:00–17:50 | R5:0 68/68 (100.0%)<br>R5:1 58/58 (100.0%) | — |
| 06 | 6 | Phổ thông | R6:0 Đại học Nông Lâm → Bến xe Chợ Lớn<br>R6:1 Bến xe Chợ Lớn → Đại học Nông Lâm | 7000 | [13, 20] | 04:55–20:30 | R6:0 60/60 (100.0%)<br>R6:1 50/50 (100.0%) | — |
| 07 | 7 | Phổ thông | R7:0 BÃI HẬU CẦN SỐ 1 → Bến xe Chợ Lớn<br>R7:1 Bến xe Chợ Lớn → BÃI HẬU CẦN SỐ 1 | 6000 | [12, 18] | 05:00–19:30 | R7:0 49/49 (100.0%)<br>R7:1 44/44 (100.0%) | — |
| 08 | 8 | Phổ thông | R8:0 Đại học Quốc gia → Bến xe buýt Quận 8<br>R8:1 Bến xe buýt Quận 8 → Đại học Quốc gia | 7000 | [6, 10] | 04:40–20:30 | R8:0 65/67 (97.0%)<br>R8:1 71/71 (100.0%) | — |
| 09 | 9 | Phổ thông | R9:0 Hưng Long → Bến xe Chợ Lớn<br>R9:1 Bến xe Chợ Lớn → Hưng Long | 7000 | [8, 25] | 05:25–19:10 | R9:0 58/58 (100.0%)<br>R9:1 59/59 (100.0%) | R9:0 ô 26: lệch 286 m<br>R9:0 ô 30: lệch 487 m<br>R9:0 ô 37: lệch 176 m<br>R9:1 ô 35: lệch 251 m |
| 10 | 10 | Phổ thông | R10:0 Bến xe Miền Tây → Đại học Quốc gia<br>R10:1 Đại học Quốc gia → Bến xe Miền Tây | 7000 | [15, 25] | 05:00–18:45 | R10:0 14/14 (100.0%)<br>R10:1 16/16 (100.0%) | R10:0 ô 1: lệch 183 m |
| 100 | 11 | Phổ thông | R11:0 Cầu Tân Thái → Bến xe Củ Chi<br>R11:1 Bến xe Củ Chi → Cầu Tân Thái | 6000 | [10, 21] | 05:15–19:10 | R11:0 28/28 (100.0%)<br>R11:1 29/29 (100.0%) | — |
| 101 | 12 | Phổ thông | R12:0 Tân Nhựt → Bến xe buýt Chợ Lớn - B<br>R12:1 Bến xe buýt Chợ Lớn - B → Tân Nhựt | 6000 | [12, 15] | 05:30–18:30 | R12:0 35/35 (100.0%)<br>R12:1 34/34 (100.0%) | — |
| 102 | 13 | Phổ thông | R13:0 Bến xe Miền Tây → Bến xe buýt Sài Gòn<br>R13:1 Bến xe buýt Sài Gòn → Bến xe Miền Tây | 7000 | [15, 20] | 05:00–19:00 | R13:0 58/58 (100.0%)<br>R13:1 59/59 (100.0%) | — |
| 103 | 14 | Phổ thông | R14:0 Bến xe Ngã tư Ga → Bến xe buýt Chợ Lớn - A<br>R14:1 Bến xe buýt Chợ Lớn - A → Bến xe Ngã tư Ga | 6000 | [10, 18] | 05:00–19:00 | R14:0 61/61 (100.0%)<br>R14:1 59/59 (100.0%) | — |
| 104 | 15 | Phổ thông | R15:0 Đại học Nông Lâm → Bến xe An Sương<br>R15:1 Bến xe An Sương → Đại học Nông Lâm | 7000 | [6, 12] | 04:40–20:00 | R15:0 60/60 (100.0%)<br>R15:1 62/62 (100.0%) | — |
| 107 | 16 | Phổ thông | R16:0 Bố Heo → Bến xe Củ Chi<br>R16:1 Bến xe Củ Chi → Bố Heo | 6000 | [20, 30] | 06:00–19:00 | R16:0 25/25 (100.0%)<br>R16:1 25/25 (100.0%) | — |
| 110 | 18 | Phổ thông | R18:0 Bến Đò Ấp 3 → Cầu Kênh Lộ<br>R18:1 Cầu Kênh Lộ → Bến Đò Ấp 3 | 7000 | [12, 15] | 04:50–19:45 | R18:0 50/50 (100.0%)<br>R18:1 49/49 (100.0%) | — |
| 122 | 20 | Phổ thông | R20:0 Bến xe buýt Tân Quy → Bến xe An Sương<br>R20:1 Bến xe An Sương → Bến xe buýt Tân Quy | 6000 | [7, 12] | 05:00–19:30 | R20:0 39/39 (100.0%)<br>R20:1 41/41 (100.0%) | — |
| 123 | 21 | Phổ thông | R21:0 Hồ Huấn Nghiệp → Trường Nam Sài Gòn<br>R21:1 Trường Nam Sài Gòn → Hồ Huấn Nghiệp | 15000 | [30, 90] | 07:00–19:30 | R21:0 15/15 (100.0%)<br>R21:1 14/14 (100.0%) | — |
| 124 | 22 | Phổ thông | R22:0 Hồ Huấn Nghiệp → Mỹ Thái 2<br>R22:1 Mỹ Thái 2 → Hồ Huấn Nghiệp | 15000 | [75, 75] | 07:00–20:30 | R22:0 18/18 (100.0%)<br>R22:1 21/21 (100.0%) | — |
| 126 | 23 | Phổ thông | R23:0 Bến xe Bình Mỹ → Bến xe Củ Chi<br>R23:1 Bến xe Củ Chi → Bến xe Bình Mỹ | 6000 | [10, 15] | 05:00–18:50 | R23:0 38/38 (100.0%)<br>R23:1 38/38 (100.0%) | R23:0 ô 1: lệch 188 m |
| 13 | 24 | Phổ thông | R24:0 Bến xe Củ Chi → Bến xe buýt Sài Gòn<br>R24:1 Bến xe buýt Sài Gòn → Bến xe Củ Chi | 15000 | [25, 30] | 04:30–20:00 | R24:0 26/26 (100.0%)<br>R24:1 26/26 (100.0%) | — |
| 139 | 25 | Phổ thông | R25:0 Phú Xuân → Bến xe Miền Tây<br>R25:1 Bến xe Miền Tây → Phú Xuân | 6000 | [10, 20] | 04:45–19:00 | R25:0 60/60 (100.0%)<br>R25:1 56/56 (100.0%) | — |
| 14 | 26 | Phổ thông | R26:0 Bến xe Miền Tây → Bến xe Miền Đông<br>R26:1 Bến xe Miền Đông → Bến xe Miền Tây | 6000 | [8, 12] | 04:00–20:00 | R26:0 41/41 (100.0%)<br>R26:1 48/48 (100.0%) | — |
| 140 | 27 | Phổ thông | R27:0 Ba Tơ → Bến xe buýt Sài Gòn<br>R27:1 Bến xe buýt Sài Gòn → Ba Tơ | 6000 | [20, 30] | 05:00–19:00 | R27:0 43/43 (100.0%)<br>R27:1 45/45 (100.0%) | — |
| 141 | 28 | Phổ thông | R28:0 Bến xe buýt Khu chế xuất Linh Trung 2 → KDL BCR<br>R28:1 KDL BCR → Bến xe buýt Khu chế xuất Linh Trung 2 | 6000 | [7, 11] | 05:00–19:15 | R28:0 45/45 (100.0%)<br>R28:1 45/45 (100.0%) | — |
| 145 | 30 | Phổ thông | R30:0 Bến xe buýt Hiệp Thành → Bến xe buýt Chợ Lớn - B<br>R30:1 Bến xe buýt Chợ Lớn - B → Bến xe buýt Hiệp Thành | 6000 | [17, 20] | 05:00–19:30 | R30:0 61/61 (100.0%)<br>R30:1 57/57 (100.0%) | — |
| 146 | 31 | Phổ thông | R31:0 Bến xe buýt Hiệp Thành → Bến xe Miền Đông<br>R31:1 Bến xe Miền Đông → Bến xe buýt Hiệp Thành | 6000 | [12, 16] | 05:00–19:00 | R31:0 45/45 (100.0%)<br>R31:1 43/43 (100.0%) | — |
| 148 | 32 | Phổ thông | R32:0 BÃI HẬU CẦN SỐ 1 → Bến xe Miền Tây<br>R32:1 Bến xe Miền Tây → BÃI HẬU CẦN SỐ 1 | 6000 | [12, 18] | 04:45–19:30 | R32:0 47/47 (100.0%)<br>R32:1 40/40 (100.0%) | — |
| 15 | 34 | Phổ thông | R34:0 Bến xe buýt Đầm Sen → Đường 44<br>R34:1 Đường 44 → Bến xe buýt Đầm Sen | 6000 | [16, 20] | 05:00–19:00 | R34:0 37/37 (100.0%)<br>R34:1 35/35 (100.0%) | — |
| 150 | 35 | Phổ thông | R35:0 Tân Vạn → Bến xe Chợ Lớn<br>R35:1 Bến xe Chợ Lớn → Tân Vạn | 7000 | [5, 12] | 04:30–21:00 | R35:0 52/52 (100.0%)<br>R35:1 53/53 (100.0%) | — |
| 151 | 36 | Phổ thông | R36:0 Bến xe An Sương → Bến xe Miền Tây<br>R36:1 Bến xe Miền Tây → Bến xe An Sương | 6000 | [7, 15] | 04:00–20:00 | R36:0 32/32 (100.0%)<br>R36:1 36/36 (100.0%) | — |
| 152 | 37 | Phổ thông | R37:0 Sân bay Tân Sơn Nhất → Khu dân cư Trung Sơn<br>R37:1 Khu dân cư Trung Sơn → Sân bay Tân Sơn Nhất | 5000 | [12, 30] | 05:15–18:45 | R37:0 34/34 (100.0%)<br>R37:1 38/38 (100.0%) | — |
| 16 | 38 | Phổ thông | R38:0 Bến xe buýt Tân Phú → Bến xe buýt Chợ Lớn - A<br>R38:1 Bến xe buýt Chợ Lớn - A → Bến xe buýt Tân Phú | 6000 | [20, 30] | 05:30–18:40 | R38:0 42/42 (100.0%)<br>R38:1 40/40 (100.0%) | — |
| 18 | 40 | Phổ thông | R40:0 Bến xe buýt Hiệp Thành → Bến xe buýt Sài Gòn<br>R40:1 Bến xe buýt Sài Gòn → Bến xe buýt Hiệp Thành | 6000 | [8, 15] | 05:00–20:30 | R40:0 64/64 (100.0%)<br>R40:1 64/64 (100.0%) | — |
| 19 | 41 | Phổ thông | R41:0 Đại học Quốc gia → Bến xe buýt Sài Gòn<br>R41:1 Bến xe buýt Sài Gòn → Đại học Quốc gia | 7000 | [8, 12] | 05:00–20:15 | R41:0 59/59 (100.0%)<br>R41:1 57/57 (100.0%) | — |
| 20 | 42 | Phổ thông | R42:0 Bến xe buýt Bình Khánh → Bến xe buýt Sài Gòn<br>R42:1 Bến xe buýt Sài Gòn → Bến xe buýt Bình Khánh | 6000 | [6, 10] | 04:20–21:00 | R42:0 44/44 (100.0%)<br>R42:1 48/48 (100.0%) | — |
| 22 | 43 | Phổ thông | R43:0 KCN LÊ MINH XUÂN → Bến xe buýt Quận 8<br>R43:1 Bến xe buýt Quận 8 → KCN LÊ MINH XUÂN | 6000 | [12, 26] | 05:00–19:00 | R43:0 46/46 (100.0%)<br>R43:1 46/46 (100.0%) | — |
| 23 | 44 | Phổ thông | R44:0 Bến xe buýt Cầu Lớn → Bến xe Chợ Lớn<br>R44:1 Bến xe buýt Chợ Lớn - B → Bến xe buýt Cầu Lớn | 6000 | [12, 15] | 05:00–19:30 | R44:0 59/59 (100.0%)<br>R44:1 56/56 (100.0%) | — |
| 24 | 45 | Phổ thông | R45:0 Bãi xe buýt 19/5 → Bến xe Miền Đông<br>R45:1 Bến xe Miền Đông → Bãi xe buýt 19/5 | 7000 | [6, 15] | 04:00–20:30 | R45:0 62/62 (100.0%)<br>R45:1 67/67 (100.0%) | — |
| 25 | 46 | Phổ thông | R46:0 KDC VĨNH LỘC A → Bến xe buýt Quận 8<br>R46:1 Bến xe buýt Quận 8 → KDC VĨNH LỘC A | 6000 | [13, 20] | 05:00–19:00 | R46:0 44/44 (100.0%)<br>R46:1 45/45 (100.0%) | — |
| 27 | 48 | Phổ thông | R48:0 Bến xe An Sương → Bến xe buýt Sài Gòn<br>R48:1 Bến xe buýt Sài Gòn → Bến xe An Sương | 6000 | [10, 15] | 05:00–20:00 | R48:0 38/38 (100.0%)<br>R48:1 41/41 (100.0%) | — |
| 28 | 49 | Phổ thông | R49:0 Xuân Thới Thượng → Bến xe buýt Sài Gòn<br>R49:1 Bến xe buýt Sài Gòn → Xuân Thới Thượng | 7000 | [10, 20] | 05:00–19:00 | R49:0 62/62 (100.0%)<br>R49:1 64/64 (100.0%) | — |
| 29 | 50 | Phổ thông | R50:0 Chợ nông sản Thủ Đức → Cát Lái<br>R50:1 Cát Lái → Chợ nông sản Thủ Đức | 6000 | [8, 15] | 05:00–19:15 | R50:0 48/48 (100.0%)<br>R50:1 42/42 (100.0%) | — |
| 30 | 51 | Phổ thông | R51:0 Đường nội bộ Đại học Quốc gia → Cư xá Nhiêu Lộc<br>R51:1 Cư xá Nhiêu Lộc → Đường nội bộ Đại học Quốc gia | 7000 | [12, 20] | 05:00–19:00 | R51:0 64/64 (100.0%)<br>R51:1 63/63 (100.0%) | R51:0 ô 1: lệch 291 m<br>R51:0 ô 37: lệch 415 m |
| 31 | 52 | Phổ thông | R52:0 Công viên Đặng Thùy Trâm → Đại học Tôn Đức Thắng<br>R52:1 Đại học Tôn Đức Thắng → Công viên Đặng Thùy Trâm | 6000 | [12, 18] | 05:00–19:00 | R52:0 52/52 (100.0%)<br>R52:1 56/56 (100.0%) | — |
| 32 | 53 | Phổ thông | R53:0 Bến xe Ngã tư Ga → Bến xe Miền Tây<br>R53:1 Bến xe Miền Tây → Bến xe Ngã tư Ga | 7000 | [8, 15] | 04:00–19:30 | R53:0 73/73 (100.0%)<br>R53:1 70/70 (100.0%) | — |
| 33 | 54 | Phổ thông | R54:0 Bến Xe Buýt ÐH Quốc Gia → Bến xe An Sương<br>R54:1 Bến xe An Sương → Vành đại ĐHQG TPHCM | 7000 | [6, 10] | 04:30–21:00 | R54:0 52/52 (100.0%)<br>R54:1 46/46 (100.0%) | R54:0 ô 13: lệch 296 m |
| 34 | 55 | Phổ thông | R55:0 Bến xe buýt Quận 8 → Bến xe buýt Sài Gòn<br>R55:1 Bến xe buýt Sài Gòn → Bến xe buýt Quận 8 | 6000 | [12, 15] | 05:30–19:00 | R55:0 48/48 (100.0%)<br>R55:1 48/48 (100.0%) | — |
| 36 | 57 | Phổ thông | R57:0 Bến xe buýt Thới An → Bến xe buýt Sài Gòn<br>R57:1 Bến xe buýt Sài Gòn → Bến xe buýt Thới An | 6000 | [10, 15] | 05:00–20:00 | R57:0 49/51 (96.1%)<br>R57:1 50/50 (100.0%) | — |
| 38 | 59 | Phổ thông | R59:0 Bến xe buýt Đầm Sen → Đầu bến Tân Quy<br>R59:1 Đầu bến Tân Quy → Bến xe buýt Đầm Sen | 6000 | [12, 17] | 05:15–19:00 | R59:0 45/45 (100.0%)<br>R59:1 43/43 (100.0%) | — |
| 39 | 60 | Phổ thông | R60:0 Bến xe Miền Tây → Bến xe buýt Sài Gòn<br>R60:1 Bến xe buýt Sài Gòn → Bến xe Miền Tây | 6000 | [12, 18] | 05:30–19:30 | R60:0 30/30 (100.0%)<br>R60:1 33/33 (100.0%) | — |
| 41 | 62 | Phổ thông | R62:0 Bến xe An Sương → Bến xe Miền Tây<br>R62:1 Bến xe Miền Tây → Bến xe An Sương | 6000 | [12, 15] | 05:00–19:00 | R62:0 52/52 (100.0%)<br>R62:1 53/53 (100.0%) | — |
| 43 | 64 | Phổ thông | R64:0 Cát Lái → Bến xe Miền Đông<br>R64:1 Bến xe Miền Đông → Cát Lái | 6000 | [20, 25] | 05:00–19:00 | R64:0 30/30 (100.0%)<br>R64:1 31/31 (100.0%) | — |
| 44 | 65 | Phổ thông | R65:0 Bến đò Bình Quới → Bến xe buýt Kho Muối<br>R65:1 Bến xe buýt Kho Muối → Bến đò Bình Quới | 6000 | [15, 20] | 05:15–19:30 | R65:0 47/47 (100.0%)<br>R65:1 41/41 (100.0%) | — |
| 45 | 66 | Phổ thông | R66:0 Bến xe Miền Đông → Đại học Kinh Tế TP.HCM (Cơ sở Nguyễn Văn Linh)<br>R66:1 Đại học Kinh Tế TP.HCM (Cơ sở Nguyễn Văn Linh) → Bến xe Miền Đông | 6000 | [12, 18] | 04:45–20:00 | R66:0 57/57 (100.0%)<br>R66:1 56/56 (100.0%) | — |
| 46 | 67 | Phổ thông | R67:0 Mễ Cốc → Bến xe buýt Kho Muối<br>R67:1 Bến xe buýt Kho Muối → Mễ Cốc | 6000 | [12, 15] | 05:00–18:45 | R67:0 41/41 (100.0%)<br>R67:1 31/31 (100.0%) | — |
| 47 | 68 | Phổ thông | R68:0 Hưng Long → Bến xe Chợ Lớn<br>R68:1 Bến xe Chợ Lớn → Hưng Long | 6000 | [10, 18] | 05:10–18:50 | R68:0 37/37 (100.0%)<br>R68:1 36/36 (100.0%) | — |
| 48 | 69 | Phổ thông | R69:0 Bến xe buýt Hiệp Thành → Bến xe buýt Tân Phú<br>R69:1 Bến xe buýt Tân Phú → Bến xe buýt Hiệp Thành | 6000 | [13, 20] | 05:00–19:45 | R69:0 55/55 (100.0%)<br>R69:1 55/55 (100.0%) | R69:0 ô 33: lệch 344 m<br>R69:1 ô 25: lệch 192 m |
| 50 | 70 | Phổ thông | R70:0 Đầu bến Đại học Bách Khoa - Cơ sở 2 → ĐH BÁCH KHOA TP HCM<br>R70:1 ĐH BÁCH KHOA TP HCM → Đầu bến Đại học Bách Khoa - Cơ sở 2 | 7000 | [10, 30] | 05:30–18:30 | R70:0 47/47 (100.0%)<br>R70:1 48/48 (100.0%) | R70:0 ô 9: lệch 296 m<br>R70:1 ô 1: lệch 438 m |
| 52 | 72 | Phổ thông | R72:0 Đại học Quốc gia → Bến xe buýt Sài Gòn<br>R72:1 Bến xe buýt Sài Gòn → Khu Công nghệ Phần mềm ĐHQG - TP.HCM | 6000 | [10, 65] | 06:30–16:10 | R72:0 35/35 (100.0%)<br>R72:1 38/38 (100.0%) | — |
| 53 | 73 | Phổ thông | R73:0 Bến Xe Buýt ÐH Quốc Gia → Lê Hồng Phong<br>R73:1 Lê Hồng Phong → Bến Xe Buýt ÐH Quốc Gia | 7000 | [5, 15] | 05:00–19:30 | R73:0 24/24 (100.0%)<br>R73:1 26/26 (100.0%) | — |
| 55 | 75 | Phổ thông | R75:0 Bến xe Miền Đông mới → Công viên phần mềm Quang Trung<br>R75:1 Công viên phần mềm Quang Trung → Bến xe Miền Đông mới | 7000 | [6, 15] | 05:00–19:00 | R75:0 71/71 (100.0%)<br>R75:1 78/78 (100.0%) | R75:0 ô 10: lệch 213 m |
| 56 | 76 | Phổ thông | R76:0 Bến xe Miền Đông mới → Bến xe Chợ Lớn<br>R76:1 Bến xe Chợ Lớn → Bến xe Miền Đông mới | 7000 | [7, 15] | 05:00–20:30 | R76:0 70/70 (100.0%)<br>R76:1 68/68 (100.0%) | — |
| 58 | 78 | Phổ thông | R78:0 Khu công nghiệp Đông Nam → Bến xe Ngã tư Ga<br>R78:1 Bến xe Ngã tư Ga → Khu công nghiệp Đông Nam | 6000 | [12, 19] | 05:00–18:25 | R78:0 37/37 (100.0%)<br>R78:1 37/37 (100.0%) | — |
| 59 | 79 | Phổ thông | R79:0 Bến xe Ngã tư Ga → Bến xe buýt Quận 8<br>R79:1 Bến xe buýt Quận 8 → Bến xe Ngã tư Ga | 6000 | [10, 18] | 04:50–19:00 | R79:0 65/65 (100.0%)<br>R79:1 55/55 (100.0%) | — |
| 60-1 | 81 | Phổ thông | R81:0 Bến xe Biên Hòa → Bến xe Miền Tây<br>R81:1 Bến xe Miền Tây → Bến xe Biên Hòa | 23000 | [23, 26] | 04:45–18:30 | R81:0 72/72 (100.0%)<br>R81:1 74/74 (100.0%) | — |
| 60-3 | 82 | Phổ thông | R82:0 Bến xe KCN Nhơn Trạch → Bến xe Miền Đông<br>R82:1 Bến xe Miền Đông → Bến xe KCN Nhơn Trạch | 23000 | [0, 105] | 05:00–17:30 | R82:0 30/30 (100.0%)<br>R82:1 29/29 (100.0%) | — |
| 60-4 | 83 | Phổ thông | R83:0 Bến xe Hố Nai → Bến xe Miền Đông<br>R83:1 Bến xe Miền Đông → Bến xe Hố Nai | 15000 | [50, 70] | 05:00–17:00 | R83:0 30/30 (100.0%)<br>R83:1 24/24 (100.0%) | — |
| 61-1 | 85 | Phổ thông | R85:0 Bến xe Tân Đông Hiệp → Khu Tái định cư Long Sơn<br>R85:1 Khu Tái định cư Long Sơn → Bến xe Tân Đông Hiệp | 8000 | [12, 15] | 05:00–18:30 | R85:0 42/42 (100.0%)<br>R85:1 39/39 (100.0%) | R85:0 ô 33: lệch 227 m<br>R85:0 ô 36: lệch 272 m<br>R85:0 ô 38: lệch 154 m<br>R85:0 ô 39: lệch 498 m<br>R85:0 ô 40: lệch 1055 m<br>R85:0 ô 41: lệch 1740 m<br>R85:0 ô 42: lệch 2311 m<br>R85:1 ô 2: lệch 2240 m<br>R85:1 ô 3: lệch 1694 m<br>R85:1 ô 4: lệch 923 m<br>R85:1 ô 5: lệch 554 m<br>R85:1 ô 8: lệch 268 m<br>R85:1 ô 10: lệch 282 m<br>R85:1 ô 14: lệch 213 m |
| 61-3 | 86 | Phổ thông | R86:0 Bến xe Thủ Dầu Một → Bến xe An Sương<br>R86:1 Bến xe An Sương → Bến xe Thủ Dầu Một | 10000 | [90, 90] | 05:30–18:00 | R86:0 32/32 (100.0%)<br>R86:1 30/30 (100.0%) | — |
| 61-4 | 87 | Phổ thông | R87:0 Bến xe Dầu Tiếng → Bến Dược<br>R87:1 Bến Dược → Bến xe Dầu Tiếng | 10000 | [20, 25] | 05:50–18:00 | R87:0 1/1 (100.0%)<br>R87:1 1/1 (100.0%) | — |
| 61-7 | 89 | Phổ thông | R89:0 Bến xe Bình Dương → Cầu Phú Cường<br>R89:1 Cầu Phú Cường → Bến xe Bình Dương | 5000 | [10, 15] | 05:40–19:30 | R89:0 1/1 (100.0%)<br>R89:1 1/1 (100.0%) | — |
| 61-8 | 90 | Phổ thông | R90:0 Bến xe Đại Nam → Bến xe Miền Tây<br>R90:1 Bến xe Miền Tây → Bến xe Đại Nam | 25000 | [27, 50] | 04:00–18:00 | R90:0 75/75 (100.0%)<br>R90:1 67/67 (100.0%) | R90:0 ô 1: lệch 932 m<br>R90:1 ô 1: lệch 183 m<br>R90:1 ô 14: lệch 641 m<br>R90:1 ô 34: lệch 169 m |
| 62 | 91 | Phổ thông | R91:0 Bến xe buýt Thới An → Bến xe buýt Quận 8<br>R91:1 Bến xe buýt Quận 8 → Bến xe buýt Thới An | 6000 | [12, 18] | 05:00–19:00 | R91:0 67/67 (100.0%)<br>R91:1 59/59 (100.0%) | — |
| 62-10 | 92 | Phổ thông | R92:0 Bến xe Thanh Vĩnh Đông → Bến xe Chợ Lớn<br>R92:1 Bến xe Chợ Lớn → Bến xe Thanh Vĩnh Đông | 8000 | [30, 55] | 06:23–18:23 | R92:0 36/36 (100.0%)<br>R92:1 36/36 (100.0%) | R92:0 ô 8: lệch 487 m |
| 62-11 | 93 | Phổ thông | R93:0 Bến xe Tân Tập  → Bến xe buýt Quận 8<br>R93:1 Bến xe buýt Quận 8 → Bến xe Tân Tập  | 10000 | [150, 150] | 05:55–18:00 | R93:0 29/29 (100.0%)<br>R93:1 29/29 (100.0%) | — |
| 62-2 | 94 | Phổ thông | R94:0 Bến xe Ngã 3 Tân Lân → Bến xe buýt Chợ Lớn - B<br>R94:1 Bến xe buýt Chợ Lớn - B → Bến xe Ngã 3 Tân Lân | 5000 | [15, 30] | 05:00–18:55 | R94:0 38/38 (100.0%)<br>R94:1 39/39 (100.0%) | R94:0 ô 11: lệch 487 m<br>R94:1 ô 34: lệch 251 m |
| 62-3 | 95 | Phổ thông | R95:0 Bến xe Hậu Nghĩa → Bến xe Củ Chi<br>R95:1 Bến xe Củ Chi → Bến xe Hậu Nghĩa | 8000 | [15, 25] | 05:30–18:50 | R95:0 9/9 (100.0%)<br>R95:1 10/10 (100.0%) | — |
| 62-4 | 96 | Phổ thông | R96:0 Khu dân cư Nam Long → Tân Túc<br>R96:1 Tân Túc → Khu dân cư Nam Long | 5000 | — | — | R96:0 0/1 (0.0%)<br>R96:1 0/1 (0.0%) | — |
| 62-5 | 97 | Phổ thông | R97:0 Bến xe Hậu Nghĩa → Bến xe An Sương<br>R97:1 Bến xe An Sương → Bến xe Hậu Nghĩa | 5000 | [12, 25] | 05:00–19:00 | R97:0 30/31 (96.8%)<br>R97:1 35/35 (100.0%) | — |
| 62-7 | 98 | Phổ thông | R98:0 Bến xe Đức Huệ → Bến xe Chợ Lớn<br>R98:1 Bến xe Chợ Lớn → Bến xe Đức Huệ | 9000 | [20, 60] | 05:00–17:00 | R98:0 33/33 (100.0%)<br>R98:1 40/40 (100.0%) | R98:0 ô 11: lệch 349 m<br>R98:0 ô 18: lệch 204 m<br>R98:1 ô 13: lệch 327 m<br>R98:1 ô 14: lệch 352 m<br>R98:1 ô 16: lệch 326 m<br>R98:1 ô 17: lệch 321 m<br>R98:1 ô 23: lệch 301 m<br>R98:1 ô 24: lệch 199 m |
| 62-8 | 99 | Phổ thông | R99:0 Bến xe Long An → Bến xe Chợ Lớn<br>R99:1 Bến xe Chợ Lớn → Bến xe Long An | 12000 | [19, 27] | 05:00–17:30 | R99:0 35/35 (100.0%)<br>R99:1 34/34 (100.0%) | R99:0 ô 8: lệch 487 m |
| 62-9 | 100 | Phổ thông | R100:0 Bến xe Gò Công → Bến xe buýt Quận 8<br>R100:1 Bến xe buýt Quận 8 → Bến xe Gò Công | 12000 | [15, 30] | 05:30–19:00 | R100:0 28/28 (100.0%)<br>R100:1 29/29 (100.0%) | — |
| 64 | 101 | Phổ thông | R101:0 Bến xe buýt Đầm Sen → Bến xe Miền Đông<br>R101:1 Bến xe Miền Đông → Bến xe buýt Đầm Sen | 6000 | [10, 17] | 05:30–19:00 | R101:0 53/53 (100.0%)<br>R101:1 50/50 (100.0%) | — |
| 65 | 102 | Phổ thông | R102:0 Bến xe An Sương → Bến xe buýt Sài Gòn<br>R102:1 Bến xe buýt Sài Gòn → Bến xe An Sương | 6000 | [15, 20] | 04:50–20:25 | R102:0 35/35 (100.0%)<br>R102:1 43/43 (100.0%) | R102:1 ô 15: lệch 415 m |
| 68 | 104 | Phổ thông | R104:0 Đại học tài chính Maketing → Bến xe buýt Chợ Lớn - B<br>R104:1 Bến xe buýt Chợ Lớn - B → Đại học tài chính Maketing | 6000 | [15, 25] | 05:00–19:00 | R104:0 44/44 (100.0%)<br>R104:1 44/44 (100.0%) | — |
| 69 | 105 | Phổ thông | R105:0 Trường Trí Tuệ Việt → Bến xe buýt Sài Gòn<br>R105:1 Bến xe buýt Sài Gòn → Trường Trí Tuệ Việt | 6000 | [12, 22] | 05:30–19:30 | R105:0 71/71 (100.0%)<br>R105:1 73/73 (100.0%) | — |
| 70 | 106 | Phổ thông | R106:0 Bến xe buýt Bến Súc → Bến xe buýt Tân Quy<br>R106:1 Bến xe buýt Tân Quy → Bến xe buýt Bến Súc | 7000 | [15, 20] | 05:30–20:20 | R106:0 34/34 (100.0%)<br>R106:1 35/35 (100.0%) | — |
| 70-1 | 107 | Phổ thông | R107:0 Bến xe Tây Ninh → Bến xe Củ Chi<br>R107:1 Bến xe Củ Chi → Bến xe Tây Ninh | 15000 | [30, 40] | 05:07–19:07 | R107:0 11/11 (100.0%)<br>R107:1 11/11 (100.0%) | R107:1 ô 9: lệch 261 m |
| 70-2 | 108 | Phổ thông | R108:0 Bến xe Hòa Thành → Bến xe Củ Chi<br>R108:1 Bến xe Củ Chi → Bến xe Hòa Thành | 14000 | [60, 90] | 05:00–19:00 | R108:0 9/9 (100.0%)<br>R108:1 12/12 (100.0%) | R108:1 ô 9: lệch 261 m |
| 70-3 | 109 | Đặc biệt | R109:0 Bến xe Mộc Bài → Bến xe buýt Sài Gòn<br>R109:1 Bến xe buýt Sài Gòn → Bến xe Mộc Bài | 15000 | [60, 60] | 05:40–15:00 | R109:0 46/46 (100.0%)<br>R109:1 44/44 (100.0%) | — |
| 70-5 | 110 | Phổ thông | R110:0 Bến xe Lộc Hưng → Bố Heo<br>R110:1 Bố Heo → Bến xe Lộc Hưng | 10000 | [20, 30] | 06:30–19:30 | R110:0 1/1 (100.0%)<br>R110:1 1/1 (100.0%) | — |
| 71 | 111 | Phổ thông | R111:0 Phật Cô Đơn → Bến xe An Sương<br>R111:1 Bến xe An Sương → Phật Cô Đơn | 7000 | [12, 18] | 05:20–19:00 | R111:0 48/48 (100.0%)<br>R111:1 48/48 (100.0%) | — |
| 72 | 112 | Phổ thông | R112:0 Cầu Kênh Lộ → Bến xe buýt Sài Gòn<br>R112:1 Bến xe buýt Sài Gòn → Cầu Kênh Lộ | 6000 | [7, 13] | 04:40–19:08 | R112:0 40/40 (100.0%)<br>R112:1 42/42 (100.0%) | R112:1 ô 23: lệch 251 m |
| 73 | 113 | Phổ thông | R113:0 KCN LÊ MINH XUÂN → Chợ Bình Chánh<br>R113:1 Chợ Bình Chánh → KCN LÊ MINH XUÂN | 6000 | [11, 16] | 04:55–18:20 | R113:0 43/43 (100.0%)<br>R113:1 43/43 (100.0%) | R113:0 ô 10: lệch 349 m<br>R113:0 ô 17: lệch 204 m<br>R113:0 ô 18: lệch 301 m<br>R113:1 ô 25: lệch 301 m<br>R113:1 ô 27: lệch 421 m<br>R113:1 ô 28: lệch 199 m |
| 74 | 114 | Phổ thông | R114:0 Bến xe Củ Chi → Bến xe An Sương<br>R114:1 Bến xe An Sương → Bến xe Củ Chi | 6000 | [6, 15] | 04:40–21:00 | R114:0 39/39 (100.0%)<br>R114:1 40/40 (100.0%) | — |
| 75 | 115 | Phổ thông | R115:0 Ngã Tư 30/4 → Bến xe buýt Sài Gòn<br>R115:1 Bến xe buýt Sài Gòn → UBND Xã Long Hòa | 30000 | [167, 167] | 07:30–16:30 | R115:0 51/51 (100.0%)<br>R115:1 56/56 (100.0%) | R115:0 ô 6: lệch 2060 m<br>R115:0 ô 13: lệch 277 m<br>R115:0 ô 34: lệch 226 m<br>R115:1 ô 21: lệch 221 m<br>R115:1 ô 50: lệch 332 m |
| 76 | 116 | Phổ thông | R116:0 Bến xe Miền Đông mới → Long Phước<br>R116:1 Long Phước → Bến xe Miền Đông mới | 6000 | [12, 15] | 05:00–19:00 | R116:0 42/42 (100.0%)<br>R116:1 43/43 (100.0%) | — |
| 77 | 117 | Phổ thông | R117:0 Coop mart Đào Cử → Đồng Hòa<br>R117:1 Đồng Hòa → Coop mart Đào Cử | 6000 | [20, 40] | 05:30–19:45 | R117:0 18/18 (100.0%)<br>R117:1 17/17 (100.0%) | — |
| 78 | 118 | Phổ thông | R118:0 Bến xe buýt Cầu Lớn → Bến xe buýt Thới An<br>R118:1 Bến xe buýt Thới An → Bến xe buýt Cầu Lớn | 6000 | [16, 23] | 05:30–19:00 | R118:0 43/43 (100.0%)<br>R118:1 44/44 (100.0%) | — |
| 79 | 119 | Phổ thông | R119:0 Bến Dược → Bến xe Củ Chi<br>R119:1 Bến xe Củ Chi → Bến Dược | 7000 | [20, 25] | 06:00–18:00 | R119:0 26/26 (100.0%)<br>R119:1 27/27 (100.0%) | — |
| 81 | 121 | Phổ thông | R121:0 Lê Minh Xuân - Xã Bình Lợi  → Bến xe Chợ Lớn<br>R121:1 Bến xe Chợ Lớn → Lê Minh Xuân - Xã Bình Lợi  | 6000 | [5, 10] | 04:40–19:50 | R121:0 50/50 (100.0%)<br>R121:1 48/48 (100.0%) | R121:0 ô 22: lệch 348 m<br>R121:0 ô 29: lệch 204 m<br>R121:0 ô 30: lệch 302 m<br>R121:1 ô 10: lệch 327 m<br>R121:1 ô 11: lệch 352 m<br>R121:1 ô 12: lệch 343 m<br>R121:1 ô 13: lệch 326 m<br>R121:1 ô 14: lệch 321 m<br>R121:1 ô 20: lệch 421 m<br>R121:1 ô 21: lệch 199 m |
| 84 | 124 | Phổ thông | R124:0 Tân Túc → Bến xe buýt Chợ Lớn - B<br>R124:1 Bến xe buýt Chợ Lớn - B → Tân Túc | 6000 | [13, 16] | 05:00–19:45 | R124:0 37/37 (100.0%)<br>R124:1 35/35 (100.0%) | — |
| 85 | 125 | Phổ thông | R125:0 Bến xe buýt Cầu Lớn → Bến xe An Sương<br>R125:1 Bến xe An Sương → Bến xe buýt Cầu Lớn | 5000 | [12, 25] | 05:00–19:00 | R125:0 31/31 (100.0%)<br>R125:1 32/32 (100.0%) | — |
| 87 | 127 | Phổ thông | R127:0 Bến xe buýt An Nhơn Tây → Bến xe Củ Chi<br>R127:1 Bến xe Củ Chi → Bến xe buýt An Nhơn Tây | 6000 | [10, 20] | 05:50–18:30 | R127:0 33/33 (100.0%)<br>R127:1 33/33 (100.0%) | — |
| 88 | 128 | Phổ thông | R128:0 Chợ Long Phước → Bến xe buýt Sài Gòn<br>R128:1 Bến xe buýt Sài Gòn → Chợ Long Phước | 6000 | [7, 15] | 05:00–19:00 | R128:0 51/51 (100.0%)<br>R128:1 53/53 (100.0%) | — |
| 89 | 129 | Phổ thông | R129:0 Bến tàu thủy Hiệp Bình Chánh → Đại học Nông Lâm<br>R129:1 Đại học Nông Lâm → Bến tàu thủy Hiệp Bình Chánh | 6000 | [12, 15] | 05:00–19:00 | R129:0 39/39 (100.0%)<br>R129:1 36/36 (100.0%) | — |
| 90 | 130 | Phổ thông | R130:0 Coop mart Đào Cử → Bình Khánh<br>R130:1 Bình Khánh → Coop mart Đào Cử | 7000 | [10, 30] | 05:00–21:30 | R130:0 23/23 (100.0%)<br>R130:1 22/24 (91.7%) | — |
| 91 | 131 | Phổ thông | R131:0 Chợ nông sản Thủ Đức → Bến xe Miền Tây<br>R131:1 Bến xe Miền Tây → Chợ nông sản Thủ Đức | 7000 | [12, 20] | 04:45–19:00 | R131:0 41/41 (100.0%)<br>R131:1 46/46 (100.0%) | — |
| 93 | 133 | Phổ thông | R133:0 Bến xe Miền Đông mới → Bến xe buýt Sài Gòn<br>R133:1 Bến xe buýt Sài Gòn → Bến xe Miền Đông mới | 7000 | [12, 20] | 05:00–19:15 | R133:0 48/48 (100.0%)<br>R133:1 49/49 (100.0%) | — |
| 94 | 134 | Phổ thông | R134:0 Bến xe Củ Chi → Bến xe Chợ Lớn<br>R134:1 Bến xe Chợ Lớn → Bến xe Củ Chi | 15000 | [12, 20] | 04:45–20:30 | R134:0 21/21 (100.0%)<br>R134:1 23/23 (100.0%) | — |
| 99 | 137 | Phổ thông | R137:0 Bến Xe Buýt ÐH Quốc Gia → Chợ Thạnh Mỹ Lợi<br>R137:1 Chợ Thạnh Mỹ Lợi → Bến Xe Buýt ÐH Quốc Gia | 6000 | [8, 15] | 04:50–19:50 | R137:0 40/40 (100.0%)<br>R137:1 43/43 (100.0%) | R137:0 ô 21: lệch 213 m |
| 127 | 178 | Phổ thông | R178:0 Bà Xán → An Thới Đông<br>R178:1 An Thới Đông → Bà Xán | 6000 | [15, 30] | 05:30–20:00 | R178:0 22/22 (100.0%)<br>R178:1 24/24 (100.0%) | — |
| 128 | 179 | Phổ thông | R179:0 An Nghĩa → Tân Điền<br>R179:1 Tân Điền → An Nghĩa | 6000 | [10, 55] | 05:00–20:00 | R179:0 16/16 (100.0%)<br>R179:1 16/16 (100.0%) | R179:1 ô 1: lệch 386 m |
| 109 | 199 | Phổ thông | R199:0 Sân bay Tân Sơn Nhất → Bến xe buýt Sài Gòn<br>R199:1 Bến xe buýt Sài Gòn → Sân bay Tân Sơn Nhất | 12000 | [25, 25] | 00:05–23:40 | R199:0 24/24 (100.0%)<br>R199:1 27/27 (100.0%) | — |
| 62-1 | 204 | Phổ thông | R204:0 Bến xe khách Tân Trụ → Bến xe Chợ Lớn<br>R204:1 Bến xe Chợ Lớn → Bến xe khách Tân Trụ | 25000 | [17, 90] | 04:55–18:45 | R204:0 36/36 (100.0%)<br>R204:1 35/35 (100.0%) | — |
| D3 | 211 | Phổ thông | R211:0 Cressent mall → Ủy ban Tân Phú<br>R211:1 Ủy ban Tân Phú → Cressent mall | 10000 | [60, 60] | 08:00–21:30 | R211:0 15/15 (100.0%)<br>R211:1 15/15 (100.0%) | — |
| D2 | 212 | Phổ thông | R212:0 Cressent mall → Paris Baguette<br>R212:1 Paris Baguette → Cressent mall | 10000 | [60, 60] | 08:00–21:30 | R212:0 8/8 (100.0%)<br>R212:1 8/8 (100.0%) | — |
| 62-6 | 214 | Phổ thông | R214:0 Bến xe Hậu Nghĩa → Bến xe Chợ Lớn<br>R214:1 Bến xe Chợ Lớn → Bến xe Hậu Nghĩa | 15000 | [40, 100] | 05:20–16:30 | R214:0 39/39 (100.0%)<br>R214:1 39/39 (100.0%) | R214:0 ô 11: lệch 349 m<br>R214:0 ô 18: lệch 204 m<br>R214:0 ô 19: lệch 302 m<br>R214:1 ô 12: lệch 327 m<br>R214:1 ô 13: lệch 352 m<br>R214:1 ô 14: lệch 343 m<br>R214:1 ô 15: lệch 326 m<br>R214:1 ô 16: lệch 321 m<br>R214:1 ô 22: lệch 421 m<br>R214:1 ô 23: lệch 199 m |
| 60-2 | 215 | Phổ thông | R215:0 Bến xe Phú Túc → Đại học Nông Lâm<br>R215:1 Đại học Nông Lâm → Bến xe Phú Túc | 10000 | [10, 30] | 07:05–18:30 | R215:0 10/10 (100.0%)<br>R215:1 10/10 (100.0%) | — |
| 72-1 | 335 | Phổ thông | R335:0 BẾN XE VŨNG TÀU → Sân bay Tân Sơn Nhất<br>R335:1 Sân bay Tân Sơn Nhất → BẾN XE VŨNG TÀU | 160000 | [90, 90] | 07:15–23:30 | R335:0 7/7 (100.0%)<br>R335:1 8/8 (100.0%) | — |
| DL01 | 336 | Đặc biệt | R336:1 Công xã Paris → Công xã Paris | 330000 VND | [30, 120] | 09:00–20:00 | R336:1 18/19 (94.7%) | fareConflict<br>R336:1 ô 3: lệch 943 m<br>R336:1 ô 5: lệch 1537 m<br>R336:1 ô 7: lệch 1158 m<br>R336:1 ô 9: lệch 748 m<br>R336:1 ô 11: lệch 420 m<br>R336:1 ô 13: lệch 469 m<br>R336:1 ô 16: lệch 1218 m<br>R336:1 ô 17: lệch 787 m<br>R336:1 ô 18: lệch 589 m |
| D4 | 340 | Phổ thông | R340:0 Bến xe buýt Sài Gòn → Phân khu Masteri<br>R340:1 Phân khu Masteri → Bến xe buýt Sài Gòn | 7000 | [15, 20] | 05:00–20:15 | R340:0 33/33 (100.0%)<br>R340:1 34/34 (100.0%) | — |
| DL02 | 371 | Đặc biệt | R371:1 Nhà hát Thành phố → Nhà hát Thành phố | — | — | — | R371:1 21/22 (95.5%) | fareMissing<br>R371:1 ô 7: lệch 428 m<br>R371:1 ô 11: lệch 1641 m<br>R371:1 ô 15: lệch 830 m<br>R371:1 ô 19: lệch 840 m<br>R371:1 ô 22: lệch 486 m |
| 63-1 | 380 | Phổ thông | R380:0 Bến xe Tiền Giang → Bến xe buýt Tân Phú<br>R380:1 Bến xe buýt Tân Phú → Bến xe Tiền Giang | 12000 | [30, 30] | 05:00–18:00 | R380:0 75/75 (100.0%)<br>R380:1 72/72 (100.0%) | — |
| 60-5 | 381 | Phổ thông | R381:0 Bến xe Biên Hòa → Bến xe An Sương<br>R381:1 Bến xe An Sương → Bến xe Biên Hòa | 20000 | [15, 20] | 05:00–18:00 | R381:0 40/40 (100.0%)<br>R381:1 38/38 (100.0%) | — |
| 60-7 | 382 | Phổ thông | R382:0 Bến xe Biên Hòa → Bến xe buýt Tân Phú<br>R382:1 Bến xe buýt Tân Phú → Bến xe Biên Hòa | 20000 | [15, 20] | 05:00–18:00 | R382:0 62/62 (100.0%)<br>R382:1 60/60 (100.0%) | — |
| Water Bus 01 | 10951 | Đặc biệt | R10951:0 Ga tàu thủy Linh Đông → Ga Tàu Thủy Bạch Đằng<br>R10951:1 Ga Tàu Thủy Bạch Đằng → Ga tàu thủy Linh Đông | 15000 | — | 07:10–18:20 | R10951:0 4/4 (100.0%)<br>R10951:1 4/4 (100.0%) | — |
| Tuyến Phà 01 | 10973 | Đặc biệt | R10973:0 Cảng vụ ĐTNĐ BR-VT → Bến đò Tắc Suất<br>R10973:1 Bến đò Tắc Suất → Cảng vụ ĐTNĐ BR-VT | 70000 | [60, 60] | 4:00 - 22:00 | R10973:0 1/1 (100.0%)<br>R10973:1 1/1 (100.0%) | Giờ giữ nguyên văn<br>R10973:0 ô 2: lệch 11878 m<br>R10973:1 ô 2: lệch 11982 m |
