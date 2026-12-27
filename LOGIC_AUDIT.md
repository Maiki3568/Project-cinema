# Báo cáo Kiểm toán Lỗi Logic — `cinema-desktop`

- **Ngày kiểm toán:** 27/12/2026
- **Nhánh / Trạng thái Git trước kiểm toán:** `## main...origin/main` (sạch, không có thay đổi chưa commit)
- **Phạm vi:** Rà soát toàn diện **UI → Service → DAO → SQL** trên toàn bộ `src/main` (không chỉnh sửa bất kỳ file nào trong `src/main` hoặc test cũ)
- **CSDL kiểm thử:** Chỉ thao tác trên `cinema_desktop_test` (MariaDB 10.4.32). **Không chạm** vào `cinema_desktop`.
- **File test tái hiện mới:** [LogicAuditTest.java](file:///d:/pj2/cinema-desktop/src/test/java/com/cinema/service/LogicAuditTest.java)

---

## Phần 0: Chuẩn bị, Sơ đồ trạng thái & Bảng phân quyền

### 0.1. Kết quả baseline `mvn clean test` (trước khi thêm `LogicAuditTest`)
- `CinemaIntegrationTest`: **10 / 10 PASS**
- `PricingServiceTest`: **4 / 4 PASS**
- Tổng: **14 run, 0 failures, 0 errors, 0 skipped** (thời gian `14.653 s`).

### 0.2. Sơ đồ chuyển trạng thái thực tế trong code

```mermaid
stateDiagram-v2
    [*] --> PENDING: holdSeatsAndCreateBooking() [showtime_seats=RESERVED, active_seat_flag=1]
    PENDING --> PAID: payBooking() [showtime_seats=BOOKED, active_seat_flag=1]
    PENDING --> CANCELLED: cancelOrRefundBooking() [showtime_seats=AVAILABLE/UNDER_REPAIR, active_seat_flag=NULL]
    PENDING --> EXPIRED: expireOverdueBookings() [showtime_seats=AVAILABLE/UNDER_REPAIR, active_seat_flag=NULL]
    PAID --> REFUNDED: cancelOrRefundBooking() [>= 2h & chưa soát; showtime_seats=AVAILABLE/UNDER_REPAIR, active_seat_flag=NULL]
    PAID --> PAID: checkIn() [checked_in_at=NOW()]
```

**Các chuyển trạng thái bất hợp lệ / hở biên mà code vẫn cho phép:**
1. `PENDING → PAID` **sau khi** `showtimes.is_active = FALSE` (**L07 / N09**).
2. `PENDING → PAID` **sau khi** `showtimes.start_time <= NOW()` (suất đã bắt đầu trong 5 phút giữ ghế) (**L09**).
3. `PAID` thuộc suất `showtimes.is_active = FALSE` vẫn soát cổng `checked_in_at = NOW()` thành công (**L07 / N09**).
4. `PAID` → `REFUNDED` chạy **song song** với `checkIn()` gây **AB-BA deadlock** ở MariaDB/MySQL (**L14**).
5. `showtime_seats` ở trạng thái `UNDER_REPAIR` bị biến thành `AVAILABLE` hoặc thêm ghế phòng khác khi đổi phòng trong `updateShowtime` (**L04 / N05**) hoặc bị bỏ qua không đồng bộ khi gọi `SeatDAO.saveLayout` (**L05 / N06**).

### 0.3. Bảng phân quyền mọi hàm public ở tầng Service × 4 vai trò

| Service | Phương thức public | `CUSTOMER` | `VIP_CUSTOMER` | `STAFF` | `ADMIN` | Nhận xét |
|---|---|---|---|---|---|---|
| `AuthService` | `login` | Công khai | Công khai | Công khai | Công khai | Đúng (nhưng không chặn `staff` đã nghỉ — L12) |
| `AuthService` | `register` | Công khai | Công khai | Công khai | Công khai | Đúng |
| `AuthService` | `updateProfile` | Bản thân | Bản thân | Bản thân | Bản thân | Kiểm tra `requireLoggedIn` |
| `AuthService` | `changePassword` | Bản thân | Bản thân | Bản thân | Bản thân | Kiểm tra `requireLoggedIn` |
| `MovieService` | `listActiveMovies` / `searchMovies` / `getMovieDetail` / `listActiveGenres` | Có | Có | Có | Có | Không truyền `actor`; `searchMovies(..., includeInactive=true)` không chặn non-admin |
| `MovieService` | `createMovie` / `updateMovie` / `setMovieActive` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `ShowtimeService` | `findShowtimes` / `getById` / `getShowtimeSeats` | Có | Có | Có | Có | Không lọc `is_active` phim/phòng/rạp (L06) |
| `ShowtimeService` | `createShowtime` / `updateShowtime` / `deleteOrDeactivate` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `BookingService` | `validatePromotionCode` | Công khai | Công khai | Công khai | Công khai | Không kiểm tra đăng nhập |
| `BookingService` | `expireOverdueBookings` | Hệ thống | Hệ thống | Hệ thống | Hệ thống | Worker nền + gọi nội bộ |
| `BookingService` | `holdSeatsAndCreateBooking` (`isCounterSale=false`) | Có | Có | Có | Có | Dùng đối tượng `actor` cũ (L08) |
| `BookingService` | `holdSeatsAndCreateBooking` (`isCounterSale=true`) | Chặn | Chặn | Có | Có | `requireStaffOrAdmin` |
| `BookingService` | `payBooking` (`CASH`) | Chặn | Chặn | Có | Có | Đúng quy tắc 9 (nhưng không đọc lại DB — L08) |
| `BookingService` | `payBooking` (Online mô phỏng) | Đơn mình | Đơn mình | Mọi đơn | Mọi đơn | `requireBookingAccess` |
| `BookingService` | `cancelOrRefundBooking` | Đơn mình | Đơn mình | Mọi đơn | Mọi đơn | `requireBookingAccess` |
| `BookingService` | `getMyBookings` / `getBookingDetail` | Đơn mình | Đơn mình | Mọi đơn | Mọi đơn | Đúng (trừ câu hỏi Q01 phạm vi rạp của `STAFF`) |
| `BookingService` | `searchBookings` | Chặn | Chặn | Có | Có | `requireStaffOrAdmin` |
| `CheckInService` | `checkIn` / `getRecentCheckIns` | Chặn | Chặn | Có | Có | `requireStaffOrAdmin` (không chặn theo rạp — Q01) |
| `ReviewService` | `getVisibleReviewsForMovie` / `canReview` | Có | Có | Có | Có | Đúng |
| `ReviewService` | `submitReview` | Đã xem | Đã xem | Đã xem | Đã xem | Đúng quy tắc 10 |
| `ReviewService` | `listAllReviews` / `setReviewVisible` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `CatalogService` | `listCities` / `listCinemas` / `listTheaters` / `getSeatsByTheater` / `listGenres` / `searchGenres` / `listFoods` / `listFoodItems` | Có | Có | Có | Có | Đọc công khai, `includeInactive=true` không yêu cầu admin |
| `CatalogService` | `listStaff(String)` | **LỌT** | **LỌT** | **LỌT** | Có | **Thiếu `User actor` & `requireAdmin` (L18)** |
| `CatalogService` | `listPromotions(String)` | **LỌT** | **LỌT** | **LỌT** | Có | **Thiếu `User actor` & `requireAdmin` (L18)** |
| `CatalogService` | `listUsers` / `updateUserRole` / `setUserActive` / `resetUserPassword` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `CatalogService` | Mọi hàm `save*` / `set*Active` / `toggleSeatBroken` / `updateSeatType` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `ReportService` | Mọi hàm `get*` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `DatabaseSeedService` | `resetDemoData(User)` | Chặn | Chặn | Chặn | Có | Có `requireAdmin` |
| `DatabaseSeedService` | `seedDemoData()` | Hệ thống | Hệ thống | Hệ thống | Hệ thống | Chỉ gọi lúc khởi tạo DB trống |

---

## Phần 1: Tóm tắt kiểm toán

- **Tổng số lỗi / rủi ro phát hiện:** **24 mục** (**21 `ĐÃ XÁC NHẬN`**, **3 `NGHI NGỜ`**).
  - `NGHIÊM TRỌNG`: **7** (`L01`, `L02`, `L04`, `L05`, `L08`, `L13`, `L14`)
  - `CAO`: **8** (`L03`, `L06`, `L07`, `L09`, `L10`, `L11`, `L12`, `L16`)
  - `TRUNG BÌNH`: **7** (`L15`, `L17`, `L18`, `L19`, `L20`, `L21`, `L23`)
  - `THẤP`: **2** (`L22`, `L24`)

### 5 lỗi nên sửa trước tiên
1. **`L01` / `L02` (N01, N02) — NGHIÊM TRỌNG:** Mở form Sửa suất chiếu hoặc Sửa bắp nước rồi bấm Lưu không sửa gì làm giá bị **nhân 100 lần** (`95000.00` → `9.500.000 ₫`, `50000.00` → `5.000.000 ₫`).
2. **`L04` (N05) — NGHIÊM TRỌNG:** `updateShowtime` cho đổi phòng/giờ/giá suất đã bán vé và **trộn 80 ghế phòng cũ + 80 ghế phòng mới** (SQL Check #7 = **80 dòng**).
3. **`L05` (N06) — NGHIÊM TRỌNG:** `SeatDAO.saveLayout` không đồng bộ `showtime_seats` của suất tương lai — thu nhỏ sơ đồ vẫn mở bán **992 ghế đã bị bỏ** (SQL Check #8 = **992 dòng**) và giữ phụ thu VIP cũ.
4. **`L14` — NGHIÊM TRỌNG:** Chạy đồng thời **hoàn vé (`cancelOrRefundBooking`)** và **soát vé (`checkIn`)** gây **AB-BA deadlock** thực tế trên MariaDB/MySQL.
5. **`L08` (N11) — NGHIÊM TRỌNG:** Khóa tài khoản hoặc hạ quyền `STAFF` không có tác dụng với phiên đang đăng nhập — `AuthorizationService` không đọc lại trạng thái từ DB.

### Kết quả kiểm thử
- Test cũ (`PricingServiceTest` + `CinemaIntegrationTest`): **14 / 14 PASS**.
- Test kiểm toán mới ([LogicAuditTest.java](file:///d:/pj2/cinema-desktop/src/test/java/com/cinema/service/LogicAuditTest.java)): **17 test** — **14 FAIL** (tái hiện thành công đúng lỗi logic), **2 PASS** (`bug15b_N15` chưa tái hiện race trên 5 vòng thử — phân loại `NGHI NGỜ`; `verifyNotABug_midnightShowtimeAndStockRollback` xác nhận `KHÔNG PHẢI LỖI`), cộng **1 lần chạy sửa khung giờ** cho `bug04_N05` và `bug15a_N15` đều **FAIL** xác nhận lỗi.
- Kiểm tra toàn vẹn **11 câu truy vấn SQL (Mục 6)** trên `cinema_desktop_test`:
  - Trên DB vừa seed sạch: **Cả 11 câu đều 0 dòng**.
  - Sau khi tái hiện lỗi bằng code thật:
    - **Q7 (`s.theater_id <> st.theater_id`) sau `N05`:** **80 dòng**
    - **Q8 (`seats.is_active = 0` trên suất tương lai) sau `N06`:** **992 dòng**
    - **Q10 (`end_time` lệch `duration_minutes`) sau `N16`:** **16 dòng**

---

## Phần 2: Bảng tổng hợp

| Mã | Mức độ | Trạng thái | Khu vực | File : dòng | Mô tả một câu |
|---|---|---|---|---|---|
| `L01` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Giá tiền (UI) | `AdminShowtimesView.java:264,313` | `toPlainString()` trả `95000.00`, khi lưu `replace(".","")` biến thành `9500000` (gấp 100 lần). |
| `L02` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Giá tiền (UI) | `AdminFoodView.java:318,334` | `toPlainString()` trả `50000.00`, khi lưu `replace(".","")` biến thành `5000000` (gấp 100 lần). |
| `L03` | `CAO` | `ĐÃ XÁC NHẬN` | Đồng bộ UI | `BookingFlowView.java:67,232,258,480` | `loadFood()` không xóa `foodQuantities`, sau hủy/hết giờ món cũ vẫn bị tính tiền & gửi lên DB. |
| `L04` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Suất chiếu | `ShowtimeService.java:88-127` | `updateShowtime` cho đổi phòng/giờ/giá suất đã có vé và trộn ghế 2 phòng (Q7 = 80 dòng). |
| `L05` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Sơ đồ ghế | `SeatDAO.java:96-154` | `saveLayout` không đồng bộ `showtime_seats` tương lai: ghế bỏ vẫn bán (Q8 = 992 dòng), VIP lệch. |
| `L06` | `CAO` | `ĐÃ XÁC NHẬN` | Đặt vé / Suất | `ShowtimeDAO.java:41`, `BookingService.java:145` | Chỉ lọc `showtimes.is_active`, không chặn phim/phòng/rạp đã ngừng hoạt động. |
| `L07` | `CAO` | `ĐÃ XÁC NHẬN` | Thanh toán / Soát | `BookingService.java:280`, `CheckInService.java:40` | Suất chiếu đã ngừng vẫn thanh toán được đơn `PENDING` và soát vé trả `VALID`. |
| `L08` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Phân quyền | `AuthorizationService.java:15-52` | Kiểm tra quyền chỉ đọc object `User` trong bộ nhớ, tài khoản bị khóa/hạ quyền vẫn thao tác được. |
| `L09` | `CAO` | `ĐÃ XÁC NHẬN` | Thanh toán | `BookingService.java:280-310` | `payBooking` không kiểm tra `showtime.hasStarted()`, vẫn thu tiền sau khi suất đã bắt đầu. |
| `L10` | `CAO` | `ĐÃ XÁC NHẬN` | Nhân viên | `UserDAO.java:12-16`, `CatalogService.java:208` | Ngừng nhân viên không khóa tài khoản; `staffCinemaId` thành `null` khiến quầy thấy mọi rạp. |
| `L11` | `CAO` | `ĐÃ XÁC NHẬN` | Tồn kho | `FoodDAO.java:116`, `AdminFoodView.java:334` | Sửa giá bằng form cũ ghi đè `stock_quantity`, làm mất các lần trừ kho vừa bán. |
| `L12` | `CAO` | `ĐÃ XÁC NHẬN` | Quầy POS | `PosView.java:404-410` | Giữ ghế và thanh toán chạy 2 transaction riêng; lỗi bước 2 làm treo ghế/tồn kho 5 phút. |
| `L13` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Múi giờ | `BookingService.java:148,225,293`, `BookingDAO.java:83` | Trộn `NOW()` của DB với `LocalDateTime.now()` của Java; khi DB chạy UTC lệch ~7 giờ (425 phút). |
| `L14` | `NGHIÊM TRỌNG` | `ĐÃ XÁC NHẬN` | Đồng thời | `BookingService.java:348`, `CheckInService.java:40` | `cancelOrRefundBooking` và `checkIn` khóa bảng ngược thứ tự gây deadlock thật. |
| `L15` | `TRUNG BÌNH` | `ĐÃ XÁC NHẬN` | Suất chiếu | `ShowtimeService.java:48,141` | `createShowtime`/`updateShowtime` không chặn ngày giờ ở quá khứ. |
| `L16` | `CAO` | `ĐÃ XÁC NHẬN` | Phim / Suất | `MovieService.java:42`, `MovieDAO.java:99` | Đổi `duration_minutes` không cập nhật `end_time` các suất tương lai (Q10 = 16 dòng). |
| `L17` | `TRUNG BÌNH` | `ĐÃ XÁC NHẬN` | Đồng bộ UI | `BookingFlowView.java:155,205,504` | Sau khi giữ ghế vẫn sửa được bắp nước, bấm Áp dụng mã, Tải lại sơ đồ làm mất ghế đang giữ. |
| `L18` | `TRUNG BÌNH` | `ĐÃ XÁC NHẬN` | Phân quyền | `CatalogService.java:151,173` | `listStaff(String)` và `listPromotions(String)` thiếu `User actor` và kiểm tra quyền `ADMIN`. |
| `L19` | `TRUNG BÌNH` | `ĐÃ XÁC NHẬN` | Nhân viên | `CatalogService.java:178` | `saveStaff` không kiểm tra username ≥ 5 ký tự và tạo `user` ngoài transaction của `staff`. |
| `L20` | `TRUNG BÌNH` | `ĐÃ XÁC NHẬN` | Báo cáo | `ReportDAO.java:32-38` | Tỷ lệ lấp đầy tính cả suất đã ngừng chiếu (`is_active = FALSE`). |
| `L21` | `TRUNG BÌNH` | `NGHI NGỜ` | Đồng thời | `ShowtimeService.java:59`, `ShowtimeDAO.java:77` | `findConflicting` là `SELECT` thường không khóa; chưa tái hiện race trong 5 vòng thử trên MariaDB. |
| `L22` | `THẤP` | `ĐÃ XÁC NHẬN` | Đồng bộ UI | `AdminCinemasView.java:346`, `BookingFlowView.java:504`, `PosView.java:228` | Gom chung 3 lỗi UI nhỏ: (a) `applySeatLayout` biến cả hàng thành VIP nếu có 1 ghế VIP; (b) `Timeline` đếm ngược không dừng khi rời màn hình; (c) không hủy `AsyncTask` cũ khi đổi suất nhanh (`PosView`/`BookingFlowView`). |
| `L23` | `TRUNG BÌNH` | `NGHI NGỜ` | Khởi tạo DB | `DatabaseSeedService.java:40-58` | `TRUNCATE` tự commit không rollback được và `FOREIGN_KEY_CHECKS=1` không nằm trong `finally`. |
| `L24` | `THẤP` | `NGHI NGỜ` | PDF / QR | `TicketReceiptDialog.java:75-100`, `PdfExportUtil.java:122-155` | Vẫn cho xuất PDF kèm mã QR cho đơn `PENDING`/`CANCELLED`/`EXPIRED`/`REFUNDED` mà không có dấu cảnh báo. |

---

## Phần 3: Chi tiết từng lỗi

### `L01` (N01) — Sửa suất chiếu không đổi giá vẫn làm giá tăng gấp 100 lần
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code + phép toán xác nhận trực tiếp)
- **Vị trí:** `AdminShowtimesView.java:264` và `:313`
- **Nguyên nhân:** MySQL `DECIMAL(12,2)` trả về `BigDecimal` có scale 2 (`95000.00`). Ô nhập nạp bằng `existing.getBasePrice().toPlainString()` thành `"95000.00"`. Khi bấm Lưu, code chạy `priceField.getText().trim().replace(".", "").replace(",", "")` xóa mất dấu thập phân `.` biến `"95000.00"` thành `"9500000"`.
- **Tái hiện (UI):** Đăng nhập `admin` → **Suất chiếu** → nhấn **Sửa** suất giá `95.000 ₫` → không chạm ô giá → nhấn **Lưu suất chiếu**.
- **Mong đợi / Thực tế:** Mong đợi giữ `95000.00` (95.000 ₫); thực tế lưu `9500000.00` (**9.500.000 ₫**).
- **Hướng sửa:** Dùng `stripTrailingZeros().toPlainString()` (hoặc `setScale(0)`) khi nạp lên ô nhập, và dùng parser tiền tệ phân biệt dấu phân cách hàng nghìn VNĐ với phần thập phân; chặn giá âm/lẻ vô lý.
- **Rủi ro & dọn dữ liệu:** Kiểm tra mọi ô nhập tiền khác (`AdminFoodView`). Dọn dữ liệu nếu đã có dòng `base_price > 1.000.000` (SQL Q11).

### `L02` (N02) — Sửa món bắp nước không đổi giá vẫn làm giá tăng gấp 100 lần
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code)
- **Vị trí:** `AdminFoodView.java:318` và `:334`
- **Nguyên nhân:** Y hệt `L01`: `existing.getPrice().toPlainString()` tạo `"50000.00"`, rồi `.replace(".", "").replace(",", "")` biến thành `"5000000"`.
- **Tái hiện (UI):** Đăng nhập `admin` → **Bắp nước** → nhấn **Sửa** `Bắp rang (M)` → không sửa giá → nhấn **Lưu**.
- **Mong đợi / Thực tế:** Mong đợi `50.000 ₫`; thực tế lưu `5.000.000 ₫`.
- **Hướng sửa:** Dùng chung 1 hàm helper `FormatUtil.plainMoney(BigDecimal)` và `FormatUtil.parseMoney(String)` cho cả `AdminShowtimesView`, `AdminFoodView` và `PosView`.

### `L03` (N03) — `BookingFlowView.loadFood()` không xóa `foodQuantities`
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code)
- **Vị trí:** `BookingFlowView.java:67, 232-265, 480, 517`
- **Nguyên nhân:** Sau khi hủy giữ ghế hoặc hết giờ, `loadFood()` tạo lại các `Spinner` với giá trị hiển thị `0`, xóa `foodItemById` nhưng **không** gọi `foodQuantities.clear()` (khác với `PosView.java:248` có gọi `foodQty.clear()`).
- **Tái hiện (UI):** Chọn 1 ghế + 1 `Bắp rang (M)` → **Giữ ghế** → **Hủy giữ ghế** → giao diện Spinner về `0` nhưng `foodQuantities` vẫn giữ `{popMId: 1}` → chọn ghế và giữ lại → kiểm tra `food_orders` vẫn có `1 Bắp rang M` và tổng tiền cộng thêm `50.000 ₫`.
- **Hướng sửa:** Gọi `foodQuantities.clear()` trong `loadFood()` và gọi `updateTotals()` sau khi render xong.

### `L04` (N05) — `ShowtimeService.updateShowtime` cho đổi phòng/giờ/giá suất đã bán vé và trộn ghế 2 phòng
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug04_N05_...` **FAIL**)
- **Vị trí:** `ShowtimeService.java:88-127`
- **Nguyên nhân:** Không gọi `showtimeDAO.hasBookings(showtimeId)` trước khi cập nhật; sau đó gọi `showtimeSeatDAO.populateForShowtime(conn, showtimeId, theaterId)` chỉ `INSERT` thêm ghế phòng mới mà không xóa ghế phòng cũ.
- **Bằng chứng thực chạy:**
  - `bug04_N05` FAIL: `Expected com.cinema.util.ConflictException to be thrown, but nothing was thrown.`
  - SQL **Q7 (`s.theater_id <> st.theater_id`)**: trả về **80 dòng**!
- **Hướng sửa:** Nếu `showtimeDAO.hasBookings(showtimeId)` là `true`, cấm đổi `theaterId`, `movieId`, `startTime`, `basePrice` (chỉ cho phép đổi cờ `active` nếu nghiệp vụ cho phép). Nếu chưa có vé và đổi `theaterId`, xóa `showtime_seats` phòng cũ trước khi gọi `populateForShowtime`.

### `L05` (N06) — `SeatDAO.saveLayout` không đồng bộ `showtime_seats` của suất chiếu tương lai
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug05_N06_...` **FAIL**)
- **Vị trí:** `SeatDAO.java:96-154`
- **Nguyên nhân:** Chỉ `upsert` bảng `seats` và đánh dấu `is_active = FALSE` cho ghế ngoài lưới; hoàn toàn không đồng bộ sang `showtime_seats` của các suất `start_time > NOW()`.
- **Bằng chứng thực chạy:**
  - Thu nhỏ `Screen 01` từ `8×10` sang `6×8` và chuyển hàng `C` thành VIP:
  - Test FAIL: `expected: <0> but was: <32>` (32 ghế đã bỏ vẫn tồn tại ở suất demo ngày mai).
  - SQL **Q8 (`seats.is_active = 0` trên suất tương lai)**: trả về **992 dòng** (`32 × 31` suất tương lai).
  - Hàng `C1` trên suất tương lai vẫn giữ `price_modifier = 0` thay vì `25000`.
- **Hướng sửa:** Trong cùng transaction của `saveLayout`: với suất tương lai chưa bán ghế đó (`AVAILABLE`/`UNDER_REPAIR`), đồng bộ `price_modifier`, `status` (theo `is_broken`) và xóa/chặn bán ghế `is_active = FALSE`; chèn thêm ghế mới nếu mở rộng phòng; từ chối thu nhỏ nếu có ghế ngoài lưới đã được đặt/giữ ở suất tương lai.

### `L06` (N08) — Ngừng phim / phòng / rạp / thành phố vẫn hiển thị suất chiếu và cho đặt vé
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug06_N08_...` **FAIL**)
- **Vị trí:** `ShowtimeDAO.java:41`, `BookingService.java:144-149`
- **Nguyên nhân:** Chỉ kiểm tra `st.is_active = TRUE`, không kiểm tra `m.is_active`, `t.is_active`, `c.is_active`, `ct.is_active`.
- **Bằng chứng thực chạy:** Tắt phim `Cyber Horizon 2099` → `findShowtimes(..., includeInactive=false)` vẫn trả về suất ngày mai (`expected: <true> but was: <false>`).
- **Hướng sửa:** Join `movies`, `theaters`, `cinemas`, `cities` và thêm điều kiện `is_active = TRUE` ở cả `ShowtimeDAO.findByFilter(..., includeInactive=false)` lẫn `BookingService.holdSeatsAndCreateBooking`.

### `L07` (N09) — Suất chiếu đã ngừng hoạt động vẫn thanh toán được đơn `PENDING` và soát vé vẫn ra `VALID`
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug07_N09_...` **FAIL**)
- **Vị trí:** `BookingService.java:280-310`, `CheckInService.java:40-75`, `ShowtimeService.java:131`
- **Nguyên nhân:** `payBooking` chỉ khóa bảng `bookings` mà không kiểm tra `showtimes.is_active`; `CheckInService.checkIn` không SELECT hay kiểm tra `st.is_active`; `deleteOrDeactivate` chỉ set `is_active = FALSE` không cảnh báo/xử lý đơn đã trả.
- **Bằng chứng thực chạy:** `bug07_N09` FAIL: `Expected com.cinema.util.ConflictException to be thrown, but nothing was thrown.`
- **Hướng sửa:** Chặn `payBooking` khi suất ngừng; chặn `checkIn` với thông báo suất đã bị hủy/ngừng (trừ khi admin xác nhận ngoại lệ); khi admin ngừng suất đã bán vé, bắt buộc cảnh báo số lượng vé đã bán.

