package com.poly.sof309.controllers;

import com.medicare.controller.admin.AccountServlet;
import com.medicare.dao.interfaces.IAccountDAO;
import com.medicare.dao.interfaces.IPasswordResetDAO;
import com.medicare.entity.Account;
import com.medicare.service.AccountService;
import com.medicare.service.ServiceResult;
import com.medicare.service.interfaces.IAccountService;
import com.medicare.util.ValidationUtil;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.poly.sof309.controllers.ServletTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * [Y3] Unit Test cho AccountServlet & AccountService:
 *   - Điều hướng GET (list, admin-reset-otp-page, admin-set-password-page, edit)
 *   - Luồng handleCreate khi service trả về lỗi validation
 *   - Nghiệp vụ AccountService.createAccount (trùng username/email/phone, reserved username)
 *   - Parameterized validation cho mật khẩu và tài khoản
 */
@Timeout(value = 2, unit = TimeUnit.SECONDS)
public class AccountControllerTest {

    private AccountServlet servlet;
    private AccountService accountService;
    private boolean usernameTaken;
    private boolean emailTaken;
    private boolean phoneTaken;

    @BeforeEach
    void setUp() {
        servlet = new AccountServlet();
        accountService = new AccountService();
        usernameTaken = false;
        emailTaken = false;
        phoneTaken = false;

        IAccountDAO stubDao = stubProxy(IAccountDAO.class, (method, args) -> switch (method.getName()) {
            case "findAllStaff", "findPendingFaceReenroll", "findDeleted" -> List.of();
            case "isUsernameTaken" -> usernameTaken;
            case "isEmailTaken" -> emailTaken;
            case "isPhoneTaken" -> phoneTaken;
            default -> null;
        });

        IPasswordResetDAO stubResetDao = stubProxy(IPasswordResetDAO.class, (method, args) -> null);

        injectField(accountService, "accountDAO", stubDao);
        injectField(accountService, "resetDAO", stubResetDao);

        injectField(servlet, "dao", stubDao);
        injectField(servlet, "resetDAO", stubResetDao);
        injectField(servlet, "accountService", (IAccountService) accountService);
    }

    @Test
    @DisplayName("TC_ACC_01: GET /accounts?action=list forward về account-list.jsp với danh sách nhân viên")
    void testDoGetListForwardsAccountList() throws ServletException, IOException {
        WebExchange ex = new WebExchange().preloadSidebarAttributes();

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/account-list.jsp", ex.forwardedTo);
        assertNotNull(ex.requestAttrs.get("accounts"));
        assertNotNull(ex.requestAttrs.get("onlineStaff"));
        assertNotNull(ex.requestAttrs.get("pendingReenroll"));
    }

    @Test
    @DisplayName("TC_ACC_02: GET /accounts?action=edit với id không phải số ném NumberFormatException")
    void testDoGetEditInvalidIdThrows() {
        WebExchange ex = new WebExchange()
                .withParam("action", "edit")
                .withParam("id", "abc");

        assertThrows(NumberFormatException.class,
                () -> invokeProtected(servlet, "doGet", ex.req, ex.resp));
    }

