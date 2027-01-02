package io.github.thiagojosetj.gym.ui.library;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

import io.github.thiagojosetj.gym.R;

/** Keeps the filters scrollable independently of the bounded exercise list. */
public final class LibraryFiltersScrollView extends ScrollView {

    public LibraryFiltersScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // The parent already excludes the measured action bar. Leave room for three touch
        // targets in the results, sharing the space equally when the keyboard leaves less.
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST) {
            int available = MeasureSpec.getSize(heightMeasureSpec);
            int target = getResources().getDimensionPixelSize(R.dimen.touch_target_min);
            int reserve = Math.min(available / 2, 3 * target);
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(available - reserve, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