### `L08` (N11) — Khóa tài khoản / hạ quyền không có hiệu lực với phiên đang đăng nhập
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug08_N11_...` **FAIL**)
- **Vị trí:** `AuthorizationService.java:15-52`
- **Nguyên nhân:** `requireLoggedIn(actor)` và `requireRole(actor, ...)` chỉ kiểm tra field `isActive` và `role` trên đối tượng `User` lưu trong bộ nhớ từ lúc đăng nhập, không truy vấn lại bảng `users`.
- **Bằng chứng thực chạy:** `bug08_N11` FAIL: `customer1` bị khóa nhưng vẫn gọi `holdSeatsAndCreateBooking` thành công (`Expected AuthorizationException to be thrown, but nothing was thrown.`).
- **Hướng sửa:** Trong `AuthorizationService.requireLoggedIn(User actor)`, tải lại `users.is_active` và `users.role` từ DB (hoặc kiểm tra qua `UserDAO.findById`) và cập nhật phiên.

### `L09` — Thanh toán đơn `PENDING` vẫn thành công sau khi suất chiếu đã bắt đầu
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug09_...` **FAIL**)
- **Vị trí:** `BookingService.java:280-310`
- **Nguyên nhân:** `holdSeatsAndCreateBooking` có kiểm tra `showtime.hasStarted()`, nhưng `payBooking` thì không. Nếu khách giữ ghế lúc `18:58` cho suất `19:00` rồi thanh toán lúc `19:02` (vẫn trong hạn 5 phút), hệ thống vẫn thu tiền.
- **Bằng chứng thực chạy:** `bug09` FAIL: `Expected com.cinema.util.ConflictException to be thrown, but nothing was thrown.`
- **Hướng sửa:** Trong `payBooking`, kiểm tra `showtime.isActive()` và `!showtime.hasStarted()`; nếu đã bắt đầu thì tự động gọi `releaseBookingResources(..., EXPIRED)` và báo lỗi.

