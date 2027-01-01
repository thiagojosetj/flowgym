package io.github.thiagojosetj.gym.ui.library.motion;

/** The supports stay put across frames. Bars viewed end-on show their nearest plate. */
final class LowerPoses {
    private LowerPoses() {}

    static void backSquat(Diagram d, boolean second) {
        if (second) {
            Athlete.side(108, 98, 78, 145).uprightHead().arm(81, 111, 99, 90).leg(122, 151, 105, 193).draw(d);
            d.wheel(99, 90, 13);
        } else {
            Athlete.side(108, 50, 104, 105).arm(82, 65, 101, 42).leg(107, 149, 105, 193).draw(d);
            d.wheel(101, 42, 13);
        }
    }

    static void frontSquat(Diagram d, boolean second) {
        if (second) {
            Athlete.side(104, 92, 87, 145).arm(136, 94, 115, 88).leg(130, 149, 115, 193).draw(d);
            d.line(110, 85, 124, 90, 5, Diagram.INK);
            d.wheel(124, 90, 14);
        } else {
            Athlete.side(108, 50, 114, 105).arm(138, 49, 114, 43).leg(116, 149, 115, 193).draw(d);
            d.line(113, 43, 128, 48, 5, Diagram.INK);
            d.wheel(128, 48, 14);
        }
    }

    static void legPress(Diagram d, boolean second) {
        pressSeat(d);
        int x = second ? 155 : 126;
        int y = second ? 100 : 119;
        d.pad(x - 5, y - 21, x + 25, y + 24);
        d.wheel(x + 18, y + 6, 13);
        Athlete.side(44, 106, 80, 148).arm(46, 135, 74, 148)
                .leg(second ? 113 : 89, second ? 118 : 105, x, y).foot(11, 16).draw(d);
    }

    private static void pressSeat(Diagram d) {
        d.frame(28, 173, 212, 173);
        d.frame(82, 173, 191, 101);
        d.frame(53, 173, 53, 138);
        d.pad(29, 112, 66, 159);
        d.pad(66, 159, 102, 159);
    }

    static void legExtension(Diagram d, boolean second) {
        legSeat(d);
        int x = second ? 164 : 120;
        int y = second ? 120 : 164;
        d.frame(120, 120, x + (second ? -4 : 9), y - (second ? 9 : 4));
        Athlete.side(71, 65, 76, 120).arm(55, 92, 74, 117)
                .leg(120, 120, x, y).foot(second ? 5 : 18, second ? -17 : -2).draw(d);
        d.pulley(120, 120);
        d.wheel(x + (second ? -4 : 9), y - (second ? 9 : 4), 8);
    }

    static void seatedLegCurl(Diagram d, boolean second) {
        legSeat(d);
        int x = second ? 105 : 164;
        int y = second ? 161 : 120;
        d.frame(120, 120, x - 5, y + 9);
        Athlete.side(69, 65, 76, 120).arm(88, 89, 100, 114)
                .leg(120, 120, x, y).foot(second ? 17 : 3, second ? 6 : -18).draw(d);
        d.pad(89, 105, 109, 105);
        d.wheel(x - 5, y + 9, 8);
    }

    private static void legSeat(Diagram d) {
        d.frame(45, 183, 133, 183);
        d.frame(67, 180, 67, 127);
        d.pad(55, 61, 61, 132);
        d.pad(61, 132, 110, 132);
    }

    static void lyingLegCurl(Diagram d, boolean second) {
        d.bench(81, 170, 126, 174);
        int x = second ? 97 : 39;
        int y = second ? 73 : 122;
        int rollerX = second ? x + 10 : x + 2;
        int rollerY = second ? y + 4 : y - 10;
        d.frame(78, 115, rollerX, rollerY);
        Athlete.side(173, 111, 119, 113).arm(189, 136, 166, 145)
                .leg(78, 115, x, y).foot(second ? -16 : 1, second ? -7 : 18).draw(d);
        d.wheel(rollerX, rollerY, 8);
    }

    static void romanianDeadlift(Diagram d, boolean second) {
        hinge(d, second, true);
    }

    static void dumbbellRomanianDeadlift(Diagram d, boolean second) {
        hinge(d, second, false);
    }

    private static void hinge(Diagram d, boolean bent, boolean barbell) {
        int x = bent ? 125 : 119;
        int y = bent ? 151 : 110;
        if (bent) {
            Athlete.side(129, 91, 78, 112).arm(127, 121, x, y).leg(111, 143, 103, 193).draw(d);
        } else {
            Athlete.side(103, 51, 103, 106).arm(108, 81, x, y).leg(108, 149, 103, 193).draw(d);
        }
        if (barbell) d.wheel(x, y, 13);
        else d.dumbbell(x, y);
    }

    static void deadlift(Diagram d, boolean second) {
        if (second) {
            Athlete.side(105, 50, 104, 105).arm(112, 80, 120, 110).leg(105, 149, 105, 193).draw(d);
            d.wheel(120, 110, 21);
        } else {
            Athlete.side(130, 119, 83, 146).uprightHead().arm(125, 149, 120, 180).leg(126, 154, 105, 193).draw(d);
            d.wheel(120, 180, 21);
        }
    }

