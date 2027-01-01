package io.github.thiagojosetj.gym.ui.session;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import io.github.thiagojosetj.gym.R;

/** Reserve space for at least two touch targets before choosing the full workout header. */
public final class WorkoutViewport extends LinearLayout {
    private View header;
    private View compact;
    private AdaptiveRestLayout rest;
    private final int minimumListHeight;
    private View list;
    private int lastWidthSpec;
    private int lastHeightSpec;

    public WorkoutViewport(Context context, AttributeSet attrs) {
        super(context, attrs);
        minimumListHeight = 2 * getResources().getDimensionPixelSize(R.dimen.touch_target_min);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        header = findViewById(R.id.session_header);
        compact = findViewById(R.id.compact_header);
        rest = findViewById(R.id.rest_container);
        list = findViewById(R.id.list);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // Measure at the actual font scale, including when the full header was previously hidden.
        int height = MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
        boolean bounded = MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED;
        int listSpace = minimumListHeight + list.getPaddingTop() + list.getPaddingBottom();
        // Compact once per viewport. Re-expanding during each tick could make the log jump
        // as the countdown changes from 1:00:00 to 59:59, or continuously request layout.
        if (lastWidthSpec != widthSpec || lastHeightSpec != heightSpec || rest.getVisibility() == GONE) {
            rest.setCompact(false);
            lastWidthSpec = widthSpec;
            lastHeightSpec = heightSpec;
        }
        int occupied = naturalHeight(header, widthSpec);
        if (rest.getVisibility() != GONE) {
            int restHeight = naturalHeight(rest, widthSpec);
            if (bounded && height - naturalHeight(compact, widthSpec) - restHeight < listSpace) {
                rest.setCompact(true);
                restHeight = naturalHeight(rest, widthSpec);
            }
            occupied += restHeight;
        }
        boolean small = bounded && height - occupied < listSpace;
        header.setVisibility(small ? GONE : VISIBLE);
        compact.setVisibility(small ? VISIBLE : GONE);
        super.onMeasure(widthSpec, heightSpec);
    }

    private int naturalHeight(View child, int widthSpec) {
        measureChildWithMargins(child, widthSpec, 0,
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), 0);
        LayoutParams params = (LayoutParams) child.getLayoutParams();
        return child.getMeasuredHeight() + params.topMargin + params.bottomMargin;
    }
}