### `L10` (N10) — Ngừng hoạt động nhân viên không khóa tài khoản, làm `staffCinemaId` thành `null` và quầy thấy mọi rạp
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug12_N10_...` **FAIL**)
- **Vị trí:** `CatalogService.java:208-211`, `UserDAO.java:12-16`, `PosView.java:214`
- **Nguyên nhân:** `setStaffActive(actor, id, false)` chỉ tắt `staff.is_active` mà không khóa `users.is_active`. Khi nhân viên đăng nhập lại, `LEFT JOIN staff s ON ... AND s.is_active = TRUE` trả về `staffCinemaId = null`, khiến `PosView` truyền `cinemaId = null` và lấy suất của **mọi rạp**.
- **Bằng chứng thực chạy:** `bug12_N10` FAIL: `expected: not <null>` (tài khoản `staff1` vẫn đăng nhập thành công với `role=STAFF`, `staffCinemaId=null`).
- **Hướng sửa:** Khi `setStaffActive(..., false)` có liên kết `user_id`, đồng bộ khóa `users.is_active = FALSE` (hoặc chặn đăng nhập tài khoản `STAFF` không có hồ sơ `staff` hoạt động).

### `L11` (N12) — Sửa món bắp nước ghi đè `stock_quantity` bằng giá trị cũ trên form
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug13_N12_...` **FAIL**)
- **Vị trí:** `FoodDAO.java:116-121`, `AdminFoodView.java:334-345`
- **Nguyên nhân:** `UPDATE food_items SET ..., stock_quantity = ?, ... WHERE id = ?` luôn ghi đè tồn kho tuyệt đối theo số cũ lúc mở form, làm mất các giao dịch bán vừa diễn ra.
- **Bằng chứng thực chạy:** `bug13_N12` FAIL: `expected: <147> but was: <150>` (mất 3 đơn vị vừa bán!).
- **Hướng sửa:** Tách nút **Điều chỉnh tồn kho** (`UPDATE ... SET stock_quantity = stock_quantity + ?` hoặc kiểm tra optimistic locking), không ghi đè tồn kho khi chỉ sửa giá/tên.

