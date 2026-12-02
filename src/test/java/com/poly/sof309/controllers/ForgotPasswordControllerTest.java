package com.poly.sof309.controllers;

import com.medicare.controller.ForgotPasswordServlet;
import com.medicare.dao.interfaces.IAccountDAO;
import com.medicare.dao.interfaces.IPasswordResetDAO;
import com.medicare.entity.Account;
import com.medicare.entity.PasswordResetRequest;
import com.medicare.util.OtpUtil;
import com.medicare.util.PasswordResetHelper;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.poly.sof309.controllers.ServletTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * [Y3] Unit Test cho ForgotPasswordServlet, PasswordResetHelper & OtpUtil:
 *   - Hiển thị form GET /forgot-password
 *   - Validate input, chặn Admin, kiểm tra email khớp
 *   - Rate limit 3 lần/ngày và trạng thái ALREADY_PENDING
 *   - Xác minh OTP pha 2 (OTP_MISSING, OTP_WRONG, OTP_EXPIRED, OTP_LOCKED_OUT)
 *   - Che email (maskEmail) và sinh mã OTP
 */
@Timeout(value = 2, unit = TimeUnit.SECONDS)
public class ForgotPasswordControllerTest {

    private ForgotPasswordServlet servlet;
    private Map<String, Account> byUsername;
    private int todayCount;
    private PasswordResetRequest pendingReq;

    @BeforeEach
    void setUp() {
        servlet = new ForgotPasswordServlet();
        byUsername = new HashMap<>();
        todayCount = 0;
        pendingReq = null;

        Account staff = new Account();
        staff.setAccountId(10);
        staff.setUsername("nhanvien1");
        staff.setFullName("Nguyễn Nhân Viên");
        staff.setEmail("nv1@medicare.vn");
        staff.setRoleId(2);
        staff.setActive(true);
        byUsername.put("nhanvien1", staff);

        Account admin = new Account();
        admin.setAccountId(1);
        admin.setUsername("admin");
        admin.setFullName("Quản trị viên");
        admin.setEmail("admin@medicare.vn");
        admin.setRoleId(1);
        admin.setActive(true);
        byUsername.put("admin", admin);

        IAccountDAO stubAccountDao = stubProxy(IAccountDAO.class, (method, args) -> switch (method.getName()) {
            case "findByUsernameAny" -> byUsername.get(args[0]);
            case "findById" -> byUsername.values().stream()
                    .filter(a -> a.getAccountId() == (Integer) args[0]).findFirst().orElse(null);
            default -> null;
        });

        IPasswordResetDAO stubResetDao = stubProxy(IPasswordResetDAO.class, (method, args) -> switch (method.getName()) {
            case "countTodayByAccountId" -> todayCount;
            case "findPendingByAccountId" -> pendingReq;
            case "findConfirmedByAccountId" -> null;
            case "insert" -> false;
            default -> null;
        });

        injectField(servlet, "accountDAO", stubAccountDao);
        injectField(servlet, "resetDAO", stubResetDao);
    }

