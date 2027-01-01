package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

final class ArmPoses {
    private ArmPoses() {}

    static void barbellCurl(Diagram d, boolean up) { curl(d, up, false); }
    static void reverseBarbellCurl(Diagram d, boolean up) { curl(d, up, true); }

    private static void curl(Diagram d, boolean up, boolean reverse) {
        float y = up ? 60 : 113;
        float hand = up ? 81 : 78;
        Athlete.front(100, 51, 100, 106).arm(75, 82, hand, y)
                .leg(87, 150, 83, 194).draw(d);
        if (reverse) ezBar(d, 100, y);
        else d.bar(100, y, 51);
        for (float x : new float[]{hand, 200 - hand}) {
            d.line(x, y + (reverse ? -2 : 2), x, y, 7, INK);
            d.line(x, y + (reverse ? -2 : 2), x, y, 5, METAL);
        }
    }

    private static void ezBar(Diagram d, float x, float y) {
        for (int i : new int[]{-1, 1}) {
            d.line(x, y - 4, x + i * 13, y + 3, 4, PAD);
            d.line(x + i * 13, y + 3, x + i * 28, y - 3, 4, PAD);
            d.line(x + i * 28, y - 3, x + i * 38, y, 4, PAD);
            d.line(x + i * 38, y, x + i * 52, y, 4, INK);
            d.line(x + i * 44, y - 12, x + i * 44, y + 12, 7, INK);
            d.line(x + i * 44, y - 10, x + i * 44, y + 10, 3, STEEL);
        }
    }

    static void dumbbellCurl(Diagram d, boolean alternate) {
        float x = alternate ? 69 : 83;
        float y = alternate ? 112 : 58;
        float otherX = alternate ? 117 : 131;
        float otherY = alternate ? 58 : 112;
        Athlete.front(100, 51, 100, 106)
                .arm(74, 82, x, y).otherArm(126, 82, otherX, otherY)
                .leg(86, 149, 83, 193).draw(d);
        d.dumbbell(x, y);
        d.dumbbell(otherX, otherY);
    }

    static void hammerCurl(Diagram d, boolean up) {
        float x = up ? 106 : 90;
        float y = up ? 58 : 111;
        Athlete.side(85, 51, 85, 106).arm(83, 82, x, y)
                .otherArm(94, 79, x + 13, y - 9).leg(88, 149, 80, 193).draw(d);
        d.dumbbell(x + 13, y - 9);
        d.dumbbell(x, y);
    }

    static void preacherCurl(Diagram d, boolean up) {
        float x = up ? 108 : 136;
        float y = up ? 47 : 99;
        d.bench(31, 69, 113, 151);
        d.frame(108, 86, 108, 151);
        d.pad(84, 65, 124, 99);
        Athlete.side(83, 51, 60, 101).leg(101, 105, 126, 143)
                .arm(110, 72, x, y).uprightHead().draw(d);
        d.line(x - 6, y - 2, x + 10, y + 2, 4, PAD);
        d.wheel(x + 10, y + 2, 11);
    }

    static void tricepsPushdown(Diagram d, boolean down) {
        float x = down ? 86 : 111;
        float y = down ? 111 : 78;
        d.frame(158, 3, 158, 197);
        d.cable(158, 5, x, y);
        Athlete.side(84, 51, 69, 105).arm(80, 81, x, y)
                .leg(72, 150, 67, 193).draw(d);
        d.line(x - 6, y - 4, x + 6, y + 4, 5, INK);
    }

    static void overheadTricepsExtension(Diagram d, boolean up) {
        float x = up ? 78 : 53;
        float y = up ? 16 : 69;
        d.bench(68, 120, 142, 182);
        d.pad(63, 88, 63, 133);
        Athlete.side(81, 76, 81, 130).arm(76, 46, x, y)
                .leg(124, 131, 128, 174).draw(d);
        d.line(x, y, x, y + 18, 5, INK);
        d.line(x - 7, y - 2, x + 7, y - 2, 7, PAD);
        d.line(x - 7, y + 19, x + 7, y + 19, 7, PAD);
    }

    static void skullCrusher(Diagram d, boolean up) {
        float x = up ? 38 : 14;
        float y = up ? 61 : 98;
        ChestPoses.lying(d, 0).arm(42, 91, x, y).draw(d);
        d.line(x - 6, y - 2, x + 8, y + 1, 4, PAD);
        d.wheel(x + 8, y + 1, 10);
    }

    static void benchDip(Diagram d, boolean up) {
        d.bench(8, 67, 94, 144);
        Athlete.side(up ? 78 : 93, up ? 35 : 62, up ? 88 : 94, up ? 88 : 114)
                .arm(up ? 69 : 62, up ? 62 : 60, 62, 89)
                .leg(up ? 125 : 137, up ? 111 : 124, up ? 162 : 179, 136)
                .foot(12, -11).draw(d);
    }

    static void wristCurl(Diagram d, boolean up) { wrist(d, up, false); }
    static void reverseWristCurl(Diagram d, boolean up) { wrist(d, up, true); }

    private static void wrist(Diagram d, boolean up, boolean reverse) {
        float y = up ? (reverse ? 73 : 76) : (reverse ? 91 : 98);
        d.bench(24, 71, 116, 155);
        Athlete.side(76, 54, 52, 104).arm(80, 85, 108, 87).otherArm(83, 83, 115, y - 2)
                .leg(94, 104, 98, 147).draw(d);
        d.line(108, 87, 117, y, 8, INK);
        d.line(108, 87, 117, y, 5, METAL);
        d.line(109, y - 1, 127, y + 2, 4, PAD);
        d.wheel(127, y + 2, 10);
        d.line(114, y + (reverse ? -3 : 3), 119, y + (reverse ? -3 : 3), 5, INK);
    }

    static void inclineDumbbellCurl(Diagram d, boolean up) {
        float x = up ? 66 : 40;
        float y = up ? 73 : 128;
        d.bench(89, 130, 121, 161);
        d.frame(45, 80, 42, 161);
        d.pad(26, 61, 90, 125);
        Athlete.side(53, 69, 91, 109).arm(46, 98, x, y)
                .leg(133, 110, 139, 153).draw(d);
        d.dumbbell(x, y);
    }

    static void cableBicepsCurl(Diagram d, boolean up) {
        float x = up ? 97 : 86;
        float y = up ? 62 : 111;
        d.frame(152, 41, 152, 196);
        d.cable(152, 190, x, y);
        Athlete.side(70, 51, 70, 106).arm(75, 82, x, y)
                .leg(76, 149, 68, 193).draw(d);
        d.line(x - 6, y - 3, x + 6, y + 3, 5, INK);
    }

    static void cableOverheadTricepsExtension(Diagram d, boolean out) {
        float x = out ? 143 : 79;
        float y = out ? 10 : 22;
        d.frame(24, 51, 24, 206);
        d.cable(24, 95, x, y);
        Athlete.side(103, 61, 77, 109).arm(118, 29, out ? x : 87, y)
                .leg(105, 146, 99, 190).otherLeg(74, 149, 48, 186).draw(d);
        d.line(x, y, out ? x + 5 : 87, y + 4, 4, INK);
    }
}
