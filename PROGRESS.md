# Tiến độ xây dựng Cinema Booking System Desktop

Cập nhật lần cuối: **26/12/2026**

| Giai đoạn | Nội dung | Trạng thái | Ghi chú kiểm chứng |
|---|---|---|---|
| 1 | Khung dự án Maven, `config.properties`, `db/schema.sql`, `DatabaseManager`, `DatabaseSeedService` | Hoàn thành | Tự tạo DB `cinema_desktop`, chạy 19 câu lệnh schema, nạp đủ dữ liệu demo theo ngày hiện tại |
| 2 | Đăng nhập, đăng ký, `PasswordUtil` (PBKDF2), `AuthorizationService`, khung `MainShellView`, theme AtlantaFX sáng/tối | Hoàn thành | Phân quyền chặt ở Service, menu theo đúng vai trò `CUSTOMER`, `VIP_CUSTOMER`, `STAFF`, `ADMIN` |
| 3 | Danh sách phim, lọc/tìm kiếm, chi tiết phim, suất chiếu, 8 poster gốc đóng gói sẵn offline | Hoàn thành | Đã kiểm chứng qua ảnh chụp `docs/02-customer-movies.png` |
| 4 | Sơ đồ ghế `SeatMapPane`, chọn loại vé, bắp nước, khuyến mãi, giữ ghế 5 phút đếm ngược, thanh toán mô phỏng, QR & PDF tiếng Việt | Hoàn thành | Đã kiểm chứng số mẫu `225.500 ₫`, giữ ghế quá hạn tự nhả ghế + hoàn tồn kho |
| 5 | Vé của tôi, chi tiết QR/PDF, thanh toán đơn chờ, hủy/hoàn tiền (≥ 2 giờ), đánh giá phim đã xem | Hoàn thành | Đã kiểm chứng qua `CinemaIntegrationTest` |
| 6 | Quầy bán vé POS (`CASH` tính tiền thối), Soát vé (`DEMO-CHECKIN`), Tra cứu đơn | Hoàn thành | Đã kiểm chứng qua `CinemaIntegrationTest` và ảnh `docs/04-staff-pos.png`, `docs/05-staff-checkin.png` |
| 7 | Đầy đủ 13 màn hình quản trị (`Dashboard`, `Movies`, `Genres`, `Cinemas`, `Showtimes`, `Food`, `Promotions`, `Staff`, `Users`, `Bookings`, `Reviews`, `Reports`, `Settings` FXML) | Hoàn thành | Biên dịch sạch 99 file Java + sửa chú thích `SeatMapPane` và `ShowtimeSeatDAO` không mở lại ghế hỏng |
| 8 | Kiểm thử tích hợp `cinema_desktop_test`, đóng gói `package-windows.bat`, chạy thử DB trống, ảnh chụp `docs/`, `README.md` | Hoàn thành | 14/14 JUnit 5 test PASS, tạo thành công `target/dist/CinemaDesktop/CinemaDesktop.exe`, 8 ảnh chụp UI thật |

## Danh sách 10 lỗi bản cũ đã sửa
1. Phụ thu VIP lệch (50.000 vs 25.000) → chốt `25.000 ₫` duy nhất trong `PricingService`.
2. Mất chữ hàng (`row_label`) → `ShowtimeSeatDAO` luôn join và trả về `row_label`.
3. `MovieRating` không đọc `C16`/`C18` → chuẩn hóa sang `P`, `K`, `T13`, `T16`, `T18`.
4. Suất chiếu demo cố định 25–26/12/2026 → `DatabaseSeedService` sinh theo `LocalDate.now()`.
5. Suất chiếu thiếu ngày/rạp/phòng → hiển thị đầy đủ trên cả khách hàng, quầy và quản trị.
6. Đơn chưa thanh toán giữ ghế vĩnh viễn / `UNIQUE(showtime_seat_id)` chặn bán lại → `expires_at` 5 phút + worker tự hủy `EXPIRED`, cột `active_seat_flag` cho phép bán lại giữ lịch sử vé cũ.
7. Không kiểm tra trùng giờ & lưu giờ dạng chuỗi → đổi sang `DATETIME`, kiểm tra giao nhau `[start, start + duration + 15 phút]`.
8. Thiếu kiểm tra quyền → bắt buộc ở `AuthorizationService` tại mọi service.
9. `BaseDAO` nuốt exception → log SLF4J và ném `DataAccessException` có thông báo tiếng Việt.
10. Kiểm tra trạng thái thanh toán ngoài transaction → khóa hàng `FOR UPDATE` + cập nhật có điều kiện trong transaction.
