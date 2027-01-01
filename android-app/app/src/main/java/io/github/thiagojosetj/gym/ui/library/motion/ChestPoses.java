package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

/** Bench angles and projected arm spacing distinguish presses, flies and close grip. */
final class ChestPoses {
    private ChestPoses() {}

    private enum Grip { BAR, DUMBBELL }

    static void barbellBenchPress(Diagram d, boolean up) { press(d, up, 0, Grip.BAR); }
    static void inclineBarbellBenchPress(Diagram d, boolean up) { press(d, up, 1, Grip.BAR); }
    static void declineBarbellBenchPress(Diagram d, boolean up) { press(d, up, -1, Grip.BAR); }

    static void dumbbellBenchPress(Diagram d, boolean up) { press(d, up, 0, Grip.DUMBBELL); }
    static void inclineDumbbellPress(Diagram d, boolean up) { press(d, up, 1, Grip.DUMBBELL); }
    static void dumbbellFly(Diagram d, boolean up) { fly(d, up, false); }
    static void inclineDumbbellFly(Diagram d, boolean up) { fly(d, up, true); }

    // A view from above keeps abduction visible. In profile an open fly looks like a pullover.
    private static void fly(Diagram d, boolean closed, boolean incline) {
        int chest = incline ? 52 : 58;
        int x = closed ? 86 : 19;
        int y = closed ? chest + 4 : chest + 10;
        topViewBench(d, incline);
        Athlete.front(100, chest, 100, 112)
                .arm(closed ? 71 : 49, chest + (closed ? 16 : 1), x, y)
                .leg(74, incline ? 134 : 141, 66, incline ? 168 : 165).draw(d);
        d.wheel(x, y, 10);
        d.wheel(200 - x, y, 10);
        d.orient(incline ? -56 : -90);
    }

    private static void topViewBench(Diagram d, boolean incline) {
        d.frame(76, 35, 124, 35);
        d.frame(77, 128, 123, 128);
        d.line(100, 25, 100, incline ? 83 : 119, 42, INK);
        d.line(100, 25, 100, incline ? 83 : 119, 38, PAD);
        if (incline) {
            d.frame(100, 84, 100, 116);
            d.line(87, 122, 113, 122, 24, INK);
            d.line(87, 122, 113, 122, 20, PAD);
        }
    }

    static void closeGripBenchPress(Diagram d, boolean up) {
        topViewBench(d, false);
        int handY = up ? 57 : 77;
        Athlete.front(100, 57, 100, 112)
                .arm(up ? 77 : 73, up ? 68 : 85, 80, handY)
                .leg(74, 141, 66, 165).draw(d);
        d.bar(100, handY, up ? 77 : 68);
        d.orient(-90);
    }

    static Athlete lying(Diagram d, int slope) {
        if (slope < 0) {
            d.frame(44, 158, 42, 177);
            d.frame(127, 131, 133, 177);
            d.frame(136, 126, 172, 108);
            d.pad(16, 166, 138, 125);
            d.pad(160, 112, 165, 124);
            return Athlete.side(52, 138, 104, 120).leg(139, 97, 154, 132).foot(14, -9);
        }
        if (slope > 0) {
            d.frame(55, 104, 44, 170);
            d.frame(44, 164, 110, 158);
            d.pad(20, 81, 98, 134);
            d.bench(102, 126, 132, 172);
        } else {
            d.bench(16, 125, 132, 172);
        }
        return Athlete.side(slope > 0 ? 58 : 50, slope > 0 ? 90 : 120, 104, 120)
                .leg(146, 120, 150, 164);
    }

