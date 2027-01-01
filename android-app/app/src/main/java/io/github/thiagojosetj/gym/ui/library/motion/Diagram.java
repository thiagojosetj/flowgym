package io.github.thiagojosetj.gym.ui.library.motion;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/** Original vector parts in drawing order. Constructed once when the exercise is bound. */
final class Diagram {
    static final int INK = 0xff1b3446;
    static final int STEEL = 0xff648397;
    static final int METAL = 0xffaec2cc;
    static final int PAD = 0xff334e62;
    static final int TEAL = 0xff007963;
    static final int MINT = 0xff73e0bf;
    static final int EDGE = 0xff113c41;

    record Point(float x, float y) {
        Point offset(float dx, float dy) { return new Point(x + dx, y + dy); }
        Point along(Point v, float t) { return offset(v.x * t, v.y * t); }
        Point toward(Point p, float t) { return offset((p.x - x) * t, (p.y - y) * t); }
        Point normal() { return new Point(-y, x); }
        Point unitTo(Point p) {
            float dx = p.x - x, dy = p.y - y;
            float length = (float) Math.hypot(dx, dy);
            return length > 0 ? new Point(dx / length, dy / length) : new Point(1, 0);
        }
    }

    private record Part(Path shape, int fill) {}

    private final List<Part> parts = new ArrayList<>();
    final RectF bounds = new RectF();

    void draw(Canvas canvas, Paint paint) {
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            paint.setColor(part.fill());
            canvas.drawPath(part.shape(), paint);
        }
    }

    // Set the orientation of a whole overhead view once, before the pair is measured.
    void orient(float degrees) {
        Matrix matrix = new Matrix();
        matrix.setRotate(degrees);
        for (Part part : parts) part.shape().transform(matrix);
        matrix.mapRect(bounds);
    }

    private void include(Point p, float r) {
        bounds.union(p.x - r, p.y - r, p.x + r, p.y + r);
    }

    void polygon(int fill, Point... vertices) {
        Path path = new Path();
        path.moveTo(vertices[0].x, vertices[0].y);
        for (Point vertex : vertices) {
            include(vertex, 0.1f);
            path.lineTo(vertex.x, vertex.y);
        }
        path.close();
        parts.add(new Part(path, fill));
    }

    void dot(Point center, float radius, int fill) {
        Path path = new Path();
        path.addCircle(center.x, center.y, radius, Path.Direction.CW);
        include(center, radius);
        parts.add(new Part(path, fill));
    }

    // Tapered segments have round ends, so a bent elbow remains joined at any angle.
    void segment(Point from, Point to, float r1, float r2, int color) {
        Point normal = from.unitTo(to).normal();
        polygon(color, from.along(normal, r1), to.along(normal, r2),
                to.along(normal, -r2), from.along(normal, -r1));
        dot(from, r1, color);
        dot(to, r2, color);
    }

    void line(float x, float y, float u, float v, float width, int color) {
        segment(new Point(x, y), new Point(u, v), width / 2, width / 2, color);
    }

    void frame(float x, float y, float u, float v) {
        line(x, y, u, v, 6, INK);
        line(x, y, u, v, 3.6f, STEEL);
    }

    void pad(float x, float y, float u, float v) {
        line(x, y, u, v, 11, INK);
        line(x, y, u, v, 8, PAD);
        line(x, y - 2, u, v - 2, 1.4f, STEEL);
    }

    void bench(float left, float right, float top, float floor) {
        frame(left + 9, top + 6, left + 5, floor - 3);
        frame(right - 9, top + 6, right - 5, floor - 3);
        frame(left + 5, top + 13, right - 5, top + 13);
        pad(left, top + 5, right, top + 5);
    }

    void pulley(float x, float y) {
        Point p = new Point(x, y);
        dot(p, 6, INK);
        dot(p, 3.6f, STEEL);
        dot(p, 1.6f, METAL);
    }

    void cable(float x, float y, float u, float v) {
        line(x, y, u, v, 1.9f, PAD);
        pulley(x, y);
        dot(new Point(u, v), 3.4f, INK);
    }

    void wheel(float x, float y, float radius) {
        Point p = new Point(x, y);
        dot(p, radius, INK);
        dot(p, radius * 0.83f, PAD);
        dot(p, radius * 0.65f, STEEL);
        dot(p, radius * 0.54f, INK);
        dot(p, radius * 0.27f, METAL);
    }

    void dumbbell(float x, float y) {
        line(x - 10, y, x + 10, y, 4, INK);
        line(x - 7, y, x + 7, y, 2, METAL);
        for (int dx : new int[]{-9, 9}) {
            line(x + dx, y - 5, x + dx, y + 5, 6.6f, INK);
            line(x + dx, y - 4, x + dx, y + 4, 3, STEEL);
        }
    }

    void bar(float x, float y, float half) {
        line(x - half - 9, y, x + half + 9, y, 4, INK);
        line(x - half - 9, y - 0.6f, x + half + 9, y - 0.6f, 1.3f, METAL);
        for (int dx : new int[]{-1, 1}) {
            float end = x + half * dx;
            line(end, y - 14, end, y + 14, 7, INK);
            line(end, y - 13, end, y + 13, 3.5f, STEEL);
            line(end + dx * 4, y - 10, end + dx * 4, y + 10, 4, PAD);
        }
    }
}
