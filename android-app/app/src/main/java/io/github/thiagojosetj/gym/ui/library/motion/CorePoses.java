package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

/** Profile views except for the two-handed rotation across the chest. */
final class CorePoses {
    private CorePoses() {}

    static void plank(Diagram d, boolean second) {
        // Elbows and toes stay planted as the knees lift away from the mat.
        Athlete pose = second
                ? Athlete.side(145, 64, 90, 71).leg(46, 77, 3, 83)
                : Athlete.side(145, 64, 93, 82).leg(51, 93, 8, 83);
        pose.arm(145, 94, 176, 95).foot(-2, 13).draw(d);
    }

    static void crunch(Diagram d, boolean second) {
        Athlete pose = second
                ? Athlete.side(55, 65, 105, 88).arm(76, 43, 46, 47)
                : Athlete.side(50, 86, 105, 88).arm(65, 60, 38, 74);
        pose.leg(132, 53, 153, 92).draw(d);
    }

    static void hangingLegRaise(Diagram d, boolean second) {
        d.frame(72, 22, 162, 22);
        d.frame(72, 22, 72, 7);
        d.frame(162, 22, 162, 7);
        Athlete pose = second
                ? Athlete.side(100, 81, 105, 136).leg(149, 134, 193, 136).foot(5, -15)
                : Athlete.side(100, 81, 100, 136).leg(104, 180, 103, 224).foot(13, 8);
        pose.arm(109, 52, 118, 22).otherArm(116, 53, 126, 22).draw(d);
    }

    static void cableCrunch(Diagram d, boolean second) {
        d.frame(221, -46, 221, 97);
        d.frame(201, 97, 233, 97);
        d.frame(206, -39, 221, -39);
        int gripX = second ? 179 : 151;
        int gripY = second ? 80 : -11;
        int joinX = gripX + 16;
        int joinY = gripY - 13;
        d.cable(206, -39, joinX, joinY);
        d.line(joinX, joinY, gripX + 7, gripY - 3, 4, PAD);
        Athlete pose = second
                ? Athlete.side(164, 68, 112, 51).arm(148, 81, gripX, gripY)
                : Athlete.side(133, 0, 112, 51).arm(157, 19, gripX, gripY);
        pose.leg(125, 93, 81, 93).foot(-16, 0).draw(d);
        d.line(joinX, joinY, gripX, gripY, 3, INK);
        d.dot(new Point(gripX - 4, gripY + 3), 3.5f, PAD);
    }

    static void backExtension(Diagram d, boolean second) {
        // The pad supports the upper thighs, leaving the hip free to pivot.
        d.frame(40, 180, 153, 180);
        d.frame(55, 179, 127, 107);
        d.frame(124, 180, 124, 119);
        d.pad(104, 126, 126, 104);
        d.pad(51, 159, 70, 178);
        Athlete pose = second
                ? Athlete.side(161, 50, 122, 89).arm(157, 79, 174, 57)
                : Athlete.side(161, 128, 122, 89).arm(132, 124, 154, 141);
        pose.leg(91, 120, 60, 151).foot(12, 12).draw(d);
        d.frame(55, 142, 59, 165);
        d.pad(55, 142, 65, 132);
    }

    static void rollout(Diagram d, boolean second) {
        int axle = second ? 202 : 133;
        d.wheel(axle, 86, 14);
        Athlete pose = second
                ? Athlete.side(150, 50, 101, 76).arm(175, 69, axle, 86)
                : Athlete.side(111, 28, 60, 49).arm(124, 56, axle, 86);
        pose.leg(60, 93, 16, 93).foot(-16, 0).draw(d);
    }

    static void woodchopper(Diagram d, boolean second) {
        d.frame(15, 6, 15, 198);
        d.frame(4, 198, 33, 198);
        d.frame(15, 13, 26, 13);
        int gripX = second ? 181 : 65;
        int gripY = second ? 94 : 48;
        d.cable(26, 13, gripX - 9, gripY - 2);
        d.line(gripX - 9, gripY - 2, gripX + 3, gripY + 3, 4, INK);
        Athlete pose = second
                ? Athlete.front(140, 56, 126, 107).turnToward(true).arm(157, 74, gripX, gripY)
                        .otherArm(162, 77, gripX - 5, gripY + 4)
                : Athlete.front(107, 53, 119, 107).turnToward(false).arm(86, 53, gripX + 5, gripY + 4)
                        .otherArm(90, 45, gripX, gripY);
        pose.leg(96, 149, 91, 193).otherLeg(150, 149, 155, 193).draw(d);
    }

    static void goodMorning(Diagram d, boolean second) {
        // Looking down the bar: the near plate covers the grip, just behind the shoulders.
        int barX = second ? 124 : 93;
        int barY = second ? 82 : 49;
        Athlete pose = second
                ? Athlete.side(127, 93, 75, 111).arm(100, 106, barX, barY)
                : Athlete.side(103, 50, 100, 105).arm(79, 70, barX, barY);
        pose.leg(109, second ? 143 : 149, 99, 193).draw(d);
        d.wheel(barX, barY, 17);
    }

    static void superman(Diagram d, boolean second) {
        Athlete pose = second
                ? Athlete.side(145, 72, 92, 88).arm(171, 50, 201, 43)
                        .leg(49, 78, 6, 67).foot(-16, 0)
                : Athlete.side(147, 86, 92, 88).arm(174, 70, 205, 73)
                        .leg(48, 92, 4, 93).foot(-16, 0);
        pose.otherArm(second ? 173 : 178, second ? 71 : 94,
                second ? 204 : 208, second ? 63 : 95).draw(d);
    }
}
