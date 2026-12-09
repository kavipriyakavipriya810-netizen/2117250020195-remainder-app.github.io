package com.college.reminder.view;

import java.awt.Color;
import java.awt.Font;

/**
 * Centralized color palette and typography tokens for the Java Swing UI.
 */
public final class ThemePalette {

    public static final Color BG_APP = new Color(244, 246, 250);
    public static final Color BG_SIDEBAR = new Color(22, 33, 56);
    public static final Color BG_SIDEBAR_ACTIVE = new Color(43, 62, 102);
    public static final Color BG_CARD = Color.WHITE;
    public static final Color BORDER_LIGHT = new Color(222, 228, 238);

    public static final Color TEXT_PRIMARY = new Color(24, 34, 52);
    public static final Color TEXT_MUTED = new Color(102, 114, 134);
    public static final Color TEXT_SIDEBAR = new Color(225, 232, 245);

    public static final Color PRIMARY = new Color(37, 99, 235);
    public static final Color PRIMARY_DARK = new Color(29, 78, 216);
    public static final Color SUCCESS = new Color(22, 163, 74);
    public static final Color WARNING = new Color(217, 119, 6);
    public static final Color DANGER = new Color(220, 38, 38);
    public static final Color INFO = new Color(14, 116, 144);
    public static final Color PURPLE = new Color(124, 58, 237);

    public static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 22);
    public static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.BOLD, 15);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_KPI = new Font("Segoe UI", Font.BOLD, 28);

    private ThemePalette() {
    }
}
