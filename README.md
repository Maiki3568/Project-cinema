# Cinema Desktop – Hệ thống Đặt vé & Quản lý Rạp chiếu phim (Cinema Booking System)

## 1. Giới thiệu dự án

**Cinema Desktop – Hệ thống Đặt vé & Quản lý Rạp chiếu phim** là ứng dụng desktop full-stack hiện đại chạy trực tiếp trên Windows, xây dựng theo chuẩn kiến trúc 3 tầng (**JavaFX 21 UI** / **Service & Security Layer** / **DAO + MySQL/MariaDB**).

Dự án được tái thiết kế hoàn toàn từ bản web cũ (Java Servlet + Tomcat) thành ứng dụng desktop gốc trong thư mục `cinema-desktop/` (bản web cũ trong `cinema-booking-system/` được giữ nguyên không chỉnh sửa). Toàn bộ thao tác dữ liệu chạy bất đồng bộ ở luồng nền (`AsyncTask`), transaction và kiểm tra phân quyền đặt ở tầng **Service** (không chỉ ẩn nút ở UI), xử lý lỗi rõ ràng và hỗ trợ đầy đủ tiếng Việt có dấu.

### Tính năng chính cho Khách hàng (`CUSTOMER` / `VIP_CUSTOMER`)
- **Xác thực & Tài khoản:** Đăng nhập, đăng ký tài khoản mới (tên đăng nhập ≥ 5 ký tự, mật khẩu 8–100 ký tự, email hợp lệ và không trùng, băm mật khẩu bằng **PBKDF2**), sửa hồ sơ, đổi mật khẩu, đăng xuất.
- **Khám phá phim & Lịch chiếu:** Lưới poster sắc nét (8 ảnh poster gốc đóng gói sẵn offline, không cần internet); tìm theo tên; lọc theo thể loại, phân loại độ tuổi (`P`, `K`, `T13`, `T16`, `T18`) và ngày chiếu; xem chi tiết phim, điểm sao trung bình, đánh giá của khán giả; chọn ngày → rạp → suất chiếu (hiển thị đầy đủ ngày, giờ, rạp, phòng, loại màn hình, giá cơ bản và số ghế trống).
- **Luồng đặt vé & Thanh toán trọn vẹn:**
  - Sơ đồ ghế tương tác trực quan có màn hình cong, chữ hàng (`A`–`H`), số ghế (`1`–`10`), màu phân biệt rõ ràng: **Trống (Thường)**, **VIP (+25.000 ₫)**, **Đang chọn**, **Đang giữ**, **Đã bán**, **Hỏng / Bảo trì**.
  - Chọn loại vé riêng cho từng ghế: **Người lớn (`×1.0`)**, **Trẻ em (`×0.7`)**, **Người cao tuổi (`×0.8`)**.
  - Chọn thêm bắp nước & combo (kiểm soát tồn kho không âm trong cùng transaction).
  - Áp dụng mã khuyến mãi (**chỉ giảm trên tiền vé, không giảm bắp nước**; dùng được đến hết ngày hết hạn và đang bật).
  - **Giữ ghế tạm thời (`PENDING`):** Giữ ghế 5 phút có đồng hồ đếm ngược; quá hạn tự động chuyển `EXPIRED`, nhả ghế và hoàn trả tồn kho bắp nước.
  - **Thanh toán (`PAID`):** Hỗ trợ các phương thức mô phỏng (`VNPAY`, `MoMo`, `Chuyển khoản ngân hàng`), khóa hàng chống thanh toán hai lần, sinh mã vé QR riêng cho từng ghế và lưu vé/hóa đơn **PDF nhúng font tiếng Việt (`NotoSans`)**.
- **Vé của tôi & Đánh giá:** Xem lịch sử đơn vé, mở lại chi tiết & mã QR/PDF, thanh toán đơn đang chờ, hủy/hoàn vé (vé `PAID` được hoàn khi còn ≥ 2 giờ trước giờ chiếu và chưa soát cổng — tự động trả ghế và tồn kho), đánh giá 1–5 sao cho phim đã mua vé thanh toán và đã chiếu (mỗi phim một đánh giá).

