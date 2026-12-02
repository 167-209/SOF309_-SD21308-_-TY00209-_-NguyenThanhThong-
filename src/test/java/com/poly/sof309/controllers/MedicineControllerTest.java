package com.poly.sof309.controllers;

import com.medicare.controller.admin.MedicineServlet;
import com.medicare.dao.interfaces.IBatchesDAO;
import com.medicare.entity.Account;
import com.medicare.entity.Batches;
import com.medicare.service.SaleLinePreview;
import com.medicare.service.SaleValidationService;
import com.medicare.service.warehouse.AllocationResult;
import com.medicare.service.warehouse.FefoAllocatorService;
import com.medicare.util.PricingUtil;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.poly.sof309.controllers.ServletTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * [Y3] Unit Test cho MedicineServlet, PricingUtil, FefoAllocatorService & SaleValidationService:
 *   - Ajax validation & phân quyền trong MedicineServlet
 *   - Routing GET/POST và bắt NumberFormatException khi tham số id sai
 *   - Tính toán giá & giảm giá theo bất biến tài chính (PricingUtil)
 *   - Thuật toán phân bổ lô FEFO và cảnh báo liệu trình (FefoAllocatorService / SaleValidationService)
 */
@Timeout(value = 2, unit = TimeUnit.SECONDS)
public class MedicineControllerTest {

    private MedicineServlet servlet;
    private List<Batches> stubBatches;
    private FefoAllocatorService fefoAllocator;
    private SaleValidationService saleValidationService;

    @BeforeEach
    void setUp() {
        servlet = new MedicineServlet();
        stubBatches = new ArrayList<>();

        IBatchesDAO batchesDAO = stubProxy(IBatchesDAO.class, (method, args) -> {
            if ("findByMedicine".equals(method.getName())) {
                return stubBatches;
            }
            return null;
        });

        fefoAllocator = new FefoAllocatorService(batchesDAO);
        saleValidationService = new SaleValidationService(fefoAllocator, batchesDAO);
    }

