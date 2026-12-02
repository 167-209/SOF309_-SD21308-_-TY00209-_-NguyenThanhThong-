package com.poly.sof309.controllers;

import com.medicare.controller.AuthFilter;
import com.medicare.controller.LoginServlet;
import com.medicare.controller.LogoutServlet;
import com.medicare.dao.interfaces.IAccountDAO;
import com.medicare.entity.Account;
import com.medicare.util.PasswordUtil;
import com.medicare.util.ValidationUtil;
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
 * [Y3] Unit Test cho luồng xác thực Controller:
 *   - LoginServlet (doGet, doPost)
 *   - LogoutServlet (doGet khi chưa có session)
 *   - AuthFilter (isAdminIpAllowed)
 *   - PasswordUtil & ValidationUtil (biên form, exception, timeout)
 */
@Timeout(value = 2, unit = TimeUnit.SECONDS)
public class AuthControllerTest {

    private LoginServlet loginServlet;
    private LogoutServlet logoutServlet;
    private Map<String, Account> fakeAccounts;

    @BeforeEach
    void setUp() {
        loginServlet = new LoginServlet();
        logoutServlet = new LogoutServlet();
        fakeAccounts = new HashMap<>();

        Account admin = new Account();
        admin.setAccountId(1);
        admin.setUsername("admin_test");
        admin.setPasswordHash(PasswordUtil.hashPassword("Admin@123"));
        admin.setRoleId(1);
        admin.setActive(true);
        fakeAccounts.put("admin_test", admin);

        Account staff = new Account();
        staff.setAccountId(2);
        staff.setUsername("staff01");
        staff.setPasswordHash(PasswordUtil.hashPassword("Staff@123"));
        staff.setRoleId(2);
        staff.setActive(true);
        fakeAccounts.put("staff01", staff);

        Account locked = new Account();
        locked.setAccountId(3);
        locked.setUsername("locked_admin");
        locked.setPasswordHash(PasswordUtil.hashPassword("Admin@123"));
        locked.setRoleId(1);
        locked.setActive(false);
        fakeAccounts.put("locked_admin", locked);

        IAccountDAO stubDao = stubProxy(IAccountDAO.class, (method, args) -> {
            if ("findByUsername".equals(method.getName())) {
                return fakeAccounts.get(args[0]);
            }
            return null;
        });
        injectField(loginServlet, "accountDAO", stubDao);
    }

    @Test
    @DisplayName("TC_AUTH_01: GET /login khi admin đã đăng nhập phải redirect sang /dashboard")
    void testDoGetAlreadyLoggedInAdminRedirectsDashboard() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("adminAccount", fakeAccounts.get("admin_test"));

        invokeProtected(loginServlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/dashboard", ex.redirectedTo);
        assertNull(ex.forwardedTo);
    }

    @Test
    @DisplayName("TC_AUTH_02: GET /login chỉ có staffAccount vẫn hiển thị form login.jsp")
    void testDoGetWithOnlyStaffSessionShowsLoginForm() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withSessionAttr("staffAccount_2", fakeAccounts.get("staff01"));

        invokeProtected(loginServlet, "doGet", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertNull(ex.redirectedTo);
    }

