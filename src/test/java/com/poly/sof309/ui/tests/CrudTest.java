package com.poly.sof309.ui.tests;

import com.poly.sof309.ui.pages.CustomerPage;
import com.poly.sof309.ui.pages.LoginPage;
import org.junit.jupiter.api.*;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * =========================================================================
 * [Y4] KỊCH BẢN SELENIUM CRUD TEST - QUẢN LÝ KHÁCH HÀNG (/customers)
 * Tuân thủ Page Object Model (LoginPage + CustomerPage) và WebDriverWait.
 * Hỗ trợ Local UI và Headless CI (GitHub Actions).
 * =========================================================================
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class CrudTest {

    private WebDriver driver;
    private WebDriverWait wait;
    private LoginPage loginPage;
    private CustomerPage customerPage;

    private final String BASE_URL   = System.getProperty("baseUrl", "http://localhost:8080/MediCare");
    private final String ADMIN_USER = System.getProperty("adminUser", "admin");
    private final String ADMIN_PASS = System.getProperty("adminPass", "Admin@123");

    @BeforeEach
    public void setUp() {
        ChromeOptions options = new ChromeOptions();
        if (Boolean.parseBoolean(System.getenv("CI"))) {
            options.addArguments("--headless=new");
            options.addArguments("--no-sandbox");
            options.addArguments("--disable-dev-shm-usage");
        }

        driver = new ChromeDriver(options);
        driver.manage().window().maximize();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        loginPage = new LoginPage(driver);
        customerPage = new CustomerPage(driver);
    }

    @AfterEach
    public void tearDown() {
        if (driver != null) {
            driver.quit();
        }
    }

    private void loginAsAdmin() {
        driver.get(BASE_URL + "/login");
        loginPage.login(ADMIN_USER, ADMIN_PASS);
        wait.until(ExpectedConditions.urlContains("/dashboard"));
    }

    @Test
    @Order(1)
    @DisplayName("TC_CRUD_01: Thêm mới khách hàng hợp lệ hiển thị toast và dữ liệu trên bảng")
    @Disabled("Bỏ @Disabled khi đã khởi động Tomcat ở http://localhost:8080/MediCare để chạy thật")
    public void testCreateCustomerSuccess() {
        loginAsAdmin();

        String uniqueSuffix = String.valueOf(System.currentTimeMillis() % 1_000_000L);
        String custName = "Selenium Test " + uniqueSuffix;
        String phone = "098" + String.format("%07d", Long.parseLong(uniqueSuffix));

        customerPage.openList(BASE_URL);
        customerPage.clickAddNew();
        customerPage.fillCustomerForm(custName, phone, "khach" + uniqueSuffix + "@gmail.com",
                "1998-05-20", "123 Lê Lợi, Q1, TP.HCM");
        customerPage.clickSave();

        wait.until(ExpectedConditions.urlContains("msg=created"));
        Assertions.assertTrue(customerPage.getToastMessage().contains("Đã thêm khách hàng mới"),
                "Phải hiển thị toast xác nhận thêm khách hàng thành công");

        customerPage.searchCustomer(custName);
        Assertions.assertTrue(customerPage.isCustomerDisplayedInTable(custName),
                "Khách hàng vừa thêm phải hiển thị trong bảng danh sách");
    }

    @Test
    @Order(2)
    @DisplayName("TC_CRUD_02: Thêm mới khách hàng thất bại khi nhập ngày sinh ở tương lai")
    @Disabled("Bỏ @Disabled khi đã khởi động Tomcat ở http://localhost:8080/MediCare để chạy thật")
    public void testCreateCustomerInvalidDobShowsError() {
        loginAsAdmin();

        customerPage.openList(BASE_URL);
        customerPage.clickAddNew();
        customerPage.fillCustomerForm("Khách Ngày Sinh Sai", "", "", "2099-01-01", "Hà Nội");
        customerPage.clickSave();

        String errorText = customerPage.getFormErrorMessage();
        Assertions.assertTrue(errorText.contains("Ngày sinh không hợp lệ"),
                "Phải hiển thị lỗi validation khi ngày sinh ở tương lai");
    }

    @Test
    @Order(3)
    @DisplayName("TC_CRUD_03: Cập nhật thông tin khách hàng hiện có lưu thành công")
    @Disabled("Bỏ @Disabled khi đã khởi động Tomcat ở http://localhost:8080/MediCare để chạy thật")
    public void testUpdateCustomerSuccess() {
        loginAsAdmin();

        customerPage.openList(BASE_URL);
        customerPage.openFirstMatchingCustomerDetail("Selenium Test");
        customerPage.clickEditFromDetail();

        String updatedAddress = "456 Nguyễn Huệ, Q1 (Đã cập nhật)";
        customerPage.fillCustomerForm("Selenium Test Updated", null, null, null, updatedAddress);
        customerPage.clickSave();

        wait.until(ExpectedConditions.urlContains("msg=updated"));
        Assertions.assertTrue(customerPage.getToastMessage().contains("Đã cập nhật thông tin"),
                "Phải hiển thị toast xác nhận cập nhật thành công");
    }
}