    @Test
    @DisplayName("TC_MED_01: POST /medicines với action không xác định phải redirect về /medicines")
    void testDoPostUnknownActionRedirectsList() throws ServletException, IOException {
        WebExchange ex = new WebExchange().withParam("action", "invalid-action");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/MediCare/medicines", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_MED_02: POST create-manufacturer-ajax khi tên NSX trống trả về JSON lỗi")
    void testCreateManufacturerAjaxEmptyName() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "create-manufacturer-ajax")
                .withParam("name", "   ");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("application/json;charset=UTF-8", ex.contentType);
        assertTrue(ex.responseBody().contains("\"ok\":false"));
        assertTrue(ex.responseBody().contains("Tên nhà sản xuất không được để trống!"));
    }

    @Test
    @DisplayName("TC_MED_03: POST create-po-ajax khi chưa đăng nhập trả về JSON lỗi chưa đăng nhập")
    void testCreatePoAjaxUnauthenticated() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "create-po-ajax")
                .withParam("supplierId", "1");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("{\"ok\":false,\"error\":\"Chưa đăng nhập!\"}", ex.responseBody());
    }

    @Test
    @DisplayName("TC_MED_04: POST create-po-ajax đã đăng nhập Admin nhưng thiếu supplierId trả JSON lỗi")
    void testCreatePoAjaxMissingSupplier() throws ServletException, IOException {
        Account admin = new Account();
        admin.setAccountId(1);
        admin.setRoleId(1);

        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", admin)
                .withParam("action", "create-po-ajax")
                .withParam("supplierId", " ");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("{\"ok\":false,\"error\":\"Vui lòng chọn nhà cung cấp!\"}", ex.responseBody());
    }

    @Test
    @DisplayName("TC_MED_05: GET /medicines?action=edit với id không hợp lệ ném NumberFormatException")
    void testDoGetEditInvalidIdThrows() {
        WebExchange ex = new WebExchange()
                .withParam("action", "edit")
                .withParam("id", "not-a-number");

        assertThrows(NumberFormatException.class,
                () -> invokeProtected(servlet, "doGet", ex.req, ex.resp));
    }

    @ParameterizedTest(name = "TC_MED_06[{index}]: subtotal={0}, rawDiscount={1} -> expectedDiscount={2}, expectedTotal={3}")
    @DisplayName("TC_MED_06: PricingUtil.settle kẹp discount vào [0, subtotal] đảm bảo total >= 0")
    @CsvSource({
            "100000, 20000, 20000, 80000",
            "100000, -5000, 0, 100000",
            "50000, 999999, 50000, 0",
            "0, 10000, 0, 0"
    })
    void testPricingSettleInvariants(long subtotal, long rawDiscount, long expectedDiscount, long expectedTotal) {
        PricingUtil.PriceResult r = PricingUtil.settle(
                BigDecimal.valueOf(subtotal), BigDecimal.valueOf(rawDiscount));
        assertEquals(BigDecimal.valueOf(expectedDiscount), r.discount);
        assertEquals(BigDecimal.valueOf(expectedTotal), r.total);
    }

    @ParameterizedTest(name = "TC_MED_07[{index}]: subtotal={0}, pct={1}% -> discount={2}, total={3}")
    @DisplayName("TC_MED_07: PricingUtil.calculateFinalTotal tính phần trăm và làm tròn HALF_UP")
    @CsvSource({
            "100000, 10, 10000, 90000",
            "200000, 100, 200000, 0",
            "150000, 0, 0, 150000",
            "99999, 50, 50000, 49999"
    })
    void testPricingPercentage(long subtotal, long pct, long expectedDiscount, long expectedTotal) {
        PricingUtil.PriceResult r = PricingUtil.calculateFinalTotal(
                BigDecimal.valueOf(subtotal),
                PricingUtil.DiscountType.PERCENTAGE,
                BigDecimal.valueOf(pct));
        assertEquals(BigDecimal.valueOf(expectedDiscount), r.discount);
        assertEquals(BigDecimal.valueOf(expectedTotal), r.total);
    }

    @Test
    @DisplayName("TC_MED_08: PricingUtil.calculateFinalTotal ném IllegalArgumentException khi giá trị âm hoặc > 100%")
    void testPricingInvalidInputsThrow() {
        assertThrows(IllegalArgumentException.class, () -> PricingUtil.calculateFinalTotal(
                BigDecimal.valueOf(-1), PricingUtil.DiscountType.PERCENTAGE, BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> PricingUtil.calculateFinalTotal(
                BigDecimal.valueOf(100_000), PricingUtil.DiscountType.PERCENTAGE, BigDecimal.valueOf(101)));
        assertThrows(IllegalArgumentException.class, () -> PricingUtil.calculateFinalTotal(
                BigDecimal.valueOf(100_000), PricingUtil.DiscountType.FIXED_AMOUNT, BigDecimal.valueOf(-500)));
    }

    @Test
    @DisplayName("TC_MED_09: FefoAllocatorService phân bổ từ lô gần hạn nhất và tính shortfall khi thiếu hàng")
    void testFefoAllocatorSplitsLotsAndComputesShortfall() {
        Batches lot1 = new Batches();
        lot1.setBatchId(101);
        lot1.setBatchNumber("LOT-NEAR");
        lot1.setExpiryDate(LocalDate.now().plusDays(15));
        lot1.setCurrentQuantity(5);

        Batches lot2 = new Batches();
        lot2.setBatchId(102);
        lot2.setBatchNumber("LOT-FAR");
        lot2.setExpiryDate(LocalDate.now().plusDays(120));
        lot2.setCurrentQuantity(8);

        stubBatches.add(lot1);
        stubBatches.add(lot2);

        AllocationResult alloc = fefoAllocator.allocate(1, 15);
        assertEquals(2, alloc.getAllocations().size());
        assertEquals("LOT-NEAR", alloc.getAllocations().get(0).getBatchNumber());
        assertEquals(5, alloc.getAllocations().get(0).getAllocatedQuantity());
        assertEquals("LOT-FAR", alloc.getAllocations().get(1).getBatchNumber());
        assertEquals(8, alloc.getAllocations().get(1).getAllocatedQuantity());
        assertEquals(2, alloc.getShortfall());
        assertTrue(alloc.isRisky());
    }

    @Test
    @DisplayName("TC_MED_10: SaleValidationService cảnh báo risky khi lô gần hạn không đủ cho liệu trình và gợi ý lô đạt chuẩn")
    void testSaleValidationSuggestsSingleSufficientBatch() {
        Batches lotShort = new Batches();
        lotShort.setBatchId(201);
        lotShort.setBatchNumber("LOT-5D");
        lotShort.setExpiryDate(LocalDate.now().plusDays(5));
        lotShort.setCurrentQuantity(10);

        Batches lotLong = new Batches();
        lotLong.setBatchId(202);
        lotLong.setBatchNumber("LOT-60D");
        lotLong.setExpiryDate(LocalDate.now().plusDays(60));
        lotLong.setCurrentQuantity(20);

        stubBatches.add(lotShort);
        stubBatches.add(lotLong);

        SaleLinePreview preview = saleValidationService.previewLine(1, 10, 14);
        assertTrue(preview.isRisky());
        assertNotNull(preview.getSuggestedSingleBatch());
        assertEquals("LOT-60D", preview.getSuggestedSingleBatch().getBatchNumber());
    }
}