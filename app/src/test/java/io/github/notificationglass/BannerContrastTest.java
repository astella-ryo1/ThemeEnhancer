package io.github.notificationglass;

/** Standalone contrast tests for banner text polarity. */
public final class BannerContrastTest {
    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        int aurora64 = 0xa3d6d8f1;
        check(NotificationOutline.solidFillPrefersDarkText(aurora64, false),
                "Aurora 64% over light backdrop must prefer dark text");
        check(NotificationOutline.solidFillPrefersDarkText(aurora64, true),
                "Aurora 64% over dark backdrop must prefer dark text");

        int violet64 = 0xa3fbf2ff;
        check(NotificationOutline.solidFillPrefersDarkText(violet64, false),
                "Violet 64% over light backdrop must prefer dark text");
        check(NotificationOutline.solidFillPrefersDarkText(violet64, true),
                "Violet 64% over dark backdrop must prefer dark text");

        int darkSolid64 = 0x952b4368;
        check(!NotificationOutline.solidFillPrefersDarkText(darkSolid64, true),
                "Dark solid 64% over dark backdrop must prefer white text");
        check(!NotificationOutline.solidFillPrefersDarkText(darkSolid64, false),
                "Dark solid 64% over light backdrop must prefer white text");

        int darkMode64 = 0xa31d2842;
        check(!NotificationOutline.solidFillPrefersDarkText(darkMode64, true),
                "Dark mode theme 64% over dark backdrop must prefer white text");
        check(!NotificationOutline.solidFillPrefersDarkText(darkMode64, false),
                "Dark mode theme 64% over light backdrop must prefer white text");

        System.out.println("BannerContrastTest PASS (8 assertions)");
    }
}