### Tính năng chính cho Nhân viên quầy (`STAFF`)
- **Bán vé tại quầy (POS):** Chọn ngày, suất chiếu, ghế, bắp nước cho khách vãng lai (tên/SĐT không bắt buộc); hỗ trợ **Tiền mặt (`CASH` — chỉ dành cho quầy, nhập tiền khách đưa và tự tính tiền thối)** hoặc 3 phương thức mô phỏng; xuất vé PDF ngay tại quầy.
- **Soát vé (Check-in):** Nhập mã vé hoặc dùng máy quét QR kiểu bàn phím (nhấn Enter tự soát); báo rõ trạng thái **Hợp lệ** / **Đã dùng** / **Sai ngày chiếu** / **Đã hủy, hoàn tiền, hết hạn** / **Không tìm thấy**; hiển thị lịch sử soát vé gần đây.
- **Tra cứu đơn:** Tìm nhanh theo mã đơn, tên đăng nhập, SĐT hoặc tên khách; lọc theo khoảng ngày và trạng thái; in lại vé PDF; hủy/hoàn vé theo quy định nghiệp vụ.

### Tính năng chính cho Quản trị viên (`ADMIN`)
- **Tổng quan (Dashboard):** Thống kê theo khoảng ngày tùy chọn (Tổng doanh thu, Số vé đã bán, Tỷ lệ lấp đầy ghế, Phim bán chạy nhất), biểu đồ cột doanh thu theo ngày và bảng Top phim bán chạy.
- **Quản lý danh mục toàn diện (CRUD, tìm kiếm, ngừng hoạt động/kích hoạt có xác nhận):**
  - **Phim:** Thêm/sửa/ngừng chiếu, chọn nhiều thể loại, chọn ảnh poster từ máy hoặc chọn nhanh poster đóng gói sẵn kèm xem trước.
  - **Thể loại:** Thêm/sửa/ngừng hoạt động, tìm kiếm.
  - **Rạp & phòng:** 4 tab quản lý **Thành phố**, **Rạp chiếu**, **Phòng chiếu** (`STANDARD` / `IMAX` / `THREE_D` / `DOLBY`), và **Thiết kế sơ đồ ghế** (tùy chỉnh số hàng, số ghế, hàng VIP, nhấn trực tiếp để đánh dấu ghế hỏng/sửa xong hoặc đổi loại Thường ↔ VIP).
  - **Suất chiếu:** Lọc theo ngày/rạp/phòng/phim; tự sinh sơ đồ ghế khi tạo; **chống trùng giờ** trong cùng phòng với khoảng `[bắt đầu, bắt đầu + thời lượng + 15 phút dọn phòng]`.
  - **Bắp nước:** Quản lý danh mục món, size, đơn giá, tồn kho.
  - **Khuyến mãi:** Mã giảm giá, phần trăm (1–100%), ngày hết hạn, bật/tắt.
  - **Nhân viên:** Hồ sơ nhân viên, rạp làm việc, tùy chọn tạo kèm tài khoản đăng nhập `STAFF`.
  - **Người dùng:** Tìm kiếm, lọc vai trò, đổi vai trò (`CUSTOMER`, `VIP_CUSTOMER`, `STAFF`, `ADMIN`), khóa/mở tài khoản, đặt lại mật khẩu.
  - **Đơn vé & thanh toán:** Lọc theo ngày/trạng thái/từ khóa, xem chi tiết, in vé PDF, hủy/hoàn tiền.
  - **Đánh giá:** Lọc theo phim/trạng thái, ẩn/hiện nhận xét của khách hàng.