    static void hipThrust(Diagram d, boolean second) {
        d.bench(25, 70, 146, 201);
        if (second) {
            Athlete.side(65, 135, 120, 135).arm(90, 119, 116, 129).leg(164, 138, 165, 193).draw(d);
            d.wheel(120, 129, 17);
        } else {
            Athlete.side(65, 135, 112, 162).arm(93, 134, 113, 156).leg(154, 149, 165, 193).draw(d);
            d.wheel(112, 156, 17);
        }
    }

    static void bulgarianSplitSquat(Diagram d, boolean second) {
        d.bench(20, 61, 159, 201);
        if (second) {
            Athlete.side(114, 86, 97, 139).arm(115, 116, 116, 147)
                    .otherLeg(78, 179, 44, 151).otherFoot(-17, 2)
                    .leg(140, 149, 134, 193).draw(d);
            d.dumbbell(116, 147);
        } else {
            Athlete.side(114, 58, 105, 112).arm(113, 88, 114, 119)
                    .otherLeg(85, 151, 44, 151).otherFoot(-17, 2)
                    .leg(127, 150, 134, 193).draw(d);
            d.dumbbell(114, 119);
        }
    }

    static void walkingLunge(Diagram d, boolean second) {
        Athlete body = Athlete.side(111, 94, 102, 148).arm(109, 124, 108, 155);
        if (second) {
            body.otherLeg(146, 150, 148, 193).otherFoot(17, 0)
                    .leg(86, 188, 45, 175).foot(9, 20);
        } else {
            body.otherLeg(86, 188, 45, 175).otherFoot(9, 20)
                    .leg(146, 150, 148, 193).foot(17, 0);
        }
        body.draw(d);
        d.dumbbell(108, 155);
    }

    static void hipAdductionMachine(Diagram d, boolean second) {
        thighMachine(d, !second, true);
    }

    static void hipAbductionMachine(Diagram d, boolean second) {
        thighMachine(d, second, false);
    }

    private static void thighMachine(Diagram d, boolean wide, boolean innerPads) {
        d.frame(68, 160, 132, 160);
        d.frame(100, 160, 100, 86);
        d.pad(100, 55, 100, 108);
        d.pad(73, 116, 127, 116);
        int knee = wide ? 46 : 15;
        int y = wide ? 121 : 132;
        int contact = knee + (innerPads ? -10 : 10);
        for (int sign : new int[]{-1, 1}) {
            int x = 100 + sign * contact;
            d.frame(100, 151, x, y);
            d.pad(x, y - 8, x, y + 6);
        }
        Athlete.front(100, 50, 100, 105).arm(63, 79, 68, 109)
                .leg(100 - knee, y, 100 - knee, y + 41).draw(d);
    }

    static void hackSquat(Diagram d, boolean second) {
        d.frame(28, 33, 132, 177);
        d.frame(22, 200, 181, 200);
        d.frame(132, 177, 132, 200);
        d.frame(28, 33, 28, 200);
        d.pad(128, 184, 174, 152);
        int x = second ? 52 : 84;
        int y = second ? 46 : 90;
        d.pad(x - 10, y + 6, x + 26, y + 55);
        d.pad(x - 3, y - 10, x + 19, y - 10);
        Athlete.side(x, y, x + 32, y + 45).arm(x + 26, y + 16, x + 17, y - 9)
                .leg(second ? 123 : 155, second ? 117 : 119, 145, 162).foot(16, -10).draw(d);
    }

    static void gobletSquat(Diagram d, boolean second) {
        if (second) {
            Athlete.front(100, 89, 100, 144).arm(73, 115, 95, 99).leg(58, 150, 67, 193).draw(d);
        } else {
            Athlete.front(100, 55, 100, 110).arm(73, 81, 95, 65).leg(76, 150, 67, 193).draw(d);
        }
        int y = second ? 99 : 65;
        d.line(100, y - 7, 100, y + 10, 5, Diagram.METAL);
        d.pad(92, y - 8, 108, y - 8);
        d.pad(92, y + 12, 108, y + 12);
    }

    static void nordicHamstringCurl(Diagram d, boolean second) {
        d.frame(26, 186, 111, 186);
        d.frame(30, 186, 30, 159);
        d.pad(30, 159, 53, 159);
        d.pad(81, 178, 105, 178);
        if (second) {
            Athlete.side(181, 124, 132, 149).arm(206, 141, 201, 172)
                    .leg(93, 169, 49, 170).foot(-16, 5).draw(d);
        } else {
            Athlete.side(93, 70, 93, 125).arm(109, 95, 129, 118)
                    .leg(93, 169, 49, 170).foot(-16, 5).draw(d);
        }
    }

