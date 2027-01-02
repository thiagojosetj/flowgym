package io.github.thiagojosetj.gym.ui.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * The available height is the fragment viewport after system bars and, when applicable, the IME.
 * Native text measurement matters here: a list that measures to a positive height can still have
 * no usable area after its bottom padding is subtracted.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w360dp-h640dp")
public class ExerciseLibraryLayoutTest {

    @Test
    public void landscapeWithSelectedMuscleKeepsResultsReachable() {
        checkLibrary(640, 264, false);
    }

    @Test
    public void landscapeWithKeyboardKeepsResultsReachableAndSearchIntact() {
        checkLibrary(640, 180, false);
    }

    @Test
    public void selectionWithKeyboardKeepsResultsAndAddActionReachable() {
        checkLibrary(360, 245, true);
    }

    @Test
    public void widePickerWithKeyboardKeepsAnActionAndResultsReachable() {
        checkLibrary(640, 180, true);
    }

    private void checkLibrary(int widthDp, int viewportHeightDp, boolean selectMode) {
        Context app = ApplicationProvider.getApplicationContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = 2f;
        config.screenWidthDp = widthDp;
        // The IME changes the measured viewport without rotating the device.
        config.screenHeightDp = widthDp == 360 ? 640 : 360;
        config.orientation = widthDp == 640
                ? Configuration.ORIENTATION_LANDSCAPE : Configuration.ORIENTATION_PORTRAIT;
        Context context = new ContextThemeWrapper(app.createConfigurationContext(config),
                R.style.Theme_Gym);
        ViewGroup root = (ViewGroup) LayoutInflater.from(context)
                .inflate(R.layout.fragment_exercise_library, null);

        TextView search = root.findViewById(R.id.search_input);
        search.setText("supino");
        ChipGroup groups = root.findViewById(R.id.group_chips);
        for (String name : Arrays.asList("Todos", "Peito", "Costas", "Ombros", "Pernas")) {
            Chip chip = (Chip) LayoutInflater.from(context).inflate(R.layout.view_filter_chip, groups, false);
            chip.setId(View.generateViewId());
            chip.setText(name);
            groups.addView(chip);
            if (name.equals("Peito")) groups.check(chip.getId());
        }
        RecyclerView subgroups = root.findViewById(R.id.subgroup_list);
        subgroups.setVisibility(View.VISIBLE);
        AtomicReference<String> tappedMuscle = new AtomicReference<>();
        MuscleFilterAdapter muscles = new MuscleFilterAdapter(tappedMuscle::set);
        subgroups.setAdapter(muscles);
        muscles.submit(Arrays.asList(
                new MuscleFilterAdapter.Option(null, "chest", "Grupo inteiro"),
                new MuscleFilterAdapter.Option("upper", "chest.upper", "Peitoral superior (porção clavicular)"),
                new MuscleFilterAdapter.Option("middle", "chest.middle", "Peitoral médio (porção esternal)"),
                new MuscleFilterAdapter.Option("lower", "chest.lower", "Peitoral inferior (porção abdominal)")), "upper");
        root.findViewById(R.id.chip_role).setVisibility(View.VISIBLE);
        root.findViewById(R.id.button_clear_filters).setVisibility(View.VISIBLE);
        ((TextView) root.findViewById(R.id.result_count)).setText("80 exercícios");

        View add = root.findViewById(R.id.button_add_selected);
        if (selectMode) {
            root.findViewById(R.id.select_hint).setVisibility(View.VISIBLE);
            root.findViewById(R.id.fab_new_exercise).setVisibility(View.GONE);
            ((Button) add).setText(R.string.editor_add_exercises);
            add.setVisibility(View.VISIBLE);
        }
        RecyclerView list = root.findViewById(R.id.list);
        AtomicReference<String> selected = new AtomicReference<>();
        ExerciseAdapter adapter = new ExerciseAdapter(selectMode, new ExerciseAdapter.Listener() {
            @Override public void onClick(ExerciseSummary exercise) {
                selected.set(exercise.id());
                if (selectMode) {
                    ((ExerciseAdapter) list.getAdapter()).setSelected(Collections.singletonList(exercise.id()));
                    add.setEnabled(true);
                    ((Button) add).setText("Adicionar 1 exercício");
                }
            }
            @Override public void onInfo(ExerciseSummary exercise) {}
        }, Runnable::run);
        List<ExerciseSummary> rows = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            rows.add(new ExerciseSummary("exercise-" + i, "Supino reto com barra",
                    "Peitoral médio (porção esternal)", "Peito", "Barra", false));
        }
        list.setAdapter(adapter);
        adapter.submitList(rows);