- **Báo cáo & Xuất file:** Doanh thu **Theo ngày**, **Theo phim (tiền vé)**, **Theo rạp (tiền vé)**; xuất **Excel (`.xlsx`)** nhiều sheet qua Apache POI và **PDF (`.pdf`)** tiếng Việt qua OpenPDF.
- **Cài đặt (FXML):** Kiểm tra/lưu cấu hình kết nối MySQL và kết nối lại ngay trong app, chuyển đổi giao diện **Tối / Sáng**, và nút **Nạp lại dữ liệu demo** (có hộp thoại cảnh báo xác nhận).

### Giao diện & Xử lý lỗi nâng cao
- Phong cách rạp phim hiện đại (nền tối mặc định, có nút chuyển nhanh chế độ sáng), thẻ poster bo góc, chuyển màn hình mượt (`fadeIn`), cửa sổ tối thiểu `1280×720` co giãn tốt.
- Thông báo nổi (`toast`), trạng thái đang tải, trạng thái rỗng, báo lỗi ngay tại ô nhập, hộp xác nhận trước khi xóa/ngừng hoạt động.
- Định dạng tiền tệ thống nhất kiểu Việt Nam (`85.000 ₫`, `225.500 ₫`), ngày `dd/MM/yyyy`.

---

## 2. Công nghệ sử dụng (Tech Stack)

| Thành phần | Công nghệ / Thư viện |
|---|---|
| **Ngôn ngữ & Build** | Java 17 (tương thích chạy JDK 17/21), Apache Maven 3.9+ |
| **Giao diện Desktop** | JavaFX 21.0.5 (`controls`, `fxml`, `graphics`, `swing`), CSS tùy biến (`cinema.css`) |
| **Theme & Biểu tượng** | AtlantaFX 2.0.1 (`PrimerDark` / `PrimerLight`), Ikonli 12.3.1 (`FontAwesome5`) |
| **Cơ sở dữ liệu & Pool** | MySQL 8.0+ / MariaDB 10.4+ (InnoDB, `utf8mb4`), JDBC `PreparedStatement`, `mysql-connector-j` 8.4.0, HikariCP 5.1.0 |
| **Bảo mật** | Băm mật khẩu PBKDF2 (`PasswordUtil`), kiểm tra quyền tập trung tại tầng Service (`AuthorizationService`) |
| **Mã QR & Xuất file** | ZXing 3.5.3 (QR PNG), OpenPDF 2.0.3 (PDF vé/báo cáo nhúng `NotoSans-Regular/Bold.ttf`), Apache POI 5.3.0 (Excel `.xlsx`) |
| **Logging & Kiểm thử** | SLF4J 2.0.16 + Logback 1.5.12, JUnit 5.11.3 |
| **Đóng gói Windows** | `jpackage --type app-image` (`package-windows.bat` tạo thư mục chứa `CinemaDesktop.exe`) |

---

## 3. Cấu trúc thư mục (Project Structure)