### `L12` (N13) — Quầy POS giữ ghế và thanh toán ở 2 transaction riêng biệt
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code)
- **Vị trí:** `PosView.java:404-410`
- **Nguyên nhân:** `AsyncTask.run` gọi `holdSeatsAndCreateBooking` (commit transaction 1), rồi mới gọi `payBooking` (transaction 2). Nếu bước 2 thất bại (vd. mất mạng hoặc tiền mặt không đủ/validation lỗi), đơn `PENDING` đã được commit giữ ghế và trừ tồn kho 5 phút mà màn hình POS không có nút hủy hay thanh toán lại đơn đó.
- **Hướng sửa:** Tạo thêm hàm `BookingService.createAndPayCounterSale(...)` chạy giữ ghế + trừ kho + thanh toán + ghi `payments` trong **một transaction duy nhất**.

### `L13` (N18) — Trộn `NOW()` của DB và `LocalDateTime.now()` của Java (lệch múi giờ)
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug23_N18_...` **FAIL**)
- **Vị trí:** `BookingService.java:148, 225, 293, 361`, `BookingDAO.java:83`, `ShowtimeDAO.java:58`, `ReviewDAO.java:48`, `BookingFlowView.java:505`
- **Nguyên nhân:** Các cột `expires_at`, `start_time`, `end_time` được ghi bằng `LocalDateTime.now()` của JVM, nhưng truy vấn hết hạn/đánh giá/suất sắp tới dùng `NOW()` của MySQL/MariaDB. Nếu DB server chạy UTC trong khi JVM chạy `+07:00`, chênh lệch đúng **7 giờ (420 phút)**. Ngoài ra ở `BookingFlowView:505`, `Duration.between(...).getSeconds()` làm tròn xuống nên đồng hồ về `00:00` sớm tối đa gần 1 giây so với `expires_at`.
- **Bằng chứng thực chạy:** `bug23_N18` FAIL: `Khi DB session chạy UTC, TIMESTAMPDIFF(MINUTE, NOW(), expires_at) = 425 phút (lệch ~7 giờ so với hạn giữ 5 phút!)`.
- **Hướng sửa:** Thống nhất dùng một nguồn thời gian duy nhất (ưu tiên `NOW()` của DB qua SQL `DATE_ADD(NOW(), INTERVAL 5 MINUTE)` hoặc luôn cấu hình `sessionVariables=time_zone='+07:00'` / lưu UTC toàn hệ thống).

### `L14` — Deadlock AB-BA khi hoàn vé (`cancelOrRefundBooking`) và soát vé (`checkIn`) chạy đồng thời
- **Mức độ:** `NGHIÊM TRỌNG` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug30_...` **FAIL**)
- **Vị trí:** `BookingService.java:348` (`bookings` → `tickets`/`showtime_seats`) vs `CheckInService.java:40` → `TicketDAO.java:49` (`tickets JOIN bookings FOR UPDATE`)
- **Nguyên nhân:** Hai transaction khóa bảng `bookings` và `tickets` theo thứ tự ngược nhau.
- **Bằng chứng thực chạy:** `bug30` FAIL ngay lần chạy đầu: `DataAccessException: Lỗi khi soát vé: Deadlock found when trying to get lock; try restarting transaction`.
- **Hướng sửa:** Chuẩn hóa thứ tự khóa: cả hai đều khóa `bookings FOR UPDATE` **trước** (hoặc `checkIn` đọc `booking_id` bằng `SELECT` thường rồi khóa `bookings FOR UPDATE` trước khi khóa `tickets FOR UPDATE`).

