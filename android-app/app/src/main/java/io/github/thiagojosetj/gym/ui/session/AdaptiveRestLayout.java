package io.github.thiagojosetj.gym.ui.session;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import io.github.thiagojosetj.gym.R;

/** Keeps the rest controls visible when text size or the available width changes. */
public final class AdaptiveRestLayout extends LinearLayout {

    private boolean compact;
    private int spacing;
    private float clockSize;
    private final int[] margins = new int[4];
    private final int[] padding = new int[4];
    private final float[] textSizes = new float[4];
    private final MaterialButton[] controls = new MaterialButton[4];
    private static final int[] FULL = {R.string.session_rest_minus, R.string.session_rest_plus_15,
            R.string.session_rest_plus_30, R.string.session_rest_skip};
    private static final int[] SHORT = {R.string.rest_short_minus, R.string.rest_short_plus_15,
            R.string.rest_short_plus_30, 0};

    public AdaptiveRestLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override protected void onFinishInflate() {
        super.onFinishInflate();
        spacing = getPaddingTop();
        clockSize = ((TextView) findViewById(R.id.rest_remaining)).getTextSize();
        controls[0] = findViewById(R.id.rest_minus);
        controls[1] = findViewById(R.id.rest_plus_15);
        controls[2] = findViewById(R.id.rest_plus_30);
        controls[3] = findViewById(R.id.rest_skip);
        for (int i = 0; i < controls.length; i++) {
            MaterialButton control = controls[i];
            margins[i] = ((LayoutParams) control.getLayoutParams()).getMarginStart();
            padding[i] = control.getPaddingStart();
            textSizes[i] = control.getTextSize();
        }
    }

    /** The same four controls stay focused when the keyboard opens or closes. */
    void setCompact(boolean useCompact) {
        if (compact == useCompact) return;
        compact = useCompact;
        int space = compact ? getResources().getDimensionPixelSize(R.dimen.space_xs) : spacing;
        setPadding(space, space, space, space);
        findViewById(R.id.rest_title).setVisibility(compact ? GONE : VISIBLE);
        TextView clock = findViewById(R.id.rest_remaining);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, compact
                ? getResources().getDimension(R.dimen.rest_short_clock) : clockSize);
        for (int i = 0; i < controls.length; i++) {
            MaterialButton button = controls[i];
            LayoutParams params = (LayoutParams) button.getLayoutParams();
            params.setMarginStart(compact ? 0 : margins[i]);
            params.width = compact ? getResources().getDimensionPixelSize(R.dimen.touch_target_min)
                    : LayoutParams.WRAP_CONTENT;
            int inset = compact ? 0 : padding[i];
            button.setPaddingRelative(inset, button.getPaddingTop(), inset, button.getPaddingBottom());
            button.setTextSize(TypedValue.COMPLEX_UNIT_PX, compact
                    ? getResources().getDimension(R.dimen.rest_short_label) : textSizes[i]);
            button.setContentDescription(compact ? getResources().getText(FULL[i]) : null);
            button.setTooltipText(compact ? getResources().getText(FULL[i]) : null);
            if (i == 3) {
                button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
                button.setIconResource(compact ? R.drawable.ic_rest_skip : 0);
                button.setIconPadding(0);
            }
            button.setText(!compact ? getResources().getText(FULL[i])
                    : SHORT[i] == 0 ? null : getResources().getText(SHORT[i]));
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (getChildCount() == 2) {
            int available = MeasureSpec.getSize(widthMeasureSpec)
                    - getPaddingLeft() - getPaddingRight();
            View clock = getChildAt(0);
            LinearLayout actions = (LinearLayout) getChildAt(1);
            // Measure the two pairs independently. Their parent may currently be vertical.
            int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            clock.measure(unspecified, unspecified);
            int clockWidth = clock.getMeasuredWidth();
            int actionsWidth = 0;
            int widestPair = 0;
            for (int i = 0; i < actions.getChildCount(); i++) {
                View pair = actions.getChildAt(i);
                pair.measure(unspecified, unspecified);
                actionsWidth += pair.getMeasuredWidth();
                widestPair = Math.max(widestPair, pair.getMeasuredWidth());
            }
            boolean stackPairs = clockWidth + actionsWidth > available;
            int actionsOrientation = stackPairs ? VERTICAL : HORIZONTAL;
            if (actions.getOrientation() != actionsOrientation) {
                actions.setOrientation(actionsOrientation);
            }
            int orientation = clockWidth + widestPair > available ? VERTICAL : HORIZONTAL;
            if (getOrientation() != orientation) setOrientation(orientation);
            LayoutParams clockParams = (LayoutParams) clock.getLayoutParams();
            clockParams.width = orientation == HORIZONTAL ? 0 : LayoutParams.WRAP_CONTENT;
            clockParams.weight = orientation == HORIZONTAL ? 1 : 0;
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