```text
cinema-desktop/
├── pom.xml                                      # Cấu hình Maven, dependencies & plugins (JavaFX, Jar, Dependency)
├── config.example.properties                    # Mẫu cấu hình kết nối DB & giao diện mặc định
├── config.properties                            # Cấu hình cục bộ (đã loại trong .gitignore)
├── package-windows.bat                          # Script đóng gói ứng dụng thành CinemaDesktop.exe
├── README.md                                    # Tài liệu tổng quan dự án & kịch bản demo
├── PROGRESS.md                                  # Nhật ký tiến độ hoàn thành 8 giai đoạn & 10 lỗi đã sửa
├── docs/                                        # Ảnh chụp màn hình thực tế phục vụ hướng dẫn & demo
│   ├── 01-login.png
│   ├── 02-customer-movies.png
│   ├── 03-seat-booking.png
│   ├── 04-staff-pos.png
│   ├── 05-staff-checkin.png
│   ├── 06-admin-dashboard.png
│   ├── 07-admin-reports.png
│   └── 08-admin-cinemas.png
└── src/
    ├── main/
    │   ├── java/com/cinema/
    │   │   ├── app/                             # Entry points (Launcher, MainApp, AppServices)
    │   │   ├── model/                           # Entities & Enums (MovieRating P/K/T13/T16/T18, BookingStatus, UserRole...)
    │   │   ├── dao/                             # JDBC PreparedStatement DAOs (không nuốt exception, FOR UPDATE locking)
    │   │   ├── security/                        # PasswordUtil (PBKDF2), AuthorizationService, SessionContext
    │   │   ├── service/                         # Tầng nghiệp vụ & transaction (PricingService, BookingService, ShowtimeService,
    │   │   │                                    # CheckInService, AuthService, MovieService, ReviewService, CatalogService,
    │   │   │                                    # ReportService, DatabaseSeedService)
    │   │   ├── util/                            # AppConfig, DatabaseManager, AsyncTask, FormatUtil, QrCodeUtil,
    │   │   │                                    # PdfExportUtil, ExcelExportUtil, PosterLoader, Exceptions
    │   │   └── ui/
    │   │       ├── AuthView.java                # Đăng nhập / Đăng ký (có nút điền nhanh demo)
    │   │       ├── DbConfigView.java            # Màn hình nhập lại cấu hình DB khi không kết nối được
    │   │       ├── MainShellView.java           # Khung ứng dụng chính & menu trái theo vai trò
    │   │       ├── AccountView.java             # Hồ sơ cá nhân & đổi mật khẩu
    │   │       ├── UiHelper.java                # Toast, badge, dialog xác nhận, loading/empty state
    │   │       ├── customer/                    # MoviesView, MovieDetailView, SeatMapPane, BookingFlowView,
    │   │       │                                # MyBookingsView, TicketReceiptDialog
    │   │       ├── staff/                       # PosView, CheckInView, OrderLookupView
    │   │       └── admin/                       # 13 màn hình quản trị (Dashboard, Movies, Genres, Cinemas, Showtimes,
    │   │                                        # Food, Promotions, Staff, Users, Bookings, Reviews, Reports, Settings)
    │   └── resources/
    │       ├── css/cinema.css                   # Theme rạp phim Dark/Light mở rộng từ AtlantaFX
    │       ├── db/schema.sql                    # Schema MySQL/MariaDB 19 bảng chuẩn hóa
    │       ├── fonts/                           # NotoSans-Regular.ttf & NotoSans-Bold.ttf (hiển thị tiếng Việt PDF)
    │       ├── fxml/admin_settings.fxml         # Giao diện màn hình Cài đặt quản trị
    │       ├── images/posters/                  # 8 poster PNG đóng gói sẵn chạy offline
    │       └── logback.xml                      # Cấu hình log SLF4J/Logback
    └── test/java/com/cinema/service/
        ├── PricingServiceTest.java              # Unit test tính giá, VIP 25k, GIAM10, phân loại phim
        └── CinemaIntegrationTest.java           # 10 integration test trên DB `cinema_desktop_test`
```

---

## 4. Hướng dẫn cài đặt & Khởi chạy

### Yêu cầu môi trường
- **JDK 17 trở lên** (đã kiểm chứng trên Eclipse Temurin JDK 21, biên dịch `--release 17`).
- **Apache Maven 3.9+**.
- **MySQL 8.0+** hoặc **MariaDB 10.4+** đang chạy tại cổng `3306` (đã kiểm chứng trên MariaDB 10.4.32).

### Cấu hình kết nối DB (`config.properties`)
Sao chép `config.example.properties` thành `config.properties` (không commit `config.properties`):

```properties
db.url=jdbc:mysql://localhost:3306/cinema_desktop?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8
db.user=root
db.password=
ui.theme=dark
```

- Các biến môi trường `CINEMA_DB_URL`, `CINEMA_DB_USER`, `CINEMA_DB_PASSWORD` (nếu thiết lập) sẽ được **ưu tiên** hơn file `config.properties`.
- **Lần chạy đầu tiên:** ứng dụng tự động tạo database `cinema_desktop`, chạy `schema.sql` (19 bảng) và tự động nạp dữ liệu demo tính theo ngày hiện tại. Nếu kết nối thất bại, ứng dụng hiện màn hình `DbConfigView` để kiểm tra và nhập lại thông số.