    private static void press(Diagram d, boolean up, int slope, Grip grip) {
        float x = slope == 1 ? 58 : slope == -1 ? 52 : 50;
        float y = slope == 1 ? 90 : slope == -1 ? 138 : 120;
        boolean weights = grip == Grip.DUMBBELL;
        float span = weights && up ? 13 : 19;
        float center = x + (up ? 1 : slope == -1 ? 14 : 9);
        float left = center - span;
        float right = center + span;
        float wrist = y - (up ? 57 : 20);
        float far = wrist - (up ? 5 : 8);
        Athlete body = lying(d, slope);
        if (up) {
            body.arm(x + span * 0.7f, y - 28, right, wrist)
                    .otherArm(x - span * 0.6f, y - 31, left, far);
        } else {
            body.arm(right, y + 10, right, wrist).otherArm(left, y + 3, left, far);
        }
        body.draw(d);
        if (weights) {
            d.dumbbell(left, far);
            d.dumbbell(right, wrist);
        } else {
            float extension = 15;
            d.line(left - extension, far - 5, right + extension, wrist + 5, 5, INK);
            d.line(left - extension, far - 5, right + extension, wrist + 5, 2, METAL);
            d.wheel(left - extension, far - 5, 11);
            d.wheel(right + extension, wrist + 5, 14);
        }
    }

    static void cableCrossover(Diagram d, boolean closed) {
        float x = closed ? 94 : 24;
        float y = closed ? 107 : 45;
        d.frame(0, 9, 0, 197);
        d.frame(200, 9, 200, 197);
        d.cable(0, 12, x, y);
        d.cable(200, 12, 200 - x, y);
        Athlete.front(100, 49, 100, 103).leg(80, 145, 76, 192)
                .otherLeg(113, 141, 129, 184)
                .arm(closed ? 78 : 52, closed ? 79 : 51, x, y).draw(d);
        d.line(x - 4, y - 2, x + 3, y + 3, 4, INK);
        d.line(204 - x, y - 2, 197 - x, y + 3, 4, INK);
    }

    static void machineChestPress(Diagram d, boolean out) {
        d.bench(55, 100, 118, 157);
        d.pad(50, 45, 50, 111);
        d.frame(33, 157, 33, 30);
        float hand = out ? 128 : 94;
        d.frame(33, 33, hand, 24);
        d.frame(hand, 24, hand, 53);
        d.pulley(33, 33);
        Athlete.side(66, 51, 66, 106).arm(out ? 97 : 59, out ? 60 : 79, hand, 62)
                .leg(110, 106, 116, 149).draw(d);
        d.line(hand, 51, hand, 72, 5, INK);
    }

    static void pecDeck(Diagram d, boolean closed) {
        float x = closed ? 94 : 24;
        d.frame(100, 6, 100, 166);
        d.frame(74, 6, 126, 6);
        d.bench(74, 126, 114, 167);
        d.pad(90, 49, 90, 105);
        d.pad(110, 49, 110, 105);
        d.frame(74, 6, closed ? 75 : x, 48);
        d.frame(126, 6, closed ? 125 : 200 - x, 48);
        if (closed) {
            d.frame(75, 48, x, 61);
            d.frame(125, 48, 200 - x, 61);
        }
        Athlete.front(100, 51, 100, 104).leg(77, 123, 77, 162)
                .arm(closed ? 74 : 51, 61, x, closed ? 64 : 53).draw(d);
        d.line(x, closed ? 55 : 43, x, 71, 5, INK);
        d.line(200 - x, closed ? 55 : 43, 200 - x, 71, 5, INK);
    }

    static void pushUp(Diagram d, boolean up) {
        Athlete.side(up ? 158 : 164, up ? 89 : 127, up ? 107 : 110, up ? 109 : 135)
                .arm(up ? 158 : 137, up ? 120 : 126, 158, 151)
                .leg(65, up ? 124 : 139, 21, 143).foot(4, 10).draw(d);
        d.line(155, 154, 170, 154, 4, INK);
    }

    static void chestDip(Diagram d, boolean up) {
        d.frame(138, 102, 138, 209);
        d.frame(127, 106, 127, 209);
        d.pad(93, 101, 138, 101);
        Athlete.side(up ? 103 : 122, up ? 43 : 83, up ? 90 : 95, up ? 96 : 130)
                .arm(up ? 98 : 93, up ? 74 : 78, 104, 104)
                .leg(up ? 95 : 97, up ? 140 : 174, up ? 54 : 55, up ? 156 : 190)
                .foot(7, 14).uprightHead().draw(d);
        d.line(86, 104, 127, 104, 6, INK);
    }
}
