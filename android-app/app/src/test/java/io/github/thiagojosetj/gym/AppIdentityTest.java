package io.github.thiagojosetj.gym;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

/** A debug database can coexist with a daily release. Help users tell the two apart. */
@RunWith(AndroidJUnit4.class)
public class AppIdentityTest {
    @Test public void testLauncherLabelAndPackageAreDistinct() {
        Context context = ApplicationProvider.getApplicationContext();
        assertEquals("io.github.thiagojosetj.flowgym.debug", context.getPackageName());
        assertEquals("FlowGym Teste", context.getApplicationInfo()
                .loadLabel(context.getPackageManager()).toString());
    }
}
