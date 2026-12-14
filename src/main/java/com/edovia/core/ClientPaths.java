package com.edovia.core;

import java.util.regex.Pattern;

/** The same path and Java option rules Edovia applies, checked again on the player's side. */
final class ClientPaths {

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_. -]{0,63}");
    private static final Pattern JAVA_ARG = Pattern.compile("-Xm[sx]\\d{1,6}[mMgG]|-D[A-Za-z0-9_.-]{1,64}=[A-Za-z0-9_.:/-]{0,100}");

    private ClientPaths() {
    }

    /** Relative, forward slashes, 1 to 6 segments, no "." or ".." segments, nothing hidden. */
    static boolean isSafe(String path) {
        if (path == null || path.isEmpty() || path.length() > 200 || path.startsWith("/") || path.contains("\\")) {
            return false;
        }
        String[] segments = path.split("/", -1);
        if (segments.length > 6) {
            return false;
        }
        for (String segment : segments) {
            if (!SEGMENT.matcher(segment).matches() || segment.equals(".") || segment.equals("..")) {
                return false;
            }
        }
        return true;
    }

    static boolean isAllowedJavaArg(String arg) {
        return arg != null && JAVA_ARG.matcher(arg).matches();
    }
}