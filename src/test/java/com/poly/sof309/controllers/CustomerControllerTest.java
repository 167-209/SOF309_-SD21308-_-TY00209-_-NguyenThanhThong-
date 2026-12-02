package com.poly.sof309.controllers;

import com.medicare.controller.admin.CustomerServlet;
import com.medicare.dao.interfaces.ICustomerDAO;
import com.medicare.dao.interfaces.IInvoiceDAO;
import com.medicare.entity.Account;
import com.medicare.entity.Customer;
import com.medicare.util.ValidationUtil;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.poly.sof309.controllers.ServletTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * [Y3] Unit Test cho CustomerServlet & ValidationUtil (quản lý khách hàng):
 *   - Phân quyền Admin trong doGet / doPost
 *   - Xử lý list, detail (not-found), redirect action không hợp lệ
 *   - Validate form handleSave (tên, ngày sinh, trùng SĐT)
 *   - Parameterized test cho validateCustomer & normalizePhoneVN
 */
@Timeout(value = 2, unit = TimeUnit.SECONDS)
public class CustomerControllerTest {

    private CustomerServlet servlet;
    private Account adminAcc;
    private Customer existingByPhone;

    @BeforeEach
    void setUp() {
        servlet = new CustomerServlet();

        adminAcc = new Account();
        adminAcc.setAccountId(1);
        adminAcc.setUsername("admin");
        adminAcc.setRoleId(1);
        adminAcc.setActive(true);

        existingByPhone = new Customer();
        existingByPhone.setCustomerId(10);
        existingByPhone.setCustomerName("Khách cũ");
        existingByPhone.setPhone("0912345678");

        ICustomerDAO stubCustomerDao = stubProxy(ICustomerDAO.class, (method, args) -> switch (method.getName()) {
            case "findAll" -> List.of(existingByPhone);
            case "findById" -> (Integer) args[0] == 10 ? existingByPhone : null;
            case "findByPhone" -> "0912345678".equals(args[0]) ? existingByPhone : null;
            default -> null;
        });

        IInvoiceDAO stubInvoiceDao = stubProxy(IInvoiceDAO.class, (method, args) -> null);

        injectField(servlet, "customerDAO", stubCustomerDao);
        injectField(servlet, "invoiceDAO", stubInvoiceDao);
    }

