package com.poly.sof309.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/**
 * =========================================================================
 * [Y4] PAGE OBJECT MODEL (POM) CHO MODULE QUẢN LÝ KHÁCH HÀNG
 * Bao phủ:
 *   - WEB-INF/views/admin/customer-list.jsp
 *   - WEB-INF/views/admin/customer-form.jsp
 *   - WEB-INF/views/admin/customer-detail.jsp
 * =========================================================================
 */
public class CustomerPage {

    private final WebDriver driver;
    private final WebDriverWait wait;

    // ── Locators trên customer-list.jsp ──
    private final By btnAddCustomer = By.cssSelector("a.btn-primary[href*='action=new']");
    private final By txtSearch      = By.id("searchInput");
    private final By tblCustomers   = By.id("custTable");
    private final By toastBanner    = By.id("toast");

    // ── Locators trên customer-form.jsp ──
    private final By txtCustomerName = By.name("customerName");
    private final By txtPhone        = By.name("phone");
    private final By txtEmail        = By.name("email");
    private final By txtDateOfBirth  = By.name("dateOfBirth");
    private final By txtAddress      = By.name("address");
    private final By txtNationalId   = By.name("nationalId");
    private final By txtOccupation   = By.name("occupation");
    private final By btnSave         = By.cssSelector("button.btn-save");
    private final By errorBox        = By.cssSelector(".error-box");

    // ── Locators trên customer-detail.jsp ──
    private final By btnEditDetail   = By.cssSelector("a.btn-edit");

    public CustomerPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    public void openList(String baseUrl) {
        driver.get(baseUrl + "/customers");
        wait.until(ExpectedConditions.visibilityOfElementLocated(tblCustomers));
    }

    public void clickAddNew() {
        wait.until(ExpectedConditions.elementToBeClickable(btnAddCustomer)).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(txtCustomerName));
    }

    public void fillCustomerForm(String name, String phone, String email,
                                 String dob, String address) {
        type(txtCustomerName, name);
        if (phone != null)   type(txtPhone, phone);
        if (email != null)   type(txtEmail, email);
        if (dob != null)     type(txtDateOfBirth, dob);
        if (address != null) type(txtAddress, address);
    }

    public void fillExtraInfo(String nationalId, String occupation) {
        if (nationalId != null) type(txtNationalId, nationalId);
        if (occupation != null) type(txtOccupation, occupation);
    }

    public void clickSave() {
        wait.until(ExpectedConditions.elementToBeClickable(btnSave)).click();
    }

    public void searchCustomer(String keyword) {
        WebElement input = wait.until(ExpectedConditions.visibilityOfElementLocated(txtSearch));
        input.clear();
        input.sendKeys(keyword);
    }

    public boolean isCustomerDisplayedInTable(String keyword) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(tblCustomers));
        List<WebElement> rows = driver.findElements(By.cssSelector("#custTable tr[data-name]"));
        String lower = keyword.toLowerCase();
        return rows.stream().anyMatch(r -> r.isDisplayed()
                && r.getText().toLowerCase().contains(lower));
    }

    public void openFirstMatchingCustomerDetail(String keyword) {
        searchCustomer(keyword);
        By rowLocator = By.cssSelector("#custTable tr[data-name]");
        wait.until(ExpectedConditions.visibilityOfElementLocated(rowLocator));
        List<WebElement> rows = driver.findElements(rowLocator);
        for (WebElement row : rows) {
            if (row.isDisplayed() && row.getText().toLowerCase().contains(keyword.toLowerCase())) {
                row.click();
                wait.until(ExpectedConditions.elementToBeClickable(btnEditDetail));
                return;
            }
        }
        throw new IllegalStateException("Không tìm thấy khách hàng chứa từ khóa: " + keyword);
    }

    public void clickEditFromDetail() {
        wait.until(ExpectedConditions.elementToBeClickable(btnEditDetail)).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(txtCustomerName));
    }

    public String getToastMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(toastBanner)).getText();
    }

    public String getFormErrorMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(errorBox)).getText();
    }

    private void type(By locator, String value) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        el.clear();
        el.sendKeys(value);
    }
}