### `L15` (N15a) — `ShowtimeService` cho phép tạo/sửa suất chiếu ở thời điểm quá khứ
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug15a_N15_...` **FAIL**)
- **Vị trí:** `ShowtimeService.java:48-85, 141-149`
- **Bằng chứng thực chạy:** `bug15a_N15` FAIL khi tạo suất cách hiện tại `-10 ngày`: `Expected ValidationException to be thrown, but nothing was thrown.`
- **Hướng sửa:** Thêm kiểm tra `if (startTime.isBefore(LocalDateTime.now())) throw new ValidationException(...)` trong `createShowtime` và khi đổi `startTime` trong `updateShowtime`.

### `L16` (N16) — Đổi thời lượng phim không cập nhật `end_time` của các suất chiếu tương lai
- **Mức độ:** `CAO` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug16_N16_...` **FAIL**)
- **Vị trí:** `MovieService.java:42-46`, `MovieDAO.java:99-123`
- **Bằng chứng thực chạy:**
  - Đổi thời lượng `Cyber Horizon 2099` từ `140` lên `170` phút → `bug16_N16` FAIL: `end_time` vẫn giữ chênh `140` phút.
  - SQL **Q10**: trả về **16 dòng** bị lệch `end_time`!
- **Hướng sửa:** Trong transaction `updateMovie`, nếu `duration_minutes` thay đổi: kiểm tra không gây trùng giờ (kể cả buffer 15 phút) với các suất tiếp theo cùng phòng, rồi tự động `UPDATE showtimes SET end_time = DATE_ADD(start_time, INTERVAL ? MINUTE)` cho suất tương lai; nếu gây trùng thì báo `ConflictException`.

