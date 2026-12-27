package io.github.notificationglass;

enum Style {
    GLASS("系统默认"),
    COLOR("纯色"),
    LIQUID_GLASS("液态玻璃"),
    FLAT_GLASS("玻璃"),
    OFF("保持原样");

    final String label;

    Style(String label) {
        this.label = label;
    }

    static boolean isProgrammatic(Style style) {
        return style == COLOR || style == LIQUID_GLASS || style == FLAT_GLASS;
    }

    static boolean canAutoApplyShade(Style style, boolean materialHooksInstalled,
            boolean hasInputs, boolean supportedShade) {
        if (style == null || style == OFF) {
            return false;
        }
        if (!materialHooksInstalled) {
            return isProgrammatic(style);
        }
        return hasInputs && supportedShade;
    }
}
