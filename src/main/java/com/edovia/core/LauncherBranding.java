package com.edovia.core;

/**
 * How the launcher looks, as set on the server's Launcher page. Blanks are already filled from the
 * server's website and Edovia's defaults.
 *
 * @param template {@code modern_dark}, {@code minimal} or {@code gaming}; draw an unknown one as
 *     {@code modern_dark}
 * @param title the window and header title
 * @param tagline a short line under the title, or {@code null}
 * @param accent the accent colour as {@code #rrggbb}
 * @param logoUrl the logo image, or {@code null}
 * @param backgroundUrl the background image, or {@code null}
 * @param iconUrl a square PNG for the window and taskbar, or {@code null}
 * @param showNews whether to show {@link LauncherInfo#news()}
 * @param showStatus whether to show whether the server is online and its player count
 */
public record LauncherBranding(
        String template,
        String title,
        String tagline,
        String accent,
        String logoUrl,
        String backgroundUrl,
        String iconUrl,
        boolean showNews,
        boolean showStatus) {
}