    @Test
    @DisplayName("TC_AUTH_03: GET /login từ IP ngoài whitelist bị chặn ngay từ lúc mở form")
    void testDoGetDisallowedIpBlocked() throws ServletException, IOException {
        WebExchange ex = new WebExchange().withRemoteAddr("203.0.113.50");

        invokeProtected(loginServlet, "doGet", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertNotNull(ex.requestAttrs.get("error"));
        assertTrue(ex.requestAttrs.get("error").toString().contains("bị chặn"));
    }

    @ParameterizedTest(name = "TC_AUTH_04[{index}]: user=\"{0}\", pass=\"{1}\" -> thiếu thông tin")
    @DisplayName("TC_AUTH_04: POST /login với username/password rỗng hoặc khoảng trắng bị từ chối")
    @CsvSource(nullValues = "NULL", value = {
            "'', 'Admin@123'",
            "'   ', 'Admin@123'",
            "NULL, 'Admin@123'",
            "'admin_test', ''",
            "'admin_test', '   '",
            "'admin_test', NULL",
            "'', ''"
    })
    void testDoPostEmptyInputs(String username, String password) throws ServletException, IOException {
        WebExchange ex = new WebExchange();
        if (username != null) ex.withParam("username", username);
        if (password != null) ex.withParam("password", password);

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertEquals("Vui lòng nhập đầy đủ thông tin!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_AUTH_05: POST /login từ IP ngoài whitelist bị chặn trước khi kiểm tra tài khoản")
    void testDoPostDisallowedIpBlocked() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withRemoteAddr("198.51.100.10")
                .withParam("username", "admin_test")
                .withParam("password", "Admin@123");

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertTrue(ex.requestAttrs.get("error").toString().contains("bị chặn"));
    }

    @Test
    @DisplayName("TC_AUTH_06: POST /login thất bại khi tài khoản không tồn tại")
    void testDoPostUnknownUsername() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "not_exist")
                .withParam("password", "Admin@123");

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_AUTH_07: POST /login thất bại khi sai mật khẩu")
    void testDoPostWrongPassword() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "admin_test")
                .withParam("password", "WrongPass@999");

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_AUTH_08: POST /login thất bại khi tài khoản bị khóa (isActive=false)")
    void testDoPostInactiveAccount() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "locked_admin")
                .withParam("password", "Admin@123");

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertEquals("Tài khoản đã bị khóa. Liên hệ quản trị viên!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_AUTH_09: POST /login từ chối tài khoản nhân viên (roleId != 1) đăng nhập trang Admin")
    void testDoPostStaffRoleRejected() throws ServletException, IOException {
        WebExchange ex = new WebExchange()
                .withParam("username", "staff01")
                .withParam("password", "Staff@123");

        invokeProtected(loginServlet, "doPost", ex.req, ex.resp);

        assertEquals("/WEB-INF/views/login.jsp", ex.forwardedTo);
        assertEquals("Tài khoản nhân viên vui lòng đăng nhập tại trang nhân viên!", ex.requestAttrs.get("error"));
    }

    @Test
    @DisplayName("TC_AUTH_10: GET /logout khi chưa có session phải dọn cookie và redirect về /login")
    void testLogoutWithoutSessionRedirectsLogin() throws ServletException, IOException {
        WebExchange ex = new WebExchange();

        invokeProtected(logoutServlet, "doGet", ex.req, ex.resp);

        assertEquals("/MediCare/login", ex.redirectedTo);
        assertFalse(ex.cookies.isEmpty());
    }

    @ParameterizedTest(name = "TC_AUTH_11[{index}]: ip={0} -> allowed={1}")
    @DisplayName("TC_AUTH_11: AuthFilter.isAdminIpAllowed kiểm tra IP whitelist")
    @CsvSource(nullValues = "NULL", value = {
            "127.0.0.1, true",
            "0:0:0:0:0:0:0:1, true",
            "::1, true",
            "172.29.48.1, true",
            "192.168.1.99, false",
            "NULL, false"
    })
    void testAuthFilterIpWhitelist(String ip, boolean expected) {
        WebExchange ex = new WebExchange().withRemoteAddr(ip);
        assertEquals(expected, AuthFilter.isAdminIpAllowed(ex.req));
    }

    @Test
    @DisplayName("TC_AUTH_12: PasswordUtil.checkPassword ném IllegalArgumentException khi hash không hợp lệ")
    void testPasswordUtilInvalidHashThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> PasswordUtil.checkPassword("Admin@123", "not-a-bcrypt-hash"));
    }

    @ParameterizedTest(name = "TC_AUTH_13[{index}]: username=\"{0}\" -> valid={1}")
    @DisplayName("TC_AUTH_13: Kiểm tra biên độ dài username (4-50 ký tự) qua ValidationUtil")
    @CsvSource({
            "'abc', false",
            "'abcd', true",
            "'nhan_vien_01', true",
            "'nhan vien', false",
            "'user@123', false"
    })
    void testUsernameBoundaries(String username, boolean expected) {
        assertEquals(expected, ValidationUtil.isValidUsername(username));
    }
}