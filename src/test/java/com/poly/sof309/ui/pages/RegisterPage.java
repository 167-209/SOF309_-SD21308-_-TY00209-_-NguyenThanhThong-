package com.poly.sof309.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * =========================================================================
 * [Y4] PAGE OBJECT MODEL (POM) CHO TRANG TẠO TÀI KHOẢN NHÂN VIÊN
 * Khớp locator thực tế của WEB-INF/views/admin/account-form.jsp (/accounts?action=new).
 * Sử dụng WebDriverWait, tuyệt đối không dùng Thread.sleep().
 * =========================================================================
 */
public class RegisterPage {

    private final WebDriver driver;
    private final WebDriverWait wait;

    // ── Locators khớp với account-form.jsp ──
    private final By txtUsername        = By.id("username");
    private final By txtPassword        = By.id("password");
    private final By txtConfirmPassword = By.id("confirmPw");
    private final By txtFullName        = By.id("fullName");
    private final By txtPhone           = By.id("phone");
    private final By txtCitizenId       = By.id("citizenId");
    private final By txtEmail           = By.id("email");
    private final By ddlRoleTrigger     = By.cssSelector("#cddRoleId .cdd-btn");
    private final By btnSaveAndSchedule = By.id("submitBtn");
    private final By btnSaveAndMore     = By.id("submitBtnMore");
    private final By errBlock           = By.cssSelector(".err-block");
    private final By toastBanner        = By.id("toast");

    public RegisterPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    public void open(String baseUrl) {
        driver.get(baseUrl + "/accounts?action=new");
        wait.until(ExpectedConditions.visibilityOfElementLocated(txtUsername));
    }

    public void enterUsername(String username) {
        type(txtUsername, username);
    }

    public void selectRole(int roleId) {
        wait.until(ExpectedConditions.elementToBeClickable(ddlRoleTrigger)).click();
        By opt = By.cssSelector("#cddRoleId .cdd-opt[data-val='" + roleId + "']");
        wait.until(ExpectedConditions.elementToBeClickable(opt)).click();
    }

    public void enterPassword(String password) {
        type(txtPassword, password);
    }

    public void enterConfirmPassword(String confirmPassword) {
        type(txtConfirmPassword, confirmPassword);
    }

    public void enterFullName(String fullName) {
        type(txtFullName, fullName);
    }

    public void enterPhone(String phone) {
        type(txtPhone, phone);
    }

    public void enterCitizenId(String citizenId) {
        type(txtCitizenId, citizenId);
    }

    public void enterEmail(String email) {
        type(txtEmail, email);
    }

    public void register(String username, String password, String confirmPassword,
                         String fullName, String email, String phone) {
        if (username != null)        enterUsername(username);
        if (password != null)        enterPassword(password);
        if (confirmPassword != null) enterConfirmPassword(confirmPassword);
        if (fullName != null)        enterFullName(fullName);
        if (email != null)           enterEmail(email);
        if (phone != null)           enterPhone(phone);
        clickSubmitAndMore();
    }

    public void clickSubmitAndSchedule() {
        wait.until(ExpectedConditions.elementToBeClickable(btnSaveAndSchedule)).click();
    }

    public void clickSubmitAndMore() {
        wait.until(ExpectedConditions.elementToBeClickable(btnSaveAndMore)).click();
    }

    public String getErrorMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(errBlock)).getText();
    }

    public String getToastMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(toastBanner)).getText();
    }

    private void type(By locator, String value) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        el.clear();
        el.sendKeys(value);
    }
}