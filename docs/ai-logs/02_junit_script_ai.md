# Nhật ký AI - Thiết kế & Sinh mã Unit Test Controller (Y3)

## 1. Ngữ cảnh & Prompt gửi AI
- **Mục tiêu:** Viết bộ JUnit 5 Unit Test cho các Controller (`LoginServlet`, `LogoutServlet`, `ForgotPasswordServlet`, `CustomerServlet`, `AccountServlet`, `MedicineServlet`) và các Service/Util liên quan (`AccountService`, `FefoAllocatorService`, `SaleValidationService`, `ValidationUtil`, `PricingUtil`, `PasswordUtil`, `PasswordResetHelper`, `OtpUtil`) trong thư mục `src/test/java/com/poly/sof309/controllers/`.
- **Prompt sử dụng:**
  > *"Dựa trên mã nguồn Servlet và Service của dự án MediCare trong `main/java/com/medicare/`, hãy viết các class Unit Test `*ControllerTest.java` dùng JUnit 5 gọi trực tiếp code thật của Controller/Service (stub DAO qua interface và mock HttpServletRequest/HttpServletResponse không cần DB). Áp dụng đầy đủ `@ParameterizedTest` + `@CsvSource`, `assertThrows()`, và `@Timeout`."*

## 2. Kết quả & Điều chỉnh thủ công
- **Các class test đã tạo:**
  - `ServletTestSupport.java`: Helper tạo proxy `HttpServletRequest`, `HttpServletResponse`, `HttpSession`, inject stub DAO interface bằng reflection, và pre-populate thuộc tính `SidebarHelper` để tránh phụ thuộc SQL Server khi chạy test.
  - `AuthControllerTest.java`: Kiểm tra `LoginServlet`, `LogoutServlet`, `AuthFilter`, `PasswordUtil`, `ValidationUtil`.
  - `ForgotPasswordControllerTest.java`: Kiểm tra `ForgotPasswordServlet`, `PasswordResetHelper`, `OtpUtil`.
  - `CustomerControllerTest.java`: Kiểm tra `CustomerServlet`, `ValidationUtil.validateCustomer`, `ValidationUtil.normalizePhoneVN`.
  - `AccountControllerTest.java`: Kiểm tra `AccountServlet`, `AccountService`, `ValidationUtil.validateAccount`, `ValidationUtil.isValidPassword`.
  - `MedicineControllerTest.java`: Kiểm tra `MedicineServlet`, `PricingUtil`, `FefoAllocatorService`, `SaleValidationService`.
- **Lỗi phát hiện & đã sửa trong quá trình chạy:**
  - Cấu hình thêm `<sourceDirectory>main/java</sourceDirectory>` và `selenium-java` trong `pom.xml` để Maven biên dịch cả source web và UI test.
  - Loại bỏ UTF-8 BOM ở đầu các file `.java` để `javac` không báo lỗi `illegal character: '\ufeff'`.
  - Sửa assertion `maskEmail` khớp với logic thực tế của `PasswordResetHelper.maskEmail()` (giữ nguyên khi `at <= 3`, giữ 3 ký tự đầu + `***` + 2 ký tự cuối phần local khi `at > 3`).