    static void cableGluteKickback(Diagram d, boolean second) {
        d.frame(182, 51, 182, 197);
        d.frame(151, 197, 204, 197);
        d.pad(176, 79, 176, 100);
        int x = second ? 36 : 97;
        int y = second ? 162 : 193;
        d.cable(182, 182, x, y - 7);
        Athlete.side(125, 55, 102, 106).arm(148, 76, 176, 89)
                .otherLeg(113, 149, 112, 193).leg(second ? 68 : 99, second ? 134 : 149, x, y)
                .foot(16, second ? 7 : 0).otherFoot(16, 0).draw(d);
        d.line(x - 6, y - 7, x + 6, y - 7, 6, Diagram.PAD);
    }

    static void sumoDeadlift(Diagram d, boolean second) {
        if (second) {
            Athlete.front(100, 58, 100, 113).arm(80, 88, 81, 119).leg(69, 152, 58, 193).draw(d);
            d.bar(100, 119, 73);
        } else {
            Athlete.front(100, 124, 100, 151).arm(81, 151, 81, 185).leg(48, 150, 58, 193).draw(d);
            d.bar(100, 185, 73);
        }
    }

    static void cableHipAdduction(Diagram d, boolean second) {
        d.frame(30, 45, 30, 199);
        d.frame(12, 199, 44, 199);
        int x = second ? 147 : 57;
        int y = second ? 188 : 179;
        d.cable(30, 181, x, y - 6);
        Athlete.front(111, 51, 111, 106).arm(62, 64, 31, 68)
                .otherArm(143, 79, 123, 101)
                .otherLeg(124, 150, 124, 193).leg(second ? 118 : 78, second ? 147 : 141, x, y).draw(d);
        d.line(x - 6, y - 6, x + 6, y - 6, 6, Diagram.PAD);
    }

    static void sumoDumbbellSquat(Diagram d, boolean second) {
        if (second) {
            Athlete.front(100, 95, 100, 150).arm(76, 124, 95, 148).leg(46, 152, 50, 193).draw(d);
        } else {
            Athlete.front(100, 55, 100, 110).arm(76, 84, 95, 113).leg(70, 151, 50, 193).draw(d);
        }
        int y = second ? 148 : 113;
        d.line(100, y, 100, y + 23, 5, Diagram.STEEL);
        d.pad(92, y, 108, y);
        d.pad(92, y + 24, 108, y + 24);
        d.line(100, y + 5, 100, y + 19, 3, Diagram.METAL);
    }

    static void standingCalfRaise(Diagram d, boolean second) {
        calfStep(d);
        d.frame(53, 28, 53, 212);
        d.frame(53, 212, 124, 212);
        int shift = second ? 15 : 0;
        d.frame(53, 42 - shift, 105, 42 - shift);
        d.pad(90, 42 - shift, 106, 42 - shift);
        Athlete.side(99, 53 - shift, 100, 108 - shift)
                .arm(124, 67 - shift, 116, 41 - shift)
                .leg(102, 152 - shift, second ? 109 : 100, 196 - shift)
                .foot(second ? 8 : 18, second ? 14 : -3).draw(d);
        d.line(105, 42 - shift, 116, 41 - shift, 4, Diagram.INK);
    }

    static void seatedCalfRaise(Diagram d, boolean second) {
        d.bench(20, 73, 152, 212);
        d.frame(40, 211, 139, 211);
        d.frame(36, 211, 36, 174);
        int y = second ? 125 : 139;
        d.frame(36, 174, 137, y);
        d.frame(99, y, 99, 150);
        d.wheel(137, y, 13);
        d.pad(83, y, 106, y);
        d.pad(108, 202, 132, 202);
        d.frame(121, 204, 121, 211);
        Athlete.side(55, 85, 56, 140).arm(83, 95, 98, y - 4)
                .leg(100, second ? 137 : 151, second ? 109 : 100, second ? 181 : 196)
                .foot(second ? 8 : 18, second ? 14 : -3).draw(d);
    }

    private static void calfStep(Diagram d) {
        d.frame(113, 202, 113, 212);
        d.frame(133, 202, 133, 212);
        d.pad(111, 202, 133, 202);
    }

    static void legPressCalfRaise(Diagram d, boolean second) {
        pressSeat(d);
        int x = second ? 167 : 154;
        int y = second ? 93 : 102;
        d.pad(x - 12, y - 23, x + 14, y + 14);
        d.wheel(x + 6, y - 16, 12);
        Athlete.side(44, 106, 80, 148).arm(64, 129, 88, 144)
                .leg(113, 118, 154, 102).foot(second ? 17 : 7, second ? 4 : 15).draw(d);
    }

    static void singleLegCalfRaise(Diagram d, boolean second) {
        calfStep(d);
        d.frame(157, 56, 157, 212);
        d.frame(148, 212, 168, 212);
        int shift = second ? 15 : 0;
        Athlete.side(99, 53 - shift, 100, 108 - shift)
                .otherArm(133, 63 - shift, 157, 82 - shift).arm(93, 83 - shift, 91, 113 - shift)
                .otherLeg(112, 150 - shift, 73, 171 - shift).otherFoot(13, 10)
                .leg(102, 152 - shift, second ? 109 : 100, 196 - shift)
                .foot(second ? 8 : 18, second ? 14 : -3).draw(d);
        d.dumbbell(91, 113 - shift);
    }
}