### Khởi chạy ứng dụng & Kiểm thử
```powershell
cd D:\pj2\cinema-desktop

# Chạy trực tiếp ứng dụng desktop
mvn clean javafx:run

# Chạy toàn bộ unit test & integration test (tự tạo/nạp cinema_desktop_test)
mvn clean test
```

### Đóng gói thành file `.exe` trên Windows
```bat
package-windows.bat
```
Thư mục ứng dụng độc lập được tạo tại:
```text
target\dist\CinemaDesktop\CinemaDesktop.exe
```

---

## 5. Tài khoản mẫu (Demo Accounts)

| Vai trò | Tên đăng nhập | Mật khẩu | Ghi chú |
|---|---|---|---|
| **Quản trị viên (`ADMIN`)** | `admin` | `admin1234` | Toàn quyền quản trị danh mục, suất chiếu, sơ đồ ghế, báo cáo Excel/PDF và cài đặt |
| **Nhân viên quầy (`STAFF`)** | `staff1` | `staff1234` | Liên kết hồ sơ nhân viên tại `Cinema Central`; bán vé tại quầy, soát vé, tra cứu đơn |
| **Khách hàng (`CUSTOMER`)** | `customer1` | `user1234` | Có 1 đơn đã thanh toán *The Grand Adventure* hôm qua (để test đánh giá) và vé `DEMO-CHECKIN` hôm nay |
| **Khách hàng VIP (`VIP_CUSTOMER`)** | `customer2` | `user1234` | Quyền sử dụng tương đương khách hàng |

> Màn hình đăng nhập tích hợp sẵn 3 nút điền nhanh: **Khách**, **Nhân viên**, **Admin**.

![Màn hình đăng nhập](docs/01-login.png)

---

## 6. Demo nghiệp vụ & Thanh toán

### 6.1. Dữ liệu demo chuẩn & Bảng phương thức / khuyến mãi

> **Cảnh báo bảo mật:** Các phương thức **`VNPAY`**, **`MoMo`** và **`Chuyển khoản ngân hàng`** là **thanh toán mô phỏng** phục vụ kiểm thử nội bộ (được ghi rõ trên màn hình). Không nhập thông tin thẻ hoặc tài khoản ngân hàng thật. Mật khẩu người dùng được băm bằng PBKDF2 kèm salt ngẫu nhiên.

| Phương thức | Phạm vi sử dụng | Hành vi hệ thống |
|---|---|---|
| **`CASH`** (Tiền mặt) | **Chỉ tại quầy (`STAFF` / `ADMIN`)** | Yêu cầu nhập `tiền khách đưa ≥ tổng tiền`, tự động tính `tiền thối` và lưu giao dịch |
| **`VNPAY`** (Mô phỏng) | Online & Tại quầy | Ghi nhận giao dịch mã `SIM-...`, chuyển đơn sang `PAID` trong transaction |
| **`MOMO`** (Mô phỏng) | Online & Tại quầy | Ghi nhận giao dịch mã `SIM-...`, chuyển đơn sang `PAID` trong transaction |
| **`BANKING`** (Mô phỏng) | Online & Tại quầy | Ghi nhận giao dịch mã `SIM-...`, chuyển đơn sang `PAID` trong transaction |