    @Test
    @DisplayName("TC_FP_01: GET /forgot-password forward sang forgot-password.jsp")
    void testDoGetForwardsView() throws ServletException, IOException {
        WebExchange ex = new WebExchange();

        invokeProtected(servlet, "doGet", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/forgot-password.jsp", ex.forwardedTo);
    }

    @ParameterizedTest(name = "TC_FP_02[{index}]: user=\"{0}\", email=\"{1}\" -> thiếu thông tin")
    @DisplayName("TC_FP_02: POST /forgot-password từ chối khi username hoặc email rỗng")
    @CsvSource(nullValues = "NULL", value = {
            "'', 'nv1@medicare.vn'",
            "'nhanvien1', ''",
            "NULL, 'nv1@medicare.vn'",
            "'nhanvien1', NULL",
            "'   ', '   '"
    })
    void testDoPostEmptyInputs(String username, String email) throws ServletException, IOException {
        WebExchange ex = new WebExchange();
        if (username != null) ex.withParam("username", username);
        if (email != null) ex.withParam("email", email);

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/forgot-password.jsp", ex.forwardedTo);
        assertEquals("Vui lòng nhập đầy đủ thông tin!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_FP_03: POST /forgot-password với tài khoản không tồn tại báo lỗi")
    void testDoPostUnknownUser() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "unknown_staff")
                .withParam("email", "nv1@medicare.vn");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("Không tìm thấy tài khoản nhân viên!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_FP_04: POST /forgot-password chặn tài khoản Admin (roleId == 1)")
    void testDoPostAdminDenied() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "admin")
                .withParam("email", "admin@medicare.vn");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("Không tìm thấy tài khoản nhân viên!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_FP_05: POST /forgot-password báo lỗi khi email không khớp")
    void testDoPostEmailMismatch() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "nhanvien1")
                .withParam("email", "other@medicare.vn");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("Email không khớp với tài khoản!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_FP_06: POST /forgot-password chặn khi vượt giới hạn 3 lần/ngày (RATE_LIMITED)")
    void testDoPostRateLimited() throws ServletException, IOException {
        todayCount = 3;
        WebExchange ex = new WebExchange()
                .withParam("username", "nhanvien1")
                .withParam("email", "NV1@MEDICARE.VN");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/forgot-password.jsp", ex.forwardedTo);
        assertTrue(ex.requestAttrs.get("error").toString().contains("quá 3 yêu cầu hôm nay"));
    }

    @Test
    @DisplayName("TC_FP_07: POST /forgot-password khi đã có yêu cầu pending redirect về /staff-login")
    void testDoPostAlreadyPendingRedirectsStaffLogin() throws ServletException, IOException {
        pendingReq = new PasswordResetRequest();
        WebExchange ex = new WebExchange()
                .withParam("username", "nhanvien1")
                .withParam("email", "nv1@medicare.vn");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertNotNull(ex.redirectedTo);
        assertTrue(ex.redirectedTo.startsWith("/MediCare/staff-login?success=reset-sent"));
    }

    @Test
    @DisplayName("TC_FP_08: verify-otp khi chưa có OTP trong session trả lỗi phiên hết hạn")
    void testVerifyOtpMissingSession() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "verify-otp")
                .withParam("otp", "123456");

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/forgot-password.jsp", ex.forwardedTo);
        assertTrue(ex.requestAttrs.get("error").toString().contains("Phiên xác minh đã hết hạn"));
    }

    @Test
    @DisplayName("TC_FP_09: verify-otp sai mã giữ ở otpStage=true và tăng số lần thử sai")
    void testVerifyOtpWrongCodeIncrementsTries() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "verify-otp")
                .withParam("otp", "000000")
                .withSessionAttr("pwreset_otp_code", "654321")
                .withSessionAttr("pwreset_otp_uid", 10)
                .withSessionAttr("pwreset_otp_exp", System.currentTimeMillis() + 60_000L)
                .withSessionAttr("pwreset_otp_tries", 0);

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertEquals(Boolean.TRUE, ex.requestAttrs.get("otpStage"));
        assertTrue(ex.requestAttrs.get("error").toString().contains("Mã xác minh không đúng"));
        assertEquals(1, ex.sessionAttrs.get("pwreset_otp_tries"));
    }

    @Test
    @DisplayName("TC_FP_10: verify-otp quá hạn 10 phút báo hết hạn và xóa OTP khỏi session")
    void testVerifyOtpExpired() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "verify-otp")
                .withParam("otp", "654321")
                .withSessionAttr("pwreset_otp_code", "654321")
                .withSessionAttr("pwreset_otp_uid", 10)
                .withSessionAttr("pwreset_otp_exp", System.currentTimeMillis() - 1_000L)
                .withSessionAttr("pwreset_otp_tries", 0);

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertTrue(ex.requestAttrs.get("error").toString().contains("đã hết hạn"));
        assertNull(ex.sessionAttrs.get("pwreset_otp_code"));
    }

    @Test
    @DisplayName("TC_FP_11: verify-otp sai đủ 5 lần bị khóa phiên xác minh (OTP_LOCKED_OUT)")
    void testVerifyOtpLockedOutAfterFiveWrongAttempts() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("action", "verify-otp")
                .withParam("otp", "654321")
                .withSessionAttr("pwreset_otp_code", "654321")
                .withSessionAttr("pwreset_otp_uid", 10)
                .withSessionAttr("pwreset_otp_exp", System.currentTimeMillis() + 60_000L)
                .withSessionAttr("pwreset_otp_tries", 5);

        invokeProtected(servlet, "doPost", ex.req, ex.resp);

        assertTrue(ex.requestAttrs.get("error").toString().contains("nhập sai mã quá nhiều lần"));
        assertNull(ex.sessionAttrs.get("pwreset_otp_code"));
    }

    @ParameterizedTest(name = "TC_FP_12[{index}]: email=\"{0}\" -> masked=\"{1}\"")
    @DisplayName("TC_FP_12: PasswordResetHelper.maskEmail che bớt ký tự phần local")
    @CsvSource(nullValues = "NULL", value = {
            "'nguyenvana@gmail.com', 'ngu***na@gmail.com'",
            "'abc@gmail.com', 'abc@gmail.com'",
            "'a@b.vn', 'a@b.vn'",
            "NULL, ''"
    })
    void testMaskEmail(String raw, String expected) {
        assertEquals(expected, PasswordResetHelper.maskEmail(raw));
    }

    @Test
    @DisplayName("TC_FP_13: OtpUtil.generate(6) tạo đúng 6 chữ số ngẫu nhiên")
    void testOtpGenerateLengthAndDigits() {
        String otp = OtpUtil.generate(6);
        assertNotNull(otp);
        assertTrue(otp.matches("^[0-9]{6}$"));
    }
}