package at.findme.common.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

/** Hilfsfunktionen für JSON-Fehlerantworten aus Servlet-Filtern. */
public final class JsonResponses {

    private JsonResponses() {
    }

    public static void problem(HttpServletResponse response, int status, String code, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json;charset=UTF-8");
        response.getWriter().write("{\"status\":" + status + ",\"code\":\"" + code + "\",\"detail\":\""
                + detail.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}");
    }
}