        int width = dp(context, widthDp);
        int height = dp(context, viewportHeightDp);
        int expandedHeight = dp(context, 800);
        layout(root, width, expandedHeight);
        int originalHeight = list.getHeight();
        layout(root, width, height);
        int usable = list.getHeight() - list.getPaddingTop() - list.getPaddingBottom();
        assertTrue("No usable results area at " + widthDp + "x" + viewportHeightDp
                + "dp: " + usable + "px", usable >= dp(context, 48));

        ScrollView filters = root.findViewById(R.id.library_filters);
        assertTrue("Filters must be scrollable", filters.canScrollVertically(1));
        RecyclerView.ViewHolder upperHolder = subgroups.findViewHolderForAdapterPosition(1);
        assertNotNull(upperHolder);
        View muscle = upperHolder.itemView;
        filters.scrollTo(0, bounds(root, muscle).top);
        assertEquals(0, bounds(root, muscle).top);
        muscle.performClick();
        assertEquals("upper", tappedMuscle.get());
        filters.scrollTo(0, filters.getChildAt(0).getHeight());
        assertTrue("Last filter must be reachable",
                bounds(root, root.findViewById(R.id.button_clear_filters)).bottom <= filters.getBottom());
        filters.scrollTo(0, 0);
        assertTrue(bounds(root, search).top >= 0);
        search.setText("supino reto");
        layout(root, width, height);

        list.scrollToPosition(rows.size() - 1);
        root.requestLayout();
        layout(root, width, height);
        RecyclerView.ViewHolder last = list.findViewHolderForAdapterPosition(rows.size() - 1);
        assertNotNull("Last result must be reachable by scrolling", last);
        assertTrue("Last result is outside the visible list",
                last.itemView.getTop() < list.getHeight() - list.getPaddingBottom()
                        && last.itemView.getBottom() > list.getPaddingTop());
        last.itemView.performClick();
        assertEquals("exercise-79", selected.get());
        layout(root, width, height);
        if (selectMode) {
            assertTrue(add.isEnabled());
        }
        View action = selectMode ? add : root.findViewById(R.id.fab_new_exercise);
        Rect buttonBounds = bounds(root, action);
        assertTrue("Action must remain within the viewport: " + buttonBounds,
                new Rect(0, 0, width, height).contains(buttonBounds));
        assertTrue(buttonBounds.top >= bounds(root, list).bottom);
        assertTrue("The add action must leave room after a selection",
                list.getHeight() >= dp(context, 48));
        assertTrue("The filter header must retain a touch target",
                filters.getHeight() >= dp(context, 48));

        ScrollView emptyPane = root.findViewById(R.id.empty);
        TextView empty = root.findViewById(R.id.empty_message);
        emptyPane.setVisibility(View.VISIBLE);
        layout(root, width, height);
        int messageBottom = empty.getLayout().getLineBottom(empty.getLineCount() - 1);
        assertTrue("Empty result message is clipped " + messageBottom + " > " + empty.getHeight(),
                messageBottom <= empty.getHeight() - empty.getPaddingTop() - empty.getPaddingBottom());
        emptyPane.scrollTo(0, empty.getHeight());
        assertTrue("The last line must fit after scrolling",
                empty.getBottom() - emptyPane.getScrollY() <= emptyPane.getHeight());
        emptyPane.setVisibility(View.GONE);

        layout(root, width, expandedHeight);
        assertTrue("Results expand when the keyboard closes", list.getHeight() > usable);
        if (!selectMode) assertEquals(originalHeight, list.getHeight());
        assertEquals("supino reto", search.getText().toString());
        // A collapsed header may detach the visible holder. Bind a fresh one to check
        // the selection independently of the header's current scroll position.
        MuscleFilterAdapter.Holder upper = muscles.onCreateViewHolder(subgroups, 0);
        muscles.onBindViewHolder(upper, 1);
        assertTrue("Selected subgroup must remain selected", upper.itemView.isSelected());
    }

    private static Rect bounds(ViewGroup root, View view) {
        Rect rect = new Rect(0, 0, view.getWidth(), view.getHeight());
        root.offsetDescendantRectToMyCoords(view, rect);
        return rect;
    }

    private static void layout(View root, int width, int height) {
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