### `L17` (N04) — Sau khi giữ ghế trên `BookingFlowView`, vẫn sửa được bắp nước/mã giảm giá và "Tải lại sơ đồ" bỏ chọn ghế đang giữ
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code)
- **Vị trí:** `BookingFlowView.java:128, 165, 214-220, 256, 391-405`
- **Nguyên nhân:** Sau `holdSeats()` thành công: (1) nút **Áp dụng** khuyến mãi không bị disable (chỉ disable `promoField`); (2) các `Spinner` bắp nước không bị disable (chỉ có cờ `heldBooking != null` khi `loadFood()` mới render); (3) bấm **Tải lại sơ đồ** gọi `selectedSeatIds.removeIf(s -> !s.isSelectable())` xóa mất ghế mình đang `RESERVED`, làm `ticketTypeBox` và tóm tắt đơn hàng về `0 ₫` trong khi đơn `PENDING` vẫn còn nguyên.
- **Hướng sửa:** Disable toàn bộ `foodBox` spinners, nút `applyBtn`, và khóa nút `reloadBtn` (hoặc giữ riêng hiển thị `heldBooking`) khi `heldBooking != null`.

### `L18` — `CatalogService.listStaff(String)` và `listPromotions(String)` thiếu kiểm tra quyền `ADMIN`
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug18_...` **FAIL**)
- **Vị trí:** `CatalogService.java:151-153, 173-175`
- **Nguyên nhân:** Cả hai hàm không nhận tham số `User actor` và không gọi `AuthorizationService.requireAdmin(actor)`, khác với `listUsers(User actor, String keyword)` cùng class.
- **Bằng chứng thực chạy:** `bug18` FAIL (`expected: <true> but was: <false>`).
- **Hướng sửa:** Thêm tham số `User actor` và gọi `AuthorizationService.requireAdmin(actor)` ở cả hai hàm (và cập nhật caller trong `AdminStaffView`, `AdminPromotionsView`).

### `L19` — `CatalogService.saveStaff` không kiểm tra độ dài username ≥ 5 và không bọc trong transaction
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug19_...` **FAIL**)
- **Vị trí:** `CatalogService.java:178-206`
- **Nguyên nhân:** Chỉ kiểm tra mật khẩu ≥ 8 ký tự, bỏ qua regex username 5–50 ký tự của `AuthService`. Ngoài ra `userDAO.insert(u)` và `staffDAO.insert(s)` chạy ở 2 connection riêng biệt — nếu insert `staff` lỗi sẽ để lại tài khoản `users` mồ côi.
- **Bằng chứng thực chạy:** `bug19` FAIL khi truyền username `"ab"`: `Expected ValidationException to be thrown, but nothing was thrown.`
- **Hướng sửa:** Dùng chung validator username/email/password với `AuthService` và gộp `insert(u)` + `insert(s)` vào chung 1 transaction.

