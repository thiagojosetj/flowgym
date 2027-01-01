package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

final class ShoulderPoses {
    private ShoulderPoses() {}

    static void overheadPress(Diagram d, boolean up) {
        float y = up ? 14 : 84;
        Athlete.front(100, 75, 100, 130)
                .arm(up ? 74 : 69, up ? 45 : 104, 69, y)
                .leg(87, 174, 82, 217).draw(d);
        d.bar(100, y, 56);
    }

    static void dumbbellShoulderPress(Diagram d, boolean up) { press(d, up, false); }
    static void arnoldPress(Diagram d, boolean up) { press(d, up, true); }

    private static void press(Diagram d, boolean up, boolean rotated) {
        float x = up ? 86 : rotated ? 83 : 55;
        float y = up ? 16 : rotated ? 75 : 62;
        d.bench(69, 131, 143, 195);
        d.pad(77, 75, 77, 137);
        d.pad(123, 75, 123, 137);
        Athlete.front(100, 76, 100, 130)
                .arm(up ? 80 : x, up ? 47 : rotated ? 104 : 91, x, y)
                .leg(75, 151, 75, 190).draw(d);
        if (rotated && !up) {
            d.wheel(x, y, 9);
            d.wheel(200 - x, y, 9);
        } else {
            d.dumbbell(x, y);
            d.dumbbell(200 - x, y);
        }
    }

    static void lateralRaise(Diagram d, boolean up) {
        float x = up ? 18 : 66;
        float y = up ? 50 : 111;
        Athlete.front(100, 51, 100, 106)
                .arm(up ? 49 : 71, up ? 55 : 81, x, y)
                .leg(87, 149, 82, 193).draw(d);
        d.dumbbell(x, y);
        d.dumbbell(200 - x, y);
    }

    static void cableLateralRaise(Diagram d, boolean up) {
        float x = up ? 18 : 68;
        float y = up ? 52 : 111;
        d.frame(187, 46, 187, 195);
        Athlete.front(100, 51, 100, 106)
                .arm(up ? 49 : 72, up ? 55 : 81, x, y)
                .otherArm(132, 80, 116, 101)
                .leg(87, 149, 82, 193).draw(d);
        d.cable(187, 190, x, y);
        d.line(x - 3, y + 6, x + 3, y - 6, 4, INK);
    }

    static void rearDeltMachineFly(Diagram d, boolean open) {
        float x = open ? 21 : 85;
        d.bench(75, 125, 119, 169);
        d.frame(100, 3, 100, 163);
        d.frame(77, 3, 123, 3);
        d.frame(77, 3, x, 51);
        d.frame(123, 3, 200 - x, 51);
        Athlete.front(100, 51, 100, 106)
                .arm(open ? 49 : 75, 56, x, 50)
                .leg(74, 123, 72, 164).draw(d);
        d.pad(100, 58, 100, 92);
        d.line(x, 41, x, 60, 5, INK);
        d.line(200 - x, 41, 200 - x, 60, 5, INK);
    }

    static void frontRaise(Diagram d, boolean up) {
        float x = up ? 158 : 114;
        float y = up ? 51 : 109;
        Athlete.side(100, 51, 100, 106)
                .arm(up ? 127 : 104, up ? 54 : 82, x, y)
                .otherArm(up ? 132 : 115, up ? 46 : 77, x + 8, y - 12)
                .leg(105, 150, 99, 193).draw(d);
        d.wheel(x + 8, y - 12, 8);
        d.wheel(x, y, 9);
    }

    static void cableExternalRotation(Diagram d, boolean out) {
        float x = out ? 50 : 102;
        d.frame(175, 15, 175, 197);
        Athlete.front(100, 51, 100, 106)
                .arm(79, 82, x, out ? 80 : 86).otherArm(130, 80, 121, 109)
                .leg(87, 149, 82, 193).draw(d);
        d.cable(175, 82, x, out ? 80 : 86);
        d.line(x, out ? 74 : 80, x, out ? 86 : 92, 4, INK);
    }
}
