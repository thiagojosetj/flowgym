package io.github.thiagojosetj.gym.ui.library.motion;

import static io.github.thiagojosetj.gym.ui.library.motion.Diagram.*;

import java.util.Objects;

/**
 * A jointed, clothed figure. Coordinates are local to one exercise, in screen order (y down).
 * Shoulder and hip midpoints orient the torso, including when lying down. The far limbs
 * default to a mirror in front view or a small depth offset in profile.
 */
final class Athlete {
    private static final int SKIN = 0xffd5e4ed;
    private static final int SHADE = 0xff93aebe;
    private static final int KIT = 0xff006b5a;
    private static final int SHORTS = 0xff294356;
    private record Joint(Point bend, Point end) {}

    private final Point shoulder;
    private final Point hip;
    private final Point up;
    private final boolean front;
    private Point neck;
    private float turn;
    private Joint arm, leg, farArm, farLeg;
    private Point foot, farFoot;

    static Athlete side(float sx, float sy, float hx, float hy) {
        return new Athlete(false, sx, sy, hx, hy);
    }

    static Athlete front(float sx, float sy, float hx, float hy) {
        return new Athlete(true, sx, sy, hx, hy);
    }

    private Athlete(boolean front, float sx, float sy, float hx, float hy) {
        this.front = front;
        shoulder = new Point(sx, sy);
        hip = new Point(hx, hy);
        up = hip.unitTo(shoulder);
        neck = up;
        foot = front ? new Point(-10, 2) : new Point(16, 1);
    }

    Athlete turnToward(boolean right) {
        turn = right ? 1 : -1;
        neck = new Point(turn * 0.29f, -0.96f);
        return this;
    }

    Athlete uprightHead() { neck = new Point(0, -1); return this; }

    Athlete arm(float ex, float ey, float wx, float wy) {
        arm = new Joint(new Point(ex, ey), new Point(wx, wy));
        return this;
    }

    Athlete otherArm(float ex, float ey, float wx, float wy) {
        farArm = new Joint(new Point(ex, ey), new Point(wx, wy));
        return this;
    }

    Athlete leg(float kx, float ky, float ax, float ay) {
        leg = new Joint(new Point(kx, ky), new Point(ax, ay));
        return this;
    }

    Athlete otherLeg(float kx, float ky, float ax, float ay) {
        farLeg = new Joint(new Point(kx, ky), new Point(ax, ay));
        return this;
    }

    Athlete foot(float dx, float dy) { foot = new Point(dx, dy); return this; }
    Athlete otherFoot(float dx, float dy) { farFoot = new Point(dx, dy); return this; }

    private Point far(Point p) {
        return front ? new Point(2 * shoulder.x() - p.x(), p.y()) : p.offset(7, -3);
    }

    private Joint opposite(Joint near, Joint other) {
        return other != null ? other : new Joint(far(near.bend), far(near.end));
    }

    void draw(Diagram d) {
        Objects.requireNonNull(arm);
        Objects.requireNonNull(leg);
        Point across = up.normal();
        float span = front ? (turn == 0 ? 20 : 12) : 3;
        float width = front ? 10 : 2;
        Point shoe = farFoot != null ? farFoot : front ? new Point(-foot.x(), foot.y()) : foot;
        leg(d, hip.along(across, width), opposite(leg, farLeg), shoe, true);
        if (!front) arm(d, shoulder.along(across, span), opposite(arm, farArm), true);
        leg(d, hip.along(across, -width), leg, foot, false);
        head(d);
        jersey(d, across);
        if (front) arm(d, shoulder.along(across, span), opposite(arm, farArm), false);
        arm(d, shoulder.along(across, -span), arm, false);
    }

    private void head(Diagram d) {
        Point chin = shoulder.along(neck, 15);
        Point crown = shoulder.along(neck, 23);
        Point forward = neck.normal();
        d.segment(shoulder, chin, 7, 5.5f, INK);
        d.segment(shoulder, chin, 5.7f, 4.5f, SHADE);
        if (!front) {
            chin = chin.along(forward, 4);
            crown = crown.along(forward, 2);
        }
        d.segment(crown, chin, 11, 8, INK);
        d.segment(crown, chin, 9.7f, 6.8f, SKIN);
        Point top = crown.along(neck, 2);
        d.segment(top.along(forward, -4), top.along(forward, 4), 6.6f, 6.1f, PAD);
        if (!front) {
            d.segment(top.along(forward, -3), crown.along(forward, -6).along(neck, -4),
                    6.6f, 3.8f, PAD);
            d.dot(crown.along(neck, -5).along(forward, -2), 2.4f, SHADE);
        }
    }