| Dữ liệu neo cố định (tính theo ngày hiện tại) | Giá trị / Trạng thái |
|---|---|
| **Suất chiếu demo** | **Cyber Horizon 2099** (140 phút, `T16`) • **ngày mai 19:00** • **Cinema Central — Screen 01** • giá cơ bản **`100.000 ₫`** • chưa bán ghế nào; không có suất khác từ 19:00–22:00 |
| **Bắp rang** | Size `S`: `35.000 ₫` / Size `M`: **`50.000 ₫`** / Size `L`: `65.000 ₫` (có tồn kho) |
| **Mã `GIAM10`** | Giảm **10% chỉ trên tiền vé**, còn hạn **30 ngày**, đang bật |
| **Mã `HETHAN`** | Giảm 20%, **đã hết hạn** (5 ngày trước) |
| **Mã vé `DEMO-CHECKIN`** | Đã thanh toán cho suất **hôm nay**, **chưa soát cổng** |
| **Đơn đánh giá của `customer1`** | Đã thanh toán cho **The Grand Adventure** suất **hôm qua** |

### 6.2. Kịch bản demo từng bước (10 luồng)

1. **Khám phá phim & Lọc lịch chiếu (Khách hàng):**
   - Đăng nhập `customer1` / `user1234` → ở menu trái chọn **Phim**.
   - Thử tìm theo tên, lọc thể loại, phân loại (`P/K/T13/T16/T18`) và ngày chiếu.
   - **Kết quả mong đợi:** Lưới 8 poster đóng gói sẵn hiển thị mượt, điểm sao đánh giá trung bình, đầy đủ badge phân loại tuổi không mất dữ liệu.

   ![Danh sách phim khách hàng](docs/02-customer-movies.png)

2. **Tính giá chuẩn `225.500 ₫` trên suất demo (Áp mã `GIAM10` vs `HETHAN`):**
   - Chọn **Cyber Horizon 2099** → ngày **ngày mai** → **Cinema Central** → suất **19:00 (Screen 01, 100.000 ₫)**.
   - Chọn ghế **A1** (Thường) loại **Người lớn** (`100.000 × 1.0 + 0 = 100.000 ₫`).
   - Chọn ghế **D1** (VIP, phụ thu `25.000 ₫`) loại **Trẻ em** (`100.000 × 0.7 + 25.000 = 95.000 ₫`).
   - Chọn thêm **1 Bắp rang (M)** (`50.000 ₫`).
   - Thử nhập **`HETHAN`** → nhấn **Áp dụng** → hệ thống báo mã đã hết hạn, giảm giá `0 ₫`.
   - Nhập **`GIAM10`** → nhấn **Áp dụng**.
   - **Kết quả mong đợi:** Tiền vé `195.000 ₫`, Giảm giá (10% **chỉ tiền vé**) `19.500 ₫`, Bắp nước `50.000 ₫`, **Tổng thanh toán = `225.500 ₫`**.

   ![Sơ đồ ghế và đặt vé](docs/03-seat-booking.png)

3. **Giữ ghế 5 phút (`PENDING`), thanh toán mô phỏng & xuất vé QR/PDF:**
   - Nhấn **Giữ ghế (5 phút)** → đồng hồ đếm ngược chạy từ `05:00`, ghế chuyển sang trạng thái `RESERVED` và tồn kho bắp nước bị trừ trong transaction.
   - Chọn phương thức mô phỏng (`VNPAY`, `MoMo`, hoặc `Chuyển khoản ngân hàng`) → xác nhận thanh toán.
   - **Kết quả mong đợi:** Đơn chuyển sang `PAID`, ghế chuyển `BOOKED`, hiển thị mã QR cho từng vé và nhấn **Lưu vé PDF** xuất được file PDF hiển thị chuẩn tiếng Việt. Kiểm tra trạng thái thanh toán nằm trong transaction có `FOR UPDATE`, **không thể thanh toán 2 lần**.

4. **Tự động hết hạn giữ chỗ (`EXPIRED`) & nhả ghế:**
   - Giữ một ghế kèm bắp nước nhưng không thanh toán; đợi hết `expires_at` (5 phút) để tác vụ nền `cinema-expiry-worker` (chạy mỗi 15 giây) hoặc truy vấn kiểm tra dọn dẹp chạy.
   - **Kết quả mong đợi:** Đơn tự động chuyển `EXPIRED`, ghế trả về `AVAILABLE` (nếu ghế hỏng vẫn giữ `UNDER_REPAIR`), tồn kho bắp nước được hoàn lại đầy đủ.

