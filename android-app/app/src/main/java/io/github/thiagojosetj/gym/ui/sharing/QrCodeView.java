package io.github.thiagojosetj.gym.ui.sharing;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.thiagojosetj.gym.domain.sharing.QrCodeMatrix;

/**
 * Renders a {@link QrCodeMatrix} directly on {@link Canvas} with a 4-module quiet zone and
 * high-contrast black-on-white modules regardless of dark/light theme (ADR-0047).
 */
public final class QrCodeView extends View {

    private static final int QUIET_ZONE_MODULES = 4;

    private final Paint darkPaint = new Paint();
    @Nullable
    private QrCodeMatrix matrix;

    public QrCodeView(Context context) {
        this(context, null);
    }

    public QrCodeView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public QrCodeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        darkPaint.setColor(Color.BLACK);
        darkPaint.setStyle(Paint.Style.FILL);
        darkPaint.setAntiAlias(false);
        setBackgroundColor(Color.WHITE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setPayload(@Nullable String payload, @Nullable String accessibilityDescription) {
        if (payload == null || payload.trim().isEmpty()) {
            this.matrix = null;
        } else {
            this.matrix = QrCodeMatrix.encode(payload);
        }
        setContentDescription(accessibilityDescription);
        invalidate();
    }

    @Nullable
    public QrCodeMatrix matrix() {
        return matrix;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desired = Math.round(220f * getResources().getDisplayMetrics().density);
        int width = resolveSize(desired, widthMeasureSpec);
        int height = resolveSize(desired, heightMeasureSpec);
        int side = Math.min(width, height);
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.WHITE);
        if (matrix == null) {
            return;
        }
        int totalModules = matrix.size() + 2 * QUIET_ZONE_MODULES;
        int availWidth = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight());
        int availHeight = Math.max(0, getHeight() - getPaddingTop() - getPaddingBottom());
        int side = Math.min(availWidth, availHeight);
        if (side <= 0) {
            return;
        }
        float moduleSize = (float) side / (float) totalModules;
        float originX = getPaddingLeft() + (availWidth - side) / 2f;
        float originY = getPaddingTop() + (availHeight - side) / 2f;

        int n = matrix.size();
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (matrix.isDark(x, y)) {
                    float left = originX + (x + QUIET_ZONE_MODULES) * moduleSize;
                    float top = originY + (y + QUIET_ZONE_MODULES) * moduleSize;
                    canvas.drawRect(left, top, left + moduleSize, top + moduleSize, darkPaint);
                }
            }
        }
    }
}