    private void jersey(Diagram d, Point across) {
        Point chest = shoulder.toward(hip, 0.22f);
        Point waist = shoulder.toward(hip, 0.84f);
        float top = front ? (turn == 0 ? 19 : 14) : 9;
        float mid = front ? (turn == 0 ? 22 : 16) : 13;
        float belt = front ? 15 : 10;
        d.segment(hip, waist, belt + 2, belt + 1, INK);
        d.segment(hip, waist, belt + 0.8f, belt, SHORTS);
        for (int rim = 1; rim >= 0; rim--) {
            int fill = rim == 1 ? EDGE : KIT;
            d.polygon(fill, shoulder.along(across, -top - rim).along(up, 6 + rim),
                    shoulder.along(across, top + rim).along(up, 6 + rim),
                    chest.along(across, mid + rim), waist.along(across, belt + rim).along(up, -rim),
                    waist.along(across, -belt - rim).along(up, -rim), chest.along(across, -mid - rim));
        }
        d.polygon(TEAL, shoulder.along(across, -top + 1).along(up, 5),
                shoulder.along(across, top - 2).along(up, 5),
                chest.along(across, mid - 1), waist.along(across, -belt + 4).along(up, 4));
        Point neckline = shoulder.along(up, 7).along(across, 6 * turn);
        d.dot(neckline, 5.5f, EDGE);
        d.dot(neckline.along(up, 2), 4.8f, SHADE);
        d.segment(waist.along(across, -belt + 2).along(up, 3),
                waist.along(across, belt - 2).along(up, 3), 1, 1, MINT);
    }

    private static void arm(Diagram d, Point at, Joint arm, boolean far) {
        Point elbow = arm.bend, wrist = arm.end;
        int skin = far ? SHADE : SKIN;
        d.segment(at, elbow, 8.2f, 5.4f, INK);
        d.segment(elbow, wrist, 5.7f, 3.8f, INK);
        d.segment(at, elbow, 7, 4.2f, skin);
        d.segment(elbow, wrist, 4.5f, 2.6f, skin);
        d.dot(wrist, 5.1f, INK);
        d.dot(wrist, 3.9f, skin);
        Point sleeve = at.toward(elbow, 0.27f);
        d.segment(at, sleeve, 8.7f, 7.5f, EDGE);
        d.segment(at, sleeve, 7.6f, 6.4f, far ? KIT : TEAL);
        Point stripe = at.toward(elbow, 0.36f);
        Point normal = at.unitTo(elbow).normal();
        d.segment(stripe.along(normal, -5), stripe.along(normal, 5), 0.9f, 0.9f, MINT);
    }

    private static void leg(Diagram d, Point at, Joint leg, Point foot, boolean far) {
        Point knee = leg.bend, ankle = leg.end;
        Point calf = knee.toward(ankle, 0.28f);
        int skin = far ? SHADE : SKIN;
        d.segment(at, knee, 11, 7, INK);
        d.segment(knee, calf, 7, 7.5f, INK);
        d.segment(calf, ankle, 7.5f, 4.8f, INK);
        d.segment(at, knee, 9.7f, 5.7f, skin);
        d.segment(knee, calf, 5.7f, 6.2f, skin);
        d.segment(calf, ankle, 6.2f, 3.5f, skin);
        Point hem = at.toward(knee, 0.42f);
        d.segment(at, hem, 12.5f, 10, INK);
        d.segment(at, hem, 11.2f, 8.7f, far ? INK : SHORTS);
        Point toe = ankle.offset(foot.x(), foot.y());
        Point sole = ankle.unitTo(toe).normal();
        if (foot.x() < 0) sole = new Point(-sole.x(), -sole.y());
        Point heel = ankle.along(sole, 2);
        toe = toe.along(sole, 3);
        d.segment(heel, toe, 6, 4, INK);
        d.segment(heel, toe, 4.7f, 2.7f, far ? PAD : KIT);
        d.segment(heel.along(sole, 3.8f), toe.along(sole, 1.9f), 0.9f, 0.9f, MINT);
    }
}
