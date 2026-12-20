package com.sladedroid;

/** Color palettes. All UI is drawn from these values (no XML themes needed). */
final class Theme {
    static final String[] NAMES = {"Silver", "Dark", "AMOLED", "Doom"};
    static int bg, surface, text, sub, accent, bar, barText, line, sel;
    static boolean dark;

    static void apply(int id) {
        switch (id) {
            case 1: dark = true; bg = 0xFF1E1F22; surface = 0xFF26282C; text = 0xFFE6E6E6; sub = 0xFF9AA0A6; accent = 0xFF64B5F6; bar = 0xFF2D3035; barText = 0xFFEEEEEE; line = 0xFF383B40; sel = 0x4464B5F6; break;
            case 2: dark = true; bg = 0xFF000000; surface = 0xFF0A0A0A; text = 0xFFE0E0E0; sub = 0xFF8A8A8A; accent = 0xFF4DD0E1; bar = 0xFF101010; barText = 0xFFEEEEEE; line = 0xFF222222; sel = 0x444DD0E1; break;
            case 3: dark = true; bg = 0xFF1A1210; surface = 0xFF241816; text = 0xFFEBD9C8; sub = 0xFFA48E7C; accent = 0xFFE53935; bar = 0xFF3A1512; barText = 0xFFFFE0CC; line = 0xFF3A2A26; sel = 0x44E53935; break;
            default: dark = false; bg = 0xFFEEF0F2; surface = 0xFFFFFFFF; text = 0xFF212121; sub = 0xFF757575; accent = 0xFF455A64; bar = 0xFFD3D8DC; barText = 0xFF263238; line = 0xFFDADDE0; sel = 0x33455A64; break;
        }
    }
}
