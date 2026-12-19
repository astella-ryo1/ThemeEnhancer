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
}
