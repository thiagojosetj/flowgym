package io.github.thiagojosetj.gym.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.File;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Every control a finger lands on is at least 48 dp, which `PRODUCT_SPEC` section 17 and
 * `ARCHITECTURE` section 13 both require and `@dimen/touch_target_min` already names. The rule was
 * written down in three places and still lost twice in the same file, so it is checked here instead
 * of read.
 *
 * <p>This reads the layout sources rather than the packaged resources on purpose: the mistake it
 * catches is made while writing the XML, and the message points at the file and the id.
 */
@RunWith(AndroidJUnit4.class)
public class LayoutAccessibilityTest {

    private static final int MIN_DP = 48;
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    /** Tags whose whole box is the touch area. A View only becomes one of these by being it. */
    private static final List<String> TAPPABLE = Arrays.asList(
            "Button", "ImageButton", "CheckBox", "RadioButton", "Switch", "Chip",
            "FloatingActionButton", "MaterialButton", "SwitchMaterial", "MaterialCheckBox",
            "MaterialRadioButton", "ToggleButton", "Slider", "SeekBar");

    private static final Pattern FIXED_DP = Pattern.compile("^(\\d+(?:\\.\\d+)?)dp$");

    @Test
    public void everyTappableControlIsAtLeastFortyEightDp() throws Exception {
        List<File> layouts = layoutFiles();
        // Without this the test would pass by finding nothing, which is the usual way a guard like
        // this dies: someone moves the sources and nobody notices it stopped looking.
        assertFalse("no layout was read - the scan is looking in the wrong place", layouts.isEmpty());
        assertTrue("suspiciously few layouts: " + layouts.size(), layouts.size() > 20);

        List<String> tooSmall = new ArrayList<>();
        for (File layout : layouts) {
            String xml = new String(Files.readAllBytes(layout.toPath()), StandardCharsets.UTF_8);
            tooSmall.addAll(violationsIn(xml, layout.getName()));
        }

        assertEquals("controls below " + MIN_DP + "dp: " + tooSmall, 0, tooSmall.size());
    }

    @Test
    public void theScanWouldCatchAControlThatIsTooSmall() throws Exception {
        // The guard above is only worth its runtime if it fails when the rule is broken. This is
        // the same check against a layout that breaks it on purpose, once per dimension.
        String broken = "<LinearLayout xmlns:android=\"" + ANDROID_NS + "\">"
                + "<ImageButton android:id=\"@+id/small_one\""
                + " android:layout_width=\"40dp\" android:layout_height=\"40dp\" />"
                + "<Button android:id=\"@+id/short_one\""
                + " android:layout_width=\"wrap_content\" android:layout_height=\"32dp\" />"
                + "</LinearLayout>";

        List<String> found = violationsIn(broken, "broken.xml");

        assertEquals("both dimensions of both controls should be reported: " + found, 3, found.size());
        assertTrue(found.toString(), found.toString().contains("small_one"));
        assertTrue(found.toString(), found.toString().contains("short_one"));
    }

    @Test
    public void theScanAcceptsWhatIsNotAFixedSizeOrIsRaisedByAMinimum() throws Exception {
        // 0dp is not a zero-pixel target: it means "the parent decides", through a weight or a
        // constraint. Treating it as a violation would report two dozen correct controls, and a
        // guard that cries wolf gets deleted.
        String fine = "<LinearLayout xmlns:android=\"" + ANDROID_NS + "\">"
                + "<Button android:id=\"@+id/filled\""
                + " android:layout_width=\"0dp\" android:layout_height=\"wrap_content\" />"
                + "<Button android:id=\"@+id/raised\" android:layout_width=\"wrap_content\""
                + " android:layout_height=\"32dp\" android:minHeight=\"48dp\" />"
                + "<Button android:id=\"@+id/exactly_enough\""
                + " android:layout_width=\"48dp\" android:layout_height=\"48dp\" />"
                + "<TextView android:id=\"@+id/not_a_control\""
                + " android:layout_width=\"24dp\" android:layout_height=\"24dp\" />"
                + "</LinearLayout>";

        assertEquals(Arrays.asList(), violationsIn(fine, "fine.xml"));
    }

    /** One entry per dimension that is a fixed size below the minimum and is not raised by one. */
    private static List<String> violationsIn(String xml, String fileName) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document document = builder.parse(new InputSource(new StringReader(xml)));

        List<String> violations = new ArrayList<>();
        NodeList all = document.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Node node = all.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element element = (Element) node;
            if (!isTappable(element.getTagName())) {
                continue;
            }
            String raw = attribute(element, "id");
            String id = raw == null ? "(" + element.getTagName() + " sem id)"
                    : raw.replace("@+id/", "").replace("@id/", "");
            check(violations, fileName, id, element, "layout_width", "minWidth");
            check(violations, fileName, id, element, "layout_height", "minHeight");
        }
        return violations;
    }

    private static void check(List<String> violations, String fileName, String id, Element element,
                              String dimension, String minimum) {
        Integer size = fixedDp(attribute(element, dimension));
        if (size == null || size == 0 || size >= MIN_DP) {
            return;
        }
        Integer raisedTo = fixedDp(attribute(element, minimum));
        if (raisedTo != null && raisedTo >= MIN_DP) {
            return;
        }
        violations.add(fileName + ":" + id + " " + dimension + "=" + size + "dp");
    }

    /** The size in dp when it is written as a fixed dp value, null for anything else. */
    private static Integer fixedDp(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = FIXED_DP.matcher(value.trim());
        return matcher.matches() ? (int) Double.parseDouble(matcher.group(1)) : null;
    }

    private static boolean isTappable(String tagName) {
        String simple = tagName.substring(tagName.lastIndexOf('.') + 1);
        for (String tappable : TAPPABLE) {
            if (simple.equals(tappable)) {
                return true;
            }
        }
        return false;
    }

    private static String attribute(Element element, String name) {
        String value = element.getAttributeNS(ANDROID_NS, name);
        return value == null || value.isEmpty() ? null : value;
    }

    private static List<File> layoutFiles() {
        List<File> files = new ArrayList<>();
        File res = new File("src/main/res");
        File[] directories = res.listFiles();
        if (directories == null) {
            return files;
        }
        for (File directory : directories) {
            if (!directory.getName().startsWith("layout")) {
                continue;
            }
            File[] inside = directory.listFiles();
            if (inside == null) {
                continue;
            }
            for (File file : inside) {
                if (file.getName().endsWith(".xml")) {
                    files.add(file);
                }
            }
        }
        return files;
    }
}