### `L20` — Tỷ lệ lấp đầy ở `AdminDashboardView` tính cả suất chiếu đã ngừng (`is_active = FALSE`)
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `ĐÃ XÁC NHẬN` (`LogicAuditTest.bug20_...` **FAIL**)
- **Vị trí:** `ReportDAO.java:32-38`
- **Nguyên nhân:** Truy vấn `occupancy` thiếu `AND st.is_active = TRUE` (và nên kiểm tra thêm `s.is_active = TRUE`).
- **Bằng chứng thực chạy:** `bug20` FAIL: `có suất ngừng = 0.07353%` vs `bỏ suất ngừng = 0.07813%`.
- **Hướng sửa:** Thêm `JOIN seats s ON s.id = ss.seat_id` và `AND st.is_active = TRUE AND s.is_active = TRUE`.

### `L21` (N15b) — Kiểm tra trùng suất chiếu không khóa (`SELECT` thường)
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `NGHI NGỜ` (đọc code thấy rủi ro cao; chưa tái hiện trên 5 vòng thử của `LogicAuditTest.bug15b_N15`)
- **Vị trí:** `ShowtimeService.java:59`, `ShowtimeDAO.java:77-94`
- **Nguyên nhân:** `findConflicting` không dùng `FOR UPDATE` (và không khóa dòng `theaters` cha). Hai transaction `REPEATABLE READ` đồng thời đều có thể thấy 0 dòng trùng rồi cùng `INSERT`! Trên 5 vòng thử máy cục bộ chưa chạm đúng cửa sổ race, nên ghi nhận trung thực là `NGHI NGỜ`.
- **Hướng sửa:** Khóa `SELECT id FROM theaters WHERE id = ? FOR UPDATE` ở đầu transaction `createShowtime` và `updateShowtime`.

### `L22` (N07, N14, N19) — Ba lỗi UI nhỏ: mất cấu hình VIP từng ghế, không dừng `Timeline`, và `AsyncTask` cũ ghi đè UI
- **Mức độ:** `THẤP` · **Trạng thái:** `ĐÃ XÁC NHẬN` (đọc code)
- **Vị trí:**
  1. **N07 (`AdminCinemasView.java:346, 399`):** `renderDesignerGrid` gom mọi hàng có ≥ 1 ghế VIP vào `vipRowsField`; bấm "Áp dụng lưới ghế" sẽ biến **toàn bộ** ghế hàng đó thành VIP.
  2. **N19 (`BookingFlowView.java:70, 504-529`):** `MainShellView` thay node khi chuyển menu hoặc đăng xuất mà không gọi `stopCountdown()`, khiến `Timeline` tiếp tục chạy ngầm (không gây mất ghế vì server có worker `EXPIRED`, nhưng có thể bắn toast nhầm màn hình mới).
  3. **N14 (`PosView.java:225-241`, `BookingFlowView.java:205-227`):** Đổi ngày/suất nhanh không có số thứ tự `requestSeq` (hoặc cancel `Task`), nên kết quả tải ghế cũ về trễ có thể ghi đè sơ đồ suất mới.