5. **Hai người cùng chọn một ghế (Chống double booking):**
   - Trong `CinemaIntegrationTest.concurrentBookingSameSeatOnlyOneSucceeds()`, 2 luồng đồng thời giữ cùng ghế `A2`.
   - **Kết quả mong đợi:** Đúng 1 người giữ ghế thành công, người còn lại nhận `ConflictException` và giao diện tự tải lại sơ đồ ghế.

6. **Hủy / Hoàn vé (`REFUNDED`) ≥ 2 giờ trước giờ chiếu & bán lại ghế cũ:**
   - Vào **Vé của tôi** → chọn đơn `PAID` cho suất ngày mai → nhấn hủy/hoàn vé.
   - **Kết quả mong đợi:** Đơn chuyển `REFUNDED`, tồn kho bắp nước hoàn lại, ghế về `AVAILABLE`, bản ghi vé cũ vẫn được lưu lịch sử với `active_seat_flag = NULL` để **khách khác đặt và mua lại đúng ghế đó thành công**.

7. **Đánh giá phim đã xem (1–5 sao, duy nhất theo cặp user + movie):**
   - Vào **Vé của tôi** hoặc chi tiết phim **The Grand Adventure** với tài khoản `customer1`.
   - **Kết quả mong đợi:** `customer1` gửi đánh giá thành công (gửi lần 2 bị chặn `ConflictException`). Tài khoản chưa có vé `PAID` cho suất đã chiếu (như `customer2`) không thể đánh giá.

8. **Bán vé tại quầy (`POS`) bằng tiền mặt & tính tiền thối:**
   - Đăng nhập `staff1` / `staff1234` → vào **Bán vé tại quầy**.
   - Chọn ngày, suất chiếu, chọn ghế, bắp nước, (tùy chọn) nhập tên/SĐT khách vãng lai, chọn **Tiền mặt**, nhập số tiền khách đưa lớn hơn tổng tiền.
   - **Kết quả mong đợi:** Tự động tính đúng tiền thối lại, lưu `staff_id` của `staff1` và `user_id = NULL` (khách vãng lai), xuất vé PDF thành công.

   ![Màn hình bán vé tại quầy](docs/04-staff-pos.png)

9. **Soát vé (`DEMO-CHECKIN`) & các trường hợp biên:**
   - Vào **Soát vé** → nhập (hoặc quét QR) **`DEMO-CHECKIN`** → nhấn **Soát vé**.
   - **Kết quả mong đợi:**
     - Lần 1: **VÉ HỢP LỆ — Mời khách vào rạp!** (`checked_in_at` được ghi nhận).
     - Lần 2: **Đã được soát trước đó** (`ALREADY_USED`).
     - Vé suất ngày khác → **Sai ngày chiếu** (`WRONG_DATE`); vé đã hủy/hoàn → **Đã hủy/hoàn tiền** (`CANCELLED`).

   ![Màn hình soát vé](docs/05-staff-checkin.png)

10. **Quản trị toàn diện, chống trùng suất 15 phút & xuất báo cáo Excel/PDF:**
    - Đăng nhập `admin` / `admin1234`:
      - **Tổng quan:** Doanh thu, số vé, tỷ lệ lấp đầy, phim bán chạy, biểu đồ cột 30 ngày gần nhất.
      - **Rạp & phòng:** Quản lý thành phố, rạp, phòng chiếu và tab **Thiết kế sơ đồ ghế** (chỉnh hàng/cột, hàng VIP, đánh dấu ghế hỏng/sửa xong).
      - **Suất chiếu:** Thử tạo suất ở `Screen 01` ngày mai lúc `21:25` (nằm trong `[19:00, 19:00 + 140 + 15 = 21:35]`) → bị chặn do trùng giờ kèm 15 phút dọn phòng; tạo từ `21:35` trở đi → thành công.
      - **Báo cáo:** Xem doanh thu theo ngày / phim / rạp, nhấn **Xuất Excel (.xlsx)** và **Xuất PDF (.pdf)** tiếng Việt.
      - **Cài đặt** (`/fxml/admin_settings.fxml`): kiểm tra/lưu DB, đổi chế độ Tối/Sáng, hoặc **Nạp lại dữ liệu demo** (có xác nhận).

    ![Trang tổng quan quản trị](docs/06-admin-dashboard.png)

    ![Quản lý rạp và phòng](docs/08-admin-cinemas.png)

    ![Báo cáo doanh thu](docs/07-admin-reports.png)

