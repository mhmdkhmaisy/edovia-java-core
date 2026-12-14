package com.edovia.core;

/**
 * How the launcher looks, as set on the server's Launcher page. Blanks are already filled from the
 * server's website and Edovia's defaults.
 *
 * @param template the layout: {@code full} (the big window) or {@code compact} (a small window that
 *     updates and starts the game by itself). Edovia before 0.17 sent {@code modern_dark},
 *     {@code minimal} or {@code gaming}; treat {@code minimal} as {@code compact} and anything else as
 *     {@code full}
 * @param theme the server's website theme, so the launcher matches it: {@code nightfall},
 *     {@code arena} or {@code daybreak}; draw an unknown one as {@code nightfall}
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
        String theme,
        String title,
        String tagline,
        String accent,
        String logoUrl,
        String backgroundUrl,
        String iconUrl,
        boolean showNews,
        boolean showStatus) {

    /**
     * Whether to use the compact layout.
     *
     * @return {@code true} for {@code compact} (or the older {@code minimal})
     */
    public boolean compact() {
        return "compact".equals(template) || "minimal".equals(template);
    }
}