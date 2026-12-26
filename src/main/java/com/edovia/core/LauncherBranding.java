package com.edovia.core;

import java.util.Objects;

/**
 * How the launcher looks, as set on the server's Launcher page. Blanks are already filled from the
 * server's website and Edovia's defaults.
 */
public final class LauncherBranding {

    private final String template;
    private final String theme;
    private final String title;
    private final String tagline;
    private final String accent;
    private final String logoUrl;
    private final String backgroundUrl;
    private final String iconUrl;
    private final boolean showNews;
    private final boolean showStatus;

    /**
     * Creates it from its values.
     *
     * @param template the layout: {@code full} (the big window) or {@code compact} (a small window
     *     that updates and starts the game by itself). Edovia before 0.17 sent {@code modern_dark},
     *     {@code minimal} or {@code gaming}; treat {@code minimal} as {@code compact} and anything
     *     else as {@code full}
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
    public LauncherBranding(String template, String theme, String title, String tagline, String accent,
                            String logoUrl, String backgroundUrl, String iconUrl, boolean showNews,
                            boolean showStatus) {
        this.template = template;
        this.theme = theme;
        this.title = title;
        this.tagline = tagline;
        this.accent = accent;
        this.logoUrl = logoUrl;
        this.backgroundUrl = backgroundUrl;
        this.iconUrl = iconUrl;
        this.showNews = showNews;
        this.showStatus = showStatus;
    }

    /**
     * Returns the layout: {@code full} (the big window) or {@code compact} (a small window that
     * updates and starts the game by itself). Edovia before 0.17 sent {@code modern_dark},
     * {@code minimal} or {@code gaming}; treat {@code minimal} as {@code compact} and anything else
     * as {@code full}.
     *
     * @return the layout: {@code full} (the big window) or {@code compact} (a small window that
     *     updates and starts the game by itself)
     */
    public String template() {
        return template;
    }

    /**
     * Returns the server's website theme, so the launcher matches it: {@code nightfall},
     * {@code arena} or {@code daybreak}; draw an unknown one as {@code nightfall}.
     *
     * @return the server's website theme
     */
    public String theme() {
        return theme;
    }

    /**
     * Returns the window and header title.
     *
     * @return the window and header title
     */
    public String title() {
        return title;
    }

    /**
     * Returns a short line under the title, or {@code null}.
     *
     * @return a short line under the title
     */
    public String tagline() {
        return tagline;
    }

    /**
     * Returns the accent colour as {@code #rrggbb}.
     *
     * @return the accent colour as {@code #rrggbb}
     */
    public String accent() {
        return accent;
    }

    /**
     * Returns the logo image, or {@code null}.
     *
     * @return the logo image
     */
    public String logoUrl() {
        return logoUrl;
    }

    /**
     * Returns the background image, or {@code null}.
     *
     * @return the background image
     */
    public String backgroundUrl() {
        return backgroundUrl;
    }

    /**
     * Returns a square PNG for the window and taskbar, or {@code null}.
     *
     * @return a square PNG for the window and taskbar
     */
    public String iconUrl() {
        return iconUrl;
    }

    /**
     * Returns whether to show {@link LauncherInfo#news()}.
     *
     * @return whether to show {@link LauncherInfo#news()}
     */
    public boolean showNews() {
        return showNews;
    }

    /**
     * Returns whether to show whether the server is online and its player count.
     *
     * @return whether to show whether the server is online and its player count
     */
    public boolean showStatus() {
        return showStatus;
    }

    /**
     * Whether to use the compact layout.
     *
     * @return {@code true} for {@code compact} (or the older {@code minimal})
     */
    public boolean compact() {
        return "compact".equals(template) || "minimal".equals(template);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LauncherBranding)) {
            return false;
        }
        LauncherBranding other = (LauncherBranding) o;
        return Objects.equals(template, other.template)
                && Objects.equals(theme, other.theme)
                && Objects.equals(title, other.title)
                && Objects.equals(tagline, other.tagline)
                && Objects.equals(accent, other.accent)
                && Objects.equals(logoUrl, other.logoUrl)
                && Objects.equals(backgroundUrl, other.backgroundUrl)
                && Objects.equals(iconUrl, other.iconUrl)
                && showNews == other.showNews
                && showStatus == other.showStatus;
    }

    @Override
    public int hashCode() {
        return Objects.hash(template, theme, title, tagline, accent, logoUrl, backgroundUrl, iconUrl, showNews, showStatus);
    }

    @Override
    public String toString() {
        return "LauncherBranding[template=" + template + ", theme=" + theme + ", title=" + title
                + ", tagline=" + tagline + ", accent=" + accent + ", logoUrl=" + logoUrl
                + ", backgroundUrl=" + backgroundUrl + ", iconUrl=" + iconUrl + ", showNews=" + showNews
                + ", showStatus=" + showStatus + "]";
    }
}