### 6.3. Truy vấn SQL kiểm chứng và lệnh chạy test

```sql
USE cinema_desktop;

SELECT id, booking_code, payment_status, ticket_subtotal, discount_amount,
       food_subtotal, total_amount, user_id, staff_id, expires_at, booked_at
FROM bookings
ORDER BY id DESC
LIMIT 20;

SELECT ticket_code, booking_id, showtime_seat_id, ticket_type,
       price, checked_in_at, active_seat_flag
FROM tickets
ORDER BY id DESC
LIMIT 20;

SELECT id, booking_id, amount, method, transaction_id,
       cash_received, change_amount, payment_date
FROM payments
ORDER BY id DESC
LIMIT 20;

SELECT st.id, m.title, c.name AS cinema, t.name AS theater,
       st.start_time, st.end_time, st.base_price,
       SUM(CASE WHEN ss.status = 'AVAILABLE' THEN 1 ELSE 0 END) AS available_seats
FROM showtimes st
JOIN movies m ON m.id = st.movie_id
JOIN theaters t ON t.id = st.theater_id
JOIN cinemas c ON c.id = t.cinema_id
JOIN showtime_seats ss ON ss.showtime_id = st.id
WHERE DATE(st.start_time) = DATE_ADD(CURDATE(), INTERVAL 1 DAY)
  AND t.name = 'Screen 01'
GROUP BY st.id, m.title, c.name, t.name, st.start_time, st.end_time, st.base_price
ORDER BY st.start_time;
```

Chạy bộ test JUnit 5 (4 unit test `PricingServiceTest` + 10 integration test `CinemaIntegrationTest` trên DB `cinema_desktop_test`):
```powershell
mvn clean test
```
Kết quả kiểm chứng gần nhất: **`Tests run: 14, Failures: 0, Errors: 0, Skipped: 0`**.

### 6.4. Xử lý sự cố thường gặp
- **Không kết nối được MySQL/MariaDB khi mở app:** Đảm bảo dịch vụ MySQL/MariaDB đang chạy trên cổng `3306`. Trên màn hình `DbConfigView` hiện ra tự động, kiểm tra `db.url`, `db.user`, `db.password` rồi nhấn thử lại; hoặc cập nhật `config.properties` / biến môi trường `CINEMA_DB_*`.
- **Lệnh `mvn` chưa nhận trên PowerShell:** Thêm thư mục `bin` của Apache Maven 3.9+ vào `PATH`, hoặc chạy script `package-windows.bat` (script tự dò `mvn` trong `.m2\wrapper\dists` nếu có sẵn).
- **Lỗi khóa file khi chạy `package-windows.bat`:** Đóng ứng dụng `CinemaDesktop.exe` đang mở trước khi chạy lại để `jpackage` xóa và ghi mới thư mục `target\dist\CinemaDesktop`.
- **Muốn đưa dữ liệu về đúng trạng thái demo ban đầu:** Đăng nhập `admin` → vào **Cài đặt** → nhấn **Nạp lại dữ liệu demo** và xác nhận trong hộp thoại cảnh báo.
- **Khởi động trên database hoàn toàn trống:** Chỉ cần tạo mới hoặc xóa DB `cinema_desktop` cũ; lần chạy tiếp theo app sẽ tự tạo lại DB, chạy `schema.sql` và nạp đầy đủ dữ liệu demo theo ngày hiện tại.
