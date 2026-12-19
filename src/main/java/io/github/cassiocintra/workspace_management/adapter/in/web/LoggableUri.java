package io.github.cassiocintra.workspace_management.adapter.in.web;

import jakarta.servlet.http.HttpServletRequest;

import java.util.regex.Pattern;

public final class LoggableUri {

    private static final Pattern INVITE_TOKEN = Pattern.compile("(/invites/)[^/]+(/info)");

    private LoggableUri() {
    }

    public static String of(HttpServletRequest request) {
        return INVITE_TOKEN.matcher(request.getRequestURI()).replaceAll("$1***$2");
    }
}
