package com.poly.sof309.controllers;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.BiFunction;

/**
 * Tiện ích hỗ trợ viết Unit Test gọi trực tiếp các Jakarta Servlet và Service thật
 * trong dự án (không cần Tomcat hay kết nối SQL Server).
 */
final class ServletTestSupport {

    private ServletTestSupport() {}

    static final class WebExchange {
        final Map<String, String> params = new LinkedHashMap<>();
        final Map<String, Object> requestAttrs = new LinkedHashMap<>();
        final Map<String, Object> sessionAttrs = new LinkedHashMap<>();
        final Map<String, String> headers = new LinkedHashMap<>();
        final List<Cookie> cookies = new ArrayList<>();
        final StringWriter bodyWriter = new StringWriter();

        String contextPath = "/MediCare";
        String remoteAddr = "127.0.0.1";
        String requestUri = "/MediCare/test";
        boolean hasSession = false;
        boolean sessionInvalidated = false;
        String redirectedTo;
        String forwardedTo;
        String contentType;
        int status = 200;

        final HttpSession sessionProxy;
        final HttpServletRequest req;
        final HttpServletResponse resp;

        WebExchange() {
            this.sessionProxy = createSessionProxy();
            this.req = createRequestProxy();
            this.resp = createResponseProxy();
        }

        WebExchange withParam(String name, String value) {
            params.put(name, value);
            return this;
        }

        WebExchange withSessionAttr(String name, Object value) {
            hasSession = true;
            sessionAttrs.put(name, value);
            return this;
        }

        WebExchange withRemoteAddr(String ip) {
            this.remoteAddr = ip;
            return this;
        }

        /**
         * Pre-populate 5 thuộc tính sidebar để SidebarHelper.load(req) bỏ qua các
         * lời gọi DAO không cần thiết khi test Controller forward sang JSP.
         */
        WebExchange preloadSidebarAttributes() {
            requestAttrs.put("pendingLeaveCount", 0);
            requestAttrs.put("pendingLateCount", 0);
            requestAttrs.put("expiryCount", 0);
            requestAttrs.put("pendingResetCount", 0);
            requestAttrs.put("taskWatchdogCount", 0);
            return this;
        }

        String responseBody() {
            return bodyWriter.toString();
        }

        private HttpSession createSessionProxy() {
            return (HttpSession) Proxy.newProxyInstance(
                    HttpSession.class.getClassLoader(),
                    new Class<?>[]{HttpSession.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getAttribute" -> sessionAttrs.get(args[0]);
                        case "setAttribute" -> { sessionAttrs.put((String) args[0], args[1]); yield null; }
                        case "removeAttribute" -> { sessionAttrs.remove(args[0]); yield null; }
                        case "getAttributeNames" -> Collections.enumeration(new ArrayList<>(sessionAttrs.keySet()));
                        case "invalidate" -> { sessionInvalidated = true; sessionAttrs.clear(); hasSession = false; yield null; }
                        case "getId" -> "test-session-id";
                        default -> defaultReturn(method.getReturnType());
                    });
        }

        private HttpServletRequest createRequestProxy() {
            RequestDispatcher dispatcher = (RequestDispatcher) Proxy.newProxyInstance(
                    RequestDispatcher.class.getClassLoader(),
                    new Class<?>[]{RequestDispatcher.class},
                    (proxy, method, args) -> null);

            return (HttpServletRequest) Proxy.newProxyInstance(
                    HttpServletRequest.class.getClassLoader(),
                    new Class<?>[]{HttpServletRequest.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getParameter" -> params.get(args[0]);
                        case "getParameterValues" -> {
                            String v = params.get(args[0]);
                            yield v == null ? null : new String[]{v};
                        }
                        case "getParameterMap" -> {
                            Map<String, String[]> map = new LinkedHashMap<>();
                            params.forEach((k, v) -> map.put(k, new String[]{v}));
                            yield map;
                        }
                        case "getAttribute" -> requestAttrs.get(args[0]);
                        case "setAttribute" -> { requestAttrs.put((String) args[0], args[1]); yield null; }
                        case "removeAttribute" -> { requestAttrs.remove(args[0]); yield null; }
                        case "getAttributeNames" -> Collections.enumeration(new ArrayList<>(requestAttrs.keySet()));
                        case "getSession" -> {
                            if (args == null || args.length == 0 || Boolean.TRUE.equals(args[0])) {
                                hasSession = true;
                                yield sessionProxy;
                            }
                            yield hasSession ? sessionProxy : null;
                        }
                        case "getRequestDispatcher" -> {
                            forwardedTo = (String) args[0];
                            yield dispatcher;
                        }
                        case "getContextPath" -> contextPath;
                        case "getRemoteAddr" -> remoteAddr;
                        case "getRequestURI" -> requestUri;
                        case "getHeader" -> headers.get(args[0]);
                        case "getCookies" -> cookies.isEmpty() ? null : cookies.toArray(new Cookie[0]);
                        case "setCharacterEncoding" -> null;
                        default -> defaultReturn(method.getReturnType());
                    });
        }

        private HttpServletResponse createResponseProxy() {
            PrintWriter pw = new PrintWriter(bodyWriter, true);
            return (HttpServletResponse) Proxy.newProxyInstance(
                    HttpServletResponse.class.getClassLoader(),
                    new Class<?>[]{HttpServletResponse.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "sendRedirect" -> { redirectedTo = (String) args[0]; yield null; }
                        case "setContentType" -> { contentType = (String) args[0]; yield null; }
                        case "setStatus" -> { status = (Integer) args[0]; yield null; }
                        case "addCookie" -> { cookies.add((Cookie) args[0]); yield null; }
                        case "getWriter" -> pw;
                        case "encodeRedirectURL", "encodeURL" -> args[0];
                        default -> defaultReturn(method.getReturnType());
                    });
        }
    }

    /**
     * Tạo dynamic proxy cho một interface DAO / Service để stub hành vi theo tên hàm.
     */
    @SuppressWarnings("unchecked")
    static <T> T stubProxy(Class<T> iface, BiFunction<Method, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "toString" -> iface.getSimpleName() + "$TestStub";
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> null;
                        };
                    }
                    Object res = handler.apply(method, args == null ? new Object[0] : args);
                    if (res != null) return res;
                    return defaultReturn(method.getReturnType());
                });
    }

    /**
     * Inject field private/final vào đối tượng Controller/Service trong unit test.
     */
    static void injectField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Không thể inject field '" + fieldName + "' vào "
                    + target.getClass().getSimpleName(), e);
        }
    }

    /**
     * Gọi method protected (như doGet/doPost) trên HttpServlet.
     */
    static void invokeProtected(Object servlet, String methodName,
                                HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        try {
            Method m = findMethod(servlet.getClass(), methodName,
                    HttpServletRequest.class, HttpServletResponse.class);
            m.setAccessible(true);
            m.invoke(servlet, req, resp);
        } catch (java.lang.reflect.InvocationTargetException ite) {
            Throwable cause = ite.getCause();
            if (cause instanceof ServletException se) throw se;
            if (cause instanceof IOException ioe) throw ioe;
            if (cause instanceof RuntimeException re) throw re;
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Không thể gọi " + methodName, e);
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params)
            throws NoSuchMethodException {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException ignored) {}
        }
        throw new NoSuchMethodException(cls.getName() + "." + name);
    }

    private static Object defaultReturn(Class<?> type) {
        if (type == void.class) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0;
        if (type == List.class) return Collections.emptyList();
        if (type == Set.class) return Collections.emptySet();
        if (type == Map.class) return Collections.emptyMap();
        return null;
    }
}