    @Test
    @DisplayName("TC_ACC_03: GET admin-reset-otp-page khi thiếu session adminResetTargetId phải redirect /accounts")
    void testDoGetAdminResetOtpPageWithoutTargetRedirects() throws ServletException, IOException {
        WebExchange ex = new WebExchange().withParam("action", "admin-reset-otp-page");

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/accounts", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_ACC_04: GET admin-set-password-page khi OTP chưa verified phải redirect /accounts")
    void testDoGetAdminSetPasswordUnverifiedRedirects() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "admin-set-password-page")
                .withSessionAttr("adminResetTargetId", 5)
                .withSessionAttr("adminResetOtpVerified", false);

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/accounts", ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_ACC_05: POST /accounts?action=create với tên đăng nhập trùng xoá draft.username và forward lại form")
    void testDoPostCreateDuplicateUsernameForwardsForm() throws ServletException, IOException {
        usernameTaken = true;
        WebExchange ex = new WebExchange()
                .preloadSidebarAttributes()
                .withParam("action", "create")
                .withParam("username", "duocsi01")
                .withParam("fullName", "Nguyễn Văn C")
                .withParam("email", "c@medicare.vn")
                .withParam("phone", "0912345678")
                .withParam("position", "Dược sĩ")
                .withParam("roleId", "2")
                .withParam("password", "Strong@123");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/admin/account-form.jsp", ex.forwardedTo);
        Account draft = (Account) ex.requestAttrs.get("account");
        assertNotNull(draft);
        assertEquals("", draft.getUsername(), "Lỗi tên đăng nhập phải xoá trắng username trên form draft");
        assertEquals("Nguyễn Văn C", draft.getFullName());
        assertTrue(ex.requestAttrs.get("errorMsg").toString().contains("đã tồn tại"));
    }

    @ParameterizedTest(name = "TC_ACC_06[{index}]: reserved username=\"{0}\" bị từ chối")
    @DisplayName("TC_ACC_06: AccountService.createAccount chặn các username hệ thống (reserved)")
    @CsvSource({"admin", "administrator", "root", "system", "medicare", "medivault"})
    void testCreateAccountReservedUsernameRejected(String reservedUser) {
        ServiceResult<Account> res = accountService.createAccount(
                reservedUser, "Nhân Viên Test", "nv@gmail.com", "0912345678",
                null, "Dược sĩ", 2, "Pass@1234");

        assertTrue(res.isFail());
        assertTrue(res.hasErrors());
        assertTrue(res.getErrors().stream().anyMatch(e -> e.contains("tên hệ thống")));
    }

    @Test
    @DisplayName("TC_ACC_07: AccountService.createAccount báo lỗi khi email và SĐT đã được sử dụng")
    void testCreateAccountDuplicateEmailAndPhone() {
        emailTaken = true;
        phoneTaken = true;

        ServiceResult<Account> res = accountService.createAccount(
                "duocsi99", "Trần Thị D", "taken@gmail.com", "0988777666",
                null, "Dược sĩ", 2, "Pass@1234");

        assertTrue(res.isFail());
        assertTrue(res.getErrors().stream().anyMatch(e -> e.contains("Email")));
        assertTrue(res.getErrors().stream().anyMatch(e -> e.contains("Số điện thoại")));
    }

    @ParameterizedTest(name = "TC_ACC_08[{index}]: pw=\"{0}\" -> valid={1}")
    @DisplayName("TC_ACC_08: ValidationUtil.isValidPassword kiểm tra đủ 5 điều kiện mật khẩu mạnh")
    @CsvSource({
            "'Pass@123', true",
            "'Abc@1234', true",
            "'Pass@12', false",
            "'pass@1234', false",
            "'PASS@1234', false",
            "'Password@', false",
            "'Password1', false",
            "'Pass @123', false"
    })
    void testPasswordComplexityBoundaries(String password, boolean expectedValid) {
        assertEquals(expectedValid, ValidationUtil.isValidPassword(password));
    }

    @ParameterizedTest(name = "TC_ACC_09[{index}]: citizenId=\"{0}\" -> errors={1}")
    @DisplayName("TC_ACC_09: ValidationUtil.validateAccount kiểm tra biên CMND/CCCD (9 hoặc 12 chữ số)")
    @CsvSource({
            "'123456789', 0",
            "'079200012345', 0",
            "'12345678', 1",
            "'1234567890', 1",
            "'12345678A', 1"
    })
    void testCitizenIdBoundaries(String citizenId, int expectedErrors) {
        List<String> errors = ValidationUtil.validateAccount(
                "user_test", "Nguyễn Văn Test", "test@gmail.com", "0912345678", citizenId, "Dược sĩ");
        assertEquals(expectedErrors, errors.size(), "Errors: " + errors);
    }
}