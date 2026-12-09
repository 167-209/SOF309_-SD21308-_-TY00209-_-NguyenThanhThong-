package com.poly.sof309.ui.tests;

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
 * [Y4] KỊCH BẢN SELENIUM UI TEST ĐĂNG NHẬP ADMIN
 * Hỗ trợ chạy giao diện (Local) và Headless (GitHub Actions).
 * =========================================================================
 */
public class LoginTest {
    private WebDriver driver;
    private WebDriverWait wait;
    private LoginPage loginPage;
    private final String BASE_URL = System.getProperty("baseUrl", "http://localhost:8080/MediCare") + "/login";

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
    }

    @AfterEach
    public void tearDown() {
        if (driver != null) {
            driver.quit();
        }
    }

    @Test
    @DisplayName("TC_UI_AUTH_01: Đăng nhập Admin thành công chuyển hướng về /dashboard")
    @Disabled("Bỏ @Disabled khi đã khởi động Tomcat ở http://localhost:8080/MediCare để chạy thật")
    public void testLoginSuccessUI() {
        driver.get(BASE_URL);
        loginPage.login("admin", "Admin@123");
        wait.until(ExpectedConditions.urlContains("/dashboard"));
        Assertions.assertTrue(driver.getCurrentUrl().contains("/dashboard"),
                "Sau khi đăng nhập Admin thành công phải chuyển về /dashboard");
    }

    @Test
    @DisplayName("TC_UI_AUTH_02: Đăng nhập sai mật khẩu hiển thị thông báo lỗi trên giao diện")
    @Disabled("Bỏ @Disabled khi đã khởi động Tomcat ở http://localhost:8080/MediCare để chạy thật")
    public void testLoginWrongPasswordUI() {
        driver.get(BASE_URL);
        loginPage.login("admin", "SaiMatKhau999");
        String err = loginPage.getErrorMessage();
        Assertions.assertFalse(err.isBlank(), "Phải hiển thị thông báo lỗi khi sai mật khẩu");
    }
}