### `L23` (N17) — `DatabaseSeedService.resetDemoData` dùng `TRUNCATE` và không bật lại `FOREIGN_KEY_CHECKS` trong `finally`
- **Mức độ:** `TRUNG BÌNH` · **Trạng thái:** `NGHI NGỜ` (đọc code, chưa ép lỗi giữa chừng để test)
- **Vị trí:** `DatabaseSeedService.java:40-58`
- **Nguyên nhân:** Trong MySQL/MariaDB, `TRUNCATE TABLE` là DDL nên tự động commit (không thể `rollback()`). Ngoài ra `SET FOREIGN_KEY_CHECKS = 1` nằm cuối khối `try` thay vì `finally`.

### `L24` — `TicketReceiptDialog` và `PdfExportUtil` vẫn xuất QR/PDF cho đơn chưa thanh toán hoặc đã hủy/hoàn
- **Mức độ:** `THẤP` · **Trạng thái:** `NGHI NGỜ` (chưa xác định chủ ý thiết kế)
- **Vị trí:** `MyBookingsView.java:118`, `TicketReceiptDialog.java:75-100`, `PdfExportUtil.java:122-155`
- **Nguyên nhân:** Nút **Chi tiết / QR / PDF** và **Lưu vé PDF** vẫn hoạt động cho cả đơn `PENDING`, `CANCELLED`, `EXPIRED`, `REFUNDED`, sinh mã QR giống hệt vé hợp lệ (dù khi soát vé `CheckInService` vẫn chặn đúng).

---

## Phần 4: Nghi vấn đã bác bỏ, Cần hỏi lại & Phần chưa kiểm tra

### 4.1. Các khu vực / nghi vấn đã kiểm tra và `KHÔNG PHẢI LỖI`
1. **Tính giá & số mẫu `225.500 ₫` (`PricingService.java`):** Đúng quy tắc 1–3 & 12 (`A1` người lớn `100.000` + `D1` VIP trẻ em `95.000` = `195.000`, giảm `10%` = `19.500`, bắp M `50.000` → **`225.500 ₫`**). Không âm, làm tròn `HALF_UP`.
2. **Suất chiếu qua nửa đêm (`ShowtimeDAO.findConflicting`):** Đã kiểm chứng trong `LogicAuditTest.verifyNotABug_midnightShowtimeAndStockRollback` — tạo suất `23:30` (140 phút → kết thúc `01:50` hôm sau) và thử tạo suất `01:00` hôm sau bị chặn `ConflictException` chính xác.
3. **Rollback khi đặt vé thiếu tồn kho bắp nước:** Đã kiểm chứng — khi `decrementStock` thất bại, ghế `A7` quay về `AVAILABLE`, không bị treo `RESERVED`.
4. **Chống đặt trùng 1 ghế và chống thanh toán 2 lần:** Đã kiểm chứng qua `CinemaIntegrationTest` (cùng khóa `FOR UPDATE`).
5. **Giải phóng ghế hỏng khi hủy đơn (`ShowtimeSeatDAO.updateStatusByBooking`):** Đã giữ nguyên `UNDER_REPAIR` nếu `s.is_broken = TRUE`.
6. **Quy tắc hoàn vé ≥ 2 giờ & đánh giá 1 lần / phim đã xem:** Đã kiểm chứng đúng trong `CinemaIntegrationTest`.
7. **Toàn vẹn 11 câu SQL trên dữ liệu demo mới seed:** Tất cả **11 / 11 câu trả về 0 dòng**.

### 4.2. Cần hỏi lại (chưa tự quyết định)
- **`Q01`:** Nhân viên rạp A có được bán, soát và hoàn vé của rạp B không? Hiện giới hạn theo rạp chỉ lọc ở giao diện `PosView` (tầng Service không kiểm tra).
- **`Q02`:** Báo cáo theo phim / rạp (`ReportDAO.getRevenueByMovie`, `getRevenueByCinema`) dùng giá vé **trước giảm giá** và **không gồm bắp nước**, nên tổng sẽ không khớp báo cáo theo ngày (`total_amount`). Có đúng chủ ý không?
- **`Q03`:** Soát vé hiện cho phép quét **cả ngày**, kể cả sau khi phim đã chiếu xong; ngược lại suất `00:30` sáng không quét được lúc `23:55` tối hôm trước. Có cần khung giờ soát (vd. từ `start_time - 60 phút` đến `end_time`) không?
- **`Q04`:** Phân loại tuổi `T13/T16/T18` hiện chỉ hiển thị badge, chưa bật hộp xác nhận độ tuổi khi đặt vé. Có cần bổ sung không?
- **`Q05`:** Có nên vô hiệu hóa xuất mã QR / đóng dấu `CHƯA THANH TOÁN` / `ĐÃ HỦY` trên file PDF cho đơn khác `PAID` (`L24`) không?

### 4.3. Những phần chưa kiểm tra được
- **Tương tác GUI JavaFX thủ công:** Các lỗi thuần UI (`L01`, `L02`, `L03`, `L17`, `L22`) được xác định bằng rà soát tĩnh mã nguồn đầy đủ từng dòng; chưa bấm tay trực tiếp trên cửa sổ `.exe` hay JavaFX để chụp lại trạng thái lỗi.
- **MySQL 8.0 gốc:** Môi trường cục bộ đang chạy **MariaDB 10.4.32**; chưa kiểm chứng sự khác biệt locking/gap-lock hoặc `STRICT_TRANS_TABLES` trên MySQL 8.0.
- **Máy quét QR USB vật lý:** Chỉ kiểm thử luồng `CheckInService` qua chuỗi mã vé.

---

> **Đã dừng sau Giai đoạn kiểm toán.** Chưa sửa bất kỳ file nào trong `src/main`. Vui lòng duyệt danh sách lỗi và trả lời mục **Cần hỏi lại** trước khi ra lệnh thực hiện Giai đoạn 2.
