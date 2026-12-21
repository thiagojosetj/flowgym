package io.github.thiagojosetj.gym;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.res.Resources;
import android.content.res.XmlResourceParser;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.xmlpull.v1.XmlPullParser;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/** Checks the packaged policies. A transport actually restoring a backup still needs a device. */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class)
public class BackupPolicyTest {
    private final Resources resources = ApplicationProvider.getApplicationContext().getResources();

    @Test
    public void legacyBackupsRequireClientSideEncryptionForEveryIncludedPath() throws Exception {
        try (XmlResourceParser policy = resources.getXml(R.xml.backup_rules)) {
            assertIncludes(policy, "full-backup-content", true);
        }
    }

    @Test
    public void modernCloudBackupsRequireEncryptionAndKeepDeviceTransferSeparate() throws Exception {
        try (XmlResourceParser policy = resources.getXml(R.xml.data_extraction_rules)) {
            assertIncludes(policy, "cloud-backup", false);
            assertIncludes(policy, "device-transfer", false);
        }
    }

    private static void assertIncludes(XmlResourceParser policy, String section, boolean legacy)
            throws Exception {
        Set<String> remaining = new HashSet<>(Arrays.asList("database", "sharedpref"));
        while (policy.next() != XmlPullParser.END_DOCUMENT) {
            if (policy.getEventType() == XmlPullParser.START_TAG && section.equals(policy.getName())) {
                if ("cloud-backup".equals(section)) {
                    assertTrue(policy.getAttributeBooleanValue(null,
                            "disableIfNoEncryptionCapabilities", false));
                }
                while (policy.nextTag() == XmlPullParser.START_TAG) {
                    assertEquals("include", policy.getName());
                    assertTrue(remaining.remove(policy.getAttributeValue(null, "domain")));
                    assertEquals(".", policy.getAttributeValue(null, "path"));
                    if (legacy) {
                        assertEquals("clientSideEncryption", policy.getAttributeValue(null, "requireFlags"));
                    }
                    assertEquals(XmlPullParser.END_TAG, policy.nextTag());
                }
                break;
            }
        }
        assertTrue("Missing " + section + " rules for " + remaining, remaining.isEmpty());
    }
}
