package io.github.thiagojosetj.gym.ui.history;

import static org.junit.Assert.assertEquals;

import android.view.LayoutInflater;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.databinding.ItemHistoryExerciseBinding;
import io.github.thiagojosetj.gym.databinding.ItemHistorySetBinding;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class HistoryNotesTest {
    @Test public void notesAreSeparateAndClearedWhenRowsAreReused() {
        LayoutInflater inflater = LayoutInflater.from(new android.view.ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), io.github.thiagojosetj.gym.R.style.Theme_Gym));
        ItemHistoryExerciseBinding exercise = ItemHistoryExerciseBinding.inflate(inflater);
        SessionDetailAdapter.ExerciseHolder holder = new SessionDetailAdapter.ExerciseHolder(exercise);
        holder.bind(new DetailRow.ExerciseHeader("1", "Supino", "1 série", "Volume",
                "Banco baixo", "Ajustei o banco"));
        assertEquals("Banco baixo", exercise.permanentNote.getText().toString());
        assertEquals("Ajustei o banco", exercise.sessionNote.getText().toString());
        holder.bind(new DetailRow.ExerciseHeader("2", "Remada", "1 série", "Volume", null, null));
        assertEquals(View.GONE, exercise.permanentNote.getVisibility());
        assertEquals(View.GONE, exercise.sessionNote.getVisibility());

        ItemHistorySetBinding set = ItemHistorySetBinding.inflate(inflater);
        SessionDetailAdapter.SetHolder setHolder = new SessionDetailAdapter.SetHolder(set);
        setHolder.bind(new DetailRow.SetRow("1", "1", "10 reps", null, "Pegada aberta"));
        assertEquals("Pegada aberta", set.setNote.getText().toString());
        setHolder.bind(new DetailRow.SetRow("2", "2", "10 reps", null, null));
        assertEquals(View.GONE, set.setNote.getVisibility());
    }
}
