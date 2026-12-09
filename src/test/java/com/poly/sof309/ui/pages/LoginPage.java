package com.poly.sof309.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/**
 * =========================================================================
 * [Y4] PAGE OBJECT MODEL (POM) CHO TRANG ĐĂNG NHẬP ADMIN (login.jsp)
 * Khớp locator thực tế của MediCare và dùng WebDriverWait (không Thread.sleep).
 * =========================================================================
 */
public class LoginPage {
    private final WebDriver driver;
    private final WebDriverWait wait;

    // Locator khớp với WEB-INF/views/login.jsp
    private final By txtUsername     = By.name("username");
    private final By txtPassword     = By.id("pw");
    private final By btnLogin        = By.cssSelector("button.btn-submit");
    private final By lblErrorMessage = By.cssSelector(".err-box");

    public LoginPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    public void enterUsername(String username) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(txtUsername));
        el.clear();
        el.sendKeys(username);
    }

    public void enterPassword(String password) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(txtPassword));
        el.clear();
        el.sendKeys(password);
    }

    public void clickLogin() {
        WebElement btn = wait.until(ExpectedConditions.elementToBeClickable(btnLogin));
        btn.click();
    }

    public void login(String username, String password) {
        enterUsername(username);
        enterPassword(password);
        clickLogin();
    }

    public String getErrorMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(lblErrorMessage)).getText();
    }
}