    @Test
    @DisplayName("TC_CUST_01: GET /customers không có session phải redirect về /login")
    void testDoGetUnauthenticatedRedirectsLogin() throws ServletException, IOException {
        WebExchange ex = new WebExchange();

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/login", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_CUST_02: POST /customers với tài khoản nhân viên (roleId != 1) phải redirect /login")
    void testDoPostStaffRedirectsLogin() throws ServletException, IOException {
        Account staff = new Account();
        staff.setAccountId(2);
        staff.setRoleId(2);
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", staff)
                .withParam("action", "save");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/MediCare/login", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_CUST_03: GET /customers?action=list trả về danh sách khách hàng và forward customer-list.jsp")
    void testDoGetListForwardsWithCustomers() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes();

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/customer-list.jsp", ex.forwardedTo);
        assertEquals(1, ex.requestAttrs.get("totalCount"));
        assertNotNull(ex.requestAttrs.get("customers"));
    }

    @Test
    @DisplayName("TC_CUST_04: GET /customers?action=detail với ID không tồn tại phải redirect ?msg=not-found")
    void testDoGetDetailNotFound() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .withParam("action", "detail")
                .withParam("id", "9999");

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/customers?msg=not-found", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_CUST_05: POST /customers với action không xác định phải redirect về /customers")
    void testDoPostUnknownActionRedirectsList() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .withParam("action", "unknown");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/MediCare/customers", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_CUST_06: POST /customers?action=save bỏ trống họ tên phải báo lỗi validation")
    void testSaveEmptyNameForwardsFormWithError() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes()
                .withParam("action", "save")
                .withParam("customerName", "   ")
                .withParam("phone", "0901112223");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/customer-form.jsp", ex.forwardedTo);
        @SuppressWarnings("unchecked")
        List<String> errors = (List<String>) ex.requestAttrs.get("errors");
        assertNotNull(errors);
        assertTrue(errors.contains("Vui lòng nhập họ tên khách hàng!"));
    }

    @ParameterizedTest(name = "TC_CUST_07[{index}]: dob=\"{0}\" -> lỗi ngày sinh")
    @DisplayName("TC_CUST_07: POST /customers?action=save kiểm tra ngày sinh sai định dạng hoặc không phải quá khứ")
    @CsvSource({
            "15/05/2000",
            "not-a-date",
            "2099-01-01"
    })
    void testSaveInvalidDateOfBirth(String dob) throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes()
                .withParam("action", "save")
                .withParam("customerName", "Nguyễn Văn A")
                .withParam("dateOfBirth", dob);

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/customer-form.jsp", ex.forwardedTo);
        @SuppressWarnings("unchecked")
        List<String> errors = (List<String>) ex.requestAttrs.get("errors");
        assertTrue(errors.contains("Ngày sinh không hợp lệ!"));
    }

    @Test
    @DisplayName("TC_CUST_08: POST /customers?action=save với ngày sinh là hôm nay bị từ chối")
    void testSaveDobTodayRejected() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes()
                .withParam("action", "save")
                .withParam("customerName", "Nguyễn Văn B")
                .withParam("dateOfBirth", LocalDate.now().toString());

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/customer-form.jsp", ex.forwardedTo);
        @SuppressWarnings("unchecked")
        List<String> errors = (List<String>) ex.requestAttrs.get("errors");
        assertTrue(errors.contains("Ngày sinh không hợp lệ!"));
    }

    @Test
    @DisplayName("TC_CUST_09: POST /customers?action=save trùng SĐT với khách hàng khác phải báo lỗi")
    void testSaveDuplicatePhoneRejected() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes()
                .withParam("action", "save")
                .withParam("customerName", "Khách Mới")
                .withParam("phone", "0912345678");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/customer-form.jsp", ex.forwardedTo);
        @SuppressWarnings("unchecked")
        List<String> errors = (List<String>) ex.requestAttrs.get("errors");
        assertTrue(errors.contains("Số điện thoại này đã thuộc về khách hàng khác!"));
    }

    @Test
    @DisplayName("TC_CUST_10: POST /customers?action=save nhập customerId không phải số ném NumberFormatException")
    void testSaveInvalidCustomerIdThrows() {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", adminAcc)
                .preloadSidebarAttributes()
                .withParam("action", "save")
                .withParam("customerId", "abc")
                .withParam("customerName", "Khách C")
                .withParam("phone", "0912345678");

        assertThrows(NumberFormatException.class,
                () -> invokeProtected(servlet, "doPost", ex.req, ex.resp));
    }

    @ParameterizedTest(name = "TC_CUST_11[{index}]: name=\"{0}\", phone=\"{1}\", email=\"{2}\" -> errors={3}")
    @DisplayName("TC_CUST_11: ValidationUtil.validateCustomer kiểm tra dữ liệu biên khách hàng")
    @CsvSource(nullValues = "NULL", value = {
            "'Nguyễn Thông', '0912345678', 'thong@gmail.com', 0",
            "'Nguyễn Thông', NULL, NULL, 0",
            "'', '0912345678', 'thong@gmail.com', 1",
            "'Nguyễn Thông', '0123456789', 'thong@gmail.com', 1",
            "'Nguyễn Thông', '0912345678', 'bad-email', 1",
            "'', '123', 'bad-email', 3"
    })
    void testValidateCustomerParameterized(String name, String phone, String email, int expectedErrorCount) {
        List<String> errors = ValidationUtil.validateCustomer(name, phone, email);
        assertEquals(expectedErrorCount, errors.size(), "Errors: " + errors);
    }

    @ParameterizedTest(name = "TC_CUST_12[{index}]: raw=\"{0}\" -> normalized=\"{1}\"")
    @DisplayName("TC_CUST_12: ValidationUtil.normalizePhoneVN chuẩn hoá các định dạng SĐT Việt Nam")
    @CsvSource(nullValues = "NULL", value = {
            "'+84912345678', '0912345678'",
            "'84912345678', '0912345678'",
            "'0912 345 678', '0912345678'",
            "'0912-345-678', '0912345678'",
            "NULL, ''"
    })
    void testNormalizePhoneVN(String raw, String expected) {
        assertEquals(expected, ValidationUtil.normalizePhoneVN(raw));
    }
}