package com.poly.sof309.ui.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

/**
 * =========================================================================
 * [Y4] PAGE OBJECT MODEL (POM) CHO QUẢN LÝ THUỐC / SẢN PHẨM
 * Khớp locator thực tế của:
 *   - WEB-INF/views/admin/medicine-list.jsp (/medicines)
 *   - WEB-INF/views/admin/medicine-form.jsp (/medicines?action=new|edit)
 * Sử dụng WebDriverWait, tuyệt đối không dùng Thread.sleep().
 * =========================================================================
 */
public class ProductPage {

    private final WebDriver driver;
    private final WebDriverWait wait;

    // ── Locators trên medicine-list.jsp ──
    private final By txtSearch    = By.id("searchInput");
    private final By btnFilter    = By.cssSelector("button.btn-filter");
    private final By btnAddNew    = By.cssSelector("button.btn-secondary");
    private final By tblMedicines = By.id("medTable");

    // ── Locators trên medicine-form.jsp ──
    private final By txtMedicineName   = By.name("medicineName");
    private final By txtGenericName    = By.name("genericName");
    private final By txtUnit           = By.name("unit");
    private final By selCategory       = By.id("categoryId");
    private final By selManufacturer   = By.id("manufacturerId");
    private final By txtBarcode        = By.name("barcode");
    private final By txtSellingPrice   = By.name("sellingPrice");
    private final By txtMinInventory   = By.name("minInventory");
    private final By txtExpiryAlert    = By.name("expiryAlertDays");
    private final By chkPrescription   = By.id("rxCheck");
    private final By btnSave           = By.cssSelector("button.btn-submit");
    private final By errBlock          = By.cssSelector(".err-block");

    public ProductPage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    public void openList(String baseUrl) {
        driver.get(baseUrl + "/medicines");
        wait.until(ExpectedConditions.visibilityOfElementLocated(tblMedicines));
    }

    public void openAddForm(String baseUrl) {
        driver.get(baseUrl + "/medicines?action=new");
        wait.until(ExpectedConditions.visibilityOfElementLocated(txtMedicineName));
    }

    public void clickAddNewOnList() {
        wait.until(ExpectedConditions.elementToBeClickable(btnAddNew)).click();
    }

    public void fillMedicineForm(String name, String genericName, String unit,
                                 String categoryText, String manufacturerText,
                                 String sellingPrice, String minInventory) {
        if (name != null)             type(txtMedicineName, name);
        if (genericName != null)      type(txtGenericName, genericName);
        if (unit != null)             type(txtUnit, unit);
        if (categoryText != null)     selectByVisibleText(selCategory, categoryText);
        if (manufacturerText != null) selectByVisibleText(selManufacturer, manufacturerText);
        if (sellingPrice != null)     type(txtSellingPrice, sellingPrice);
        if (minInventory != null)     type(txtMinInventory, minInventory);
    }

    public void enterBarcode(String barcode) {
        type(txtBarcode, barcode);
    }

    public void enterExpiryAlertDays(String days) {
        type(txtExpiryAlert, days);
    }

    public void setPrescriptionRequired(boolean required) {
        WebElement chk = wait.until(ExpectedConditions.elementToBeClickable(chkPrescription));
        if (chk.isSelected() != required) {
            chk.click();
        }
    }

    public void clickSave() {
        wait.until(ExpectedConditions.elementToBeClickable(btnSave)).click();
    }

    public void searchProduct(String keyword) {
        type(txtSearch, keyword);
        wait.until(ExpectedConditions.elementToBeClickable(btnFilter)).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(tblMedicines));
    }

    public boolean isProductDisplayedInTable(String productName) {
        wait.until(ExpectedConditions.visibilityOfElementLocated(tblMedicines));
        List<WebElement> rows = driver.findElements(By.cssSelector("#medTable tr"));
        String lower = productName.toLowerCase();
        return rows.stream().anyMatch(r -> r.isDisplayed()
                && r.getText().toLowerCase().contains(lower));
    }

    public String getErrorMessage() {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(errBlock)).getText();
    }

    private void type(By locator, String value) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        el.clear();
        el.sendKeys(value);
    }

    private void selectByVisibleText(By locator, String text) {
        WebElement el = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        new Select(el).selectByVisibleText(text);
    }
}