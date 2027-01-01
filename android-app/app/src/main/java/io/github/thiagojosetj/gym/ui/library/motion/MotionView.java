package io.github.thiagojosetj.gym.ui.library.motion;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The two panels share a scale and a fixed viewpoint, even when the athlete moves. */
public final class MotionView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF extent = new RectF();
    private final int paper;
    private final int maxSide;
    private final float radius;
    private Diagram diagram;
    private CharSequence caption;
    private boolean viewedFromAbove;

    public MotionView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        maxSide = Math.round(252 * density);
        radius = 14 * density;
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        // Equipment has a dark outline. Keep a neutral local backdrop with contrast in both themes.
        paper = mode == Configuration.UI_MODE_NIGHT_YES ? 0xffb1c6ca : 0xffedf4f3;
    }

    public static boolean bind(@Nullable String code, MotionView first, MotionView second) {
        Movement movement = Movement.lookup(code);
        if (movement == null) {
            first.display(null, null, null);
            second.display(null, null, null);
            return false;
        }
        CharSequence[] captions = first.getResources().getTextArray(movement.labels());
        Diagram a = new Diagram();
        Diagram b = new Diagram();
        movement.pose().draw(a, false);
        movement.pose().draw(b, true);
        RectF bounds = new RectF(a.bounds);
        bounds.union(b.bounds);
        first.viewedFromAbove = second.viewedFromAbove = movement.viewedFromAbove();
        first.display(a, bounds, captions[0]);
        second.display(b, bounds, captions[1]);
        return true;
    }

    public boolean viewedFromAbove() { return diagram != null && viewedFromAbove; }

    @Nullable public CharSequence caption() { return caption; }

    private void display(@Nullable Diagram frame, @Nullable RectF bounds, @Nullable CharSequence label) {
        diagram = frame;
        caption = label;
        if (bounds != null) extent.set(bounds);
        else extent.setEmpty();
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = resolveSize(maxSide, widthSpec);
        setMeasuredDimension(width, resolveSize(Math.min(width, maxSide), heightSpec));
    }

    @Override protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (diagram == null || extent.isEmpty() || getWidth() == 0 || getHeight() == 0) return;
        paint.setColor(paper);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
        float scale = 0.88f * Math.min(getWidth() / extent.width(), getHeight() / extent.height());
        int save = canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(scale, scale);
        canvas.translate(-extent.centerX(), -extent.centerY());
        diagram.draw(canvas, paint);
        canvas.restoreToCount(save);
    }
}
