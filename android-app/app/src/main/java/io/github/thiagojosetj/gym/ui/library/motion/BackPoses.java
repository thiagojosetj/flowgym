package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

final class BackPoses {
    private BackPoses() {}

    static void pullUp(Diagram d, boolean up) { hanging(d, up, true); }
    static void chinUp(Diagram d, boolean up) { hanging(d, up, false); }

    private static void hanging(Diagram d, boolean up, boolean wide) {
        float hand = wide ? 65 : 80;
        float y = up ? (wide ? 18 : 24) : 80;
        d.frame(38, 2, 38, 20);
        d.frame(162, 2, 162, 20);
        d.line(37, 20, 163, 20, 5, INK);
        Athlete.front(100, y, 100, y + 54)
                .arm(up ? (wide ? 53 : 62) : (hand + 80) / 2, up ? 45 : 50, hand, 20)
                .leg(89, y + 98, 95, y + 139).draw(d);
        if (wide) d.line(45, 20, 155, 20, 3, INK);
        else {
            d.line(75, 17, 85, 17, 3, INK);
            d.line(115, 17, 125, 17, 3, INK);
        }
    }

    static void latPulldown(Diagram d, boolean down) { pulldown(d, down, false); }
    static void closeGripLatPulldown(Diagram d, boolean down) { pulldown(d, down, true); }

    private static void pulldown(Diagram d, boolean down, boolean close) {
        float y = down ? 109 : 40;
        float hand = close ? 91 : 62;
        d.bench(71, 129, 163, 218);
        d.frame(100, 7, 100, 171);
        d.frame(61, 6, 139, 6);
        Athlete.front(100, 98, 100, 152)
                .arm(down ? (close ? 78 : 51) : (hand + 80) / 2, down ? (close ? 128 : 116) : 69, hand, y)
                .leg(81, 173, 81, 213).draw(d);
        d.pad(74, 148, 126, 148);
        d.cable(100, 8, 100, down ? 55 : y - 10);
        if (down) d.line(100, 55, 100, y - 10, 1.7f, INK);
        if (close) {
            d.line(89, y + 4, 100, y - 10, 4, INK);
            d.line(111, y + 4, 100, y - 10, 4, INK);
        } else {
            d.line(70, y - 3, 130, y - 3, 4, INK);
            d.line(70, y - 3, 53, y + 5, 4, INK);
            d.line(130, y - 3, 147, y + 5, 4, INK);
            d.line(100, y - 3, 100, y - 10, 4, INK);
        }
    }

    static void seatedCableRow(Diagram d, boolean pulled) {
        float x = pulled ? 71 : 109;
        d.bench(31, 84, 120, 142);
        d.frame(164, 57, 164, 142);
        d.pad(144, 138, 156, 110);
        Athlete.side(53, 53, 52, 108).leg(92, 90, 133, 116).foot(9, -12)
                .arm(pulled ? 38 : 80, pulled ? 82 : 67, x, 86).draw(d);
        d.cable(164, 100, x, 86);
        d.line(x - 2, 78, x + 2, 94, 4, INK);
    }

    static void barbellRow(Diagram d, boolean pulled) { bentRow(d, pulled, false); }
    static void tBarRow(Diagram d, boolean pulled) { bentRow(d, pulled, true); }

    private static void bentRow(Diagram d, boolean pulled, boolean anchored) {
        float x = pulled ? (anchored ? 98 : 87) : 110;
        float y = pulled ? (anchored ? 88 : 96) : 132;
        Athlete.side(111, 71, 65, 102).leg(96, 134, 85, 177)
                .arm(pulled ? 81 : 108, pulled ? 67 : 102, x, y).draw(d);
        if (anchored) {
            d.frame(14, 183, x + 6, y - 2);
            d.pulley(14, 183);
            d.line(x - 7, y, x + 10, y, 5, INK);
            d.wheel(x + 10, y, 16);
        } else {
            d.line(x - 9, y - 4, x + 11, y + 2, 6, PAD);
            d.wheel(x + 10, y + 2, 15);
        }
    }

    static void oneArmDumbbellRow(Diagram d, boolean pulled) {
        d.bench(35, 170, 107, 156);
        Athlete.side(132, 55, 77, 56).leg(70, 102, 65, 148)
                .otherLeg(81, 99, 41, 98).otherFoot(1, 4)
                .arm(pulled ? 101 : 130, pulled ? 44 : 85,
                        pulled ? 90 : 131, pulled ? 74 : 116)
                .otherArm(153, 76, 150, 103).draw(d);
        d.line(148, 104, 161, 104, 5, INK);
        d.dumbbell(pulled ? 90 : 131, pulled ? 74 : 116);
    }

    static void straightArmPulldown(Diagram d, boolean pulled) {
        float x = pulled ? 99 : 155;
        float y = pulled ? 114 : 35;
        d.frame(196, 1, 196, 194);
        d.cable(196, 7, x, y);
        Athlete.side(99, 53, 81, 106).arm(pulled ? 102 : 129, pulled ? 84 : 46, x, y)
                .leg(90, 148, 81, 191).draw(d);
        d.line(x - 4, y - 4, x + 6, y + 4, 5, INK);
    }

    static void barbellShrug(Diagram d, boolean lifted) {
        float y = lifted ? 42 : 51;
        Athlete.front(100, y, 100, 105).arm(77, y + 31, 76, y + 62)
                .leg(86, 148, 84, 191).draw(d);
        d.bar(100, y + 62, 54);
    }

    static void facePull(Diagram d, boolean pulled) {
        float x = pulled ? 74 : 115;
        float y = pulled ? 30 : 38;
        d.frame(176, 15, 176, 195);
        d.cable(176, 30, x + 12, y);
        Athlete.side(56, 51, 63, 106).arm(pulled ? 46 : 85, pulled ? 59 : 46, x, y)
                .otherArm(pulled ? 53 : 90, pulled ? 39 : 43, x + 4, y - 7)
                .leg(74, 150, 82, 194).otherLeg(70, 147, 53, 190).draw(d);
        d.line(x + 12, y, x, y + 3, 4, INK);
        d.line(x + 12, y, x + 4, y - 8, 4, INK);
    }

    static void chestSupportedDumbbellRow(Diagram d, boolean pulled) {
        d.frame(82, 132, 82, 185);
        d.frame(138, 87, 148, 185);
        d.pad(70, 137, 147, 78);
        float x = pulled ? 102 : 122;
        float y = pulled ? 105 : 138;
        Athlete.side(127, 76, 82, 109).leg(61, 148, 42, 188)
                .arm(pulled ? 97 : 123, pulled ? 74 : 107, x, y)
                .otherArm(pulled ? 109 : 145, pulled ? 68 : 104, x + 23, y - 6).draw(d);
        d.dumbbell(x + 23, y - 6);
        d.dumbbell(x, y);
    }
}
