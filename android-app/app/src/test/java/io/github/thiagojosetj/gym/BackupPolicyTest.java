package io.github.thiagojosetj.gym;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.xmlpull.v1.XmlPullParser;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Checks packaged policies. Actual transfer behavior still needs a device. */
@RunWith(AndroidJUnit4.class)
public class BackupPolicyTest {
    private final Context context = ApplicationProvider.getApplicationContext();
    private final Resources resources = context.getResources();

    private static final Set<String> TRANSFER_DOMAINS = Set.of("database", "sharedpref");
    private static final Set<String> CLOUD_DOMAINS = Set.of("root", "file", "database",
            "sharedpref", "external", "device_root", "device_file", "device_database",
            "device_sharedpref");

    @Test
    public void legacyBackupAllowsOnlyDeviceToDeviceTransferOfDatabaseAndPreferences() throws Exception {
        try (XmlResourceParser policy = resources.getXml(R.xml.backup_rules)) {
            assertRules(policy, "full-backup-content", "include", TRANSFER_DOMAINS,
                    "deviceToDeviceTransfer");
        }
    }

    @Test
    public void modernPolicyExcludesEveryCloudDomainAndAllowsOnlyLocalDatabaseAndPreferences()
            throws Exception {
        try (XmlResourceParser policy = resources.getXml(R.xml.data_extraction_rules)) {
            assertRules(policy, "cloud-backup", "exclude", CLOUD_DOMAINS, null);
            assertRules(policy, "device-transfer", "include", TRANSFER_DOMAINS, null);
        }
    }

    @Test
    public void mergedManifestDoesNotRequestInternetPermission() throws Exception {
        String[] requested = context.getPackageManager().getPackageInfo(context.getPackageName(),
                PackageManager.GET_PERMISSIONS).requestedPermissions;
        assertNotNull(requested);
        assertFalse(Arrays.asList(requested).contains(Manifest.permission.INTERNET));
    }

    private static void assertRules(XmlResourceParser policy, String section, String rule,
                                    Set<String> domains, String requireFlags) throws Exception {
        Set<String> remaining = new HashSet<>(domains);
        while (policy.next() != XmlPullParser.END_DOCUMENT) {
            if (policy.getEventType() == XmlPullParser.START_TAG && section.equals(policy.getName())) {
                if ("cloud-backup".equals(section)) {
                    assertTrue(policy.getAttributeBooleanValue(null,
                            "disableIfNoEncryptionCapabilities", false));
                }
                while (policy.nextTag() == XmlPullParser.START_TAG) {
                    assertEquals(rule, policy.getName());
                    assertTrue(remaining.remove(policy.getAttributeValue(null, "domain")));
                    assertEquals(".", policy.getAttributeValue(null, "path"));
                    assertEquals(requireFlags, policy.getAttributeValue(null, "requireFlags"));
                    assertEquals(XmlPullParser.END_TAG, policy.nextTag());
                }
                assertEquals(section, policy.getName());
                break;
            }
        }
        assertTrue("Missing " + section + " rules for " + remaining, remaining.isEmpty());
    }
}
