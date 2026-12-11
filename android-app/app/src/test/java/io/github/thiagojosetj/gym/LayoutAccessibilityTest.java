package io.github.thiagojosetj.gym;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Guards XML layouts against accessibility regressions defined in PRODUCT_SPEC §17:
 * <ul>
 *     <li>Scalable font units (forbids fixed {@code dp}/{@code px} in {@code android:textSize}).</li>
 *     <li>Minimum 48 dp touch targets on interactive icon/toggle controls.</li>
 *     <li>Accessibility descriptions on clickable/focusable image controls (or explicit
 *     {@code tools:ignore="ContentDescription"} when populated dynamically at runtime).</li>
 * </ul>
 */
public class LayoutAccessibilityTest {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    private static final String TOOLS_NS = "http://schemas.android.com/tools";
    private static final double MIN_TOUCH_TARGET_DP = 48.0d;
    private static final Set<String> TOUCH_TARGET_CONTROLS = Set.of(
            "ImageButton",
            "FloatingActionButton",
            "CheckBox",
            "Switch",
            "SwitchMaterial",
            "MaterialSwitch");
    private static final Set<String> DESCRIPTION_REQUIRED_CONTROLS = Set.of(
            "ImageButton",
            "FloatingActionButton");

    @Test
    public void allLayoutsRespectMinimumTouchTargetsScalableFontsAndImageDescriptions()
            throws Exception {
        Map<String, Double> dimensDp = loadDimensDp(locateResource("src/main/res/values/dimens.xml"));
        Path layoutDir = locateResource("src/main/res/layout");

        List<Path> layoutFiles;
        try (Stream<Path> walk = Files.list(layoutDir)) {
            layoutFiles = walk
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".xml"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
        assertTrue("Expected at least 30 XML layouts, found " + layoutFiles.size(),
                layoutFiles.size() >= 30);

        List<String> violations = new ArrayList<>();
        for (Path layout : layoutFiles) {
            String xml = Files.readString(layout, StandardCharsets.UTF_8);
            violations.addAll(findViolations(layout.getFileName().toString(), xml, dimensDp));
        }

        assertEquals("Layout accessibility violations found:\n" + String.join("\n", violations),
                Collections.emptyList(), violations);
    }

    @Test
    public void scannerCatchesDpTextSizeSmallTouchTargetAndMissingContentDescription()
            throws Exception {
        Map<String, Double> dimensDp = Map.of("touch_target_min", 48.0d, "small_btn", 40.0d);
        String badLayout = ""
                + "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    xmlns:tools=\"http://schemas.android.com/tools\"\n"
                + "    android:layout_width=\"match_parent\"\n"
                + "    android:layout_height=\"wrap_content\">\n"
                + "    <TextView\n"
                + "        android:id=\"@+id/bad_text\"\n"
                + "        android:layout_width=\"wrap_content\"\n"
                + "        android:layout_height=\"wrap_content\"\n"
                + "        android:textSize=\"14dp\" />\n"
                + "    <ImageButton\n"
                + "        android:id=\"@+id/bad_button\"\n"
                + "        android:layout_width=\"@dimen/small_btn\"\n"
                + "        android:layout_height=\"48dp\" />\n"
                + "    <ImageView\n"
                + "        android:id=\"@+id/bad_image\"\n"
                + "        android:layout_width=\"48dp\"\n"
                + "        android:layout_height=\"48dp\"\n"
                + "        android:clickable=\"true\" />\n"
                + "</LinearLayout>\n";

        List<String> violations = findViolations("sample.xml", badLayout, dimensDp);
        assertEquals(4, violations.size());
        assertTrue(violations.stream().anyMatch(v -> v.contains("bad_text") && v.contains("textSize")));
        assertTrue(violations.stream().anyMatch(v -> v.contains("bad_button") && v.contains("< 48dp")));
        assertTrue(violations.stream().anyMatch(v -> v.contains("bad_button") && v.contains("contentDescription")));
        assertTrue(violations.stream().anyMatch(v -> v.contains("bad_image") && v.contains("contentDescription")));
    }

    static List<String> findViolations(String fileName, String xmlContent,
                                       Map<String, Double> dimensDp) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(new InputSource(new StringReader(xmlContent)));

        List<String> violations = new ArrayList<>();
        NodeList nodes = doc.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (!(node instanceof Element el)) {
                continue;
            }
            String tag = simpleTagName(el.getTagName());
            String id = attr(el, ANDROID_NS, "id");
            String label = id != null ? id : "<" + tag + ">";

            String textSize = attr(el, ANDROID_NS, "textSize");
            if (textSize != null && (textSize.endsWith("dp") || textSize.endsWith("dip")
                    || textSize.endsWith("px"))) {
                violations.add(fileName + " (" + label + "): fixed android:textSize='"
                        + textSize + "' must use sp or a textAppearance style.");
            }

            if (TOUCH_TARGET_CONTROLS.contains(tag)) {
                checkTouchDimension(fileName, label, "layout_width",
                        attr(el, ANDROID_NS, "layout_width"), dimensDp, violations);
                checkTouchDimension(fileName, label, "layout_height",
                        attr(el, ANDROID_NS, "layout_height"), dimensDp, violations);
            }

            String important = attr(el, ANDROID_NS, "importantForAccessibility");
            if (!"no".equals(important)) {
                String contentDesc = attr(el, ANDROID_NS, "contentDescription");
                if (DESCRIPTION_REQUIRED_CONTROLS.contains(tag)) {
                    String toolsIgnore = attr(el, TOOLS_NS, "ignore");
                    boolean ignoredForRuntimeBinding = toolsIgnore != null
                            && toolsIgnore.contains("ContentDescription");
                    if ((contentDesc == null || contentDesc.isBlank()) && !ignoredForRuntimeBinding) {
                        violations.add(fileName + " (" + label + "): " + tag
                                + " missing android:contentDescription (or tools:ignore=\"ContentDescription\" if set dynamically).");
                    }
                } else if ("ImageView".equals(tag)
                        && ("true".equals(attr(el, ANDROID_NS, "clickable"))
                        || "true".equals(attr(el, ANDROID_NS, "focusable")))
                        && (contentDesc == null || contentDesc.isBlank())) {
                    violations.add(fileName + " (" + label
                            + "): clickable/focusable ImageView missing android:contentDescription.");
                }
            }
        }
        return violations;
    }

    private static void checkTouchDimension(String fileName, String label, String attrName,
                                            String rawValue, Map<String, Double> dimensDp,
                                            List<String> violations) {
        if (rawValue == null) {
            return;
        }
        Double dp = resolveDp(rawValue, dimensDp);
        if (dp != null && dp > 0.0d && dp < MIN_TOUCH_TARGET_DP) {
            violations.add(fileName + " (" + label + "): " + attrName + "='" + rawValue
                    + "' (" + dp + "dp) is < 48dp minimum touch target.");
        }
    }

    private static Double resolveDp(String value, Map<String, Double> dimensDp) {
        if (value.startsWith("@dimen/")) {
            return dimensDp.get(value.substring("@dimen/".length()));
        }
        if (value.endsWith("dp")) {
            return Double.parseDouble(value.substring(0, value.length() - 2));
        }
        if (value.endsWith("dip")) {
            return Double.parseDouble(value.substring(0, value.length() - 3));
        }
        return null;
    }

    private static Map<String, Double> loadDimensDp(Path dimensFile) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        Document doc = factory.newDocumentBuilder().parse(dimensFile.toFile());
        Map<String, Double> result = new LinkedHashMap<>();
        NodeList nodes = doc.getElementsByTagName("dimen");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element el = (Element) nodes.item(i);
            String name = el.getAttribute("name");
            String text = el.getTextContent().trim();
            if (text.endsWith("dp")) {
                result.put(name, Double.parseDouble(text.substring(0, text.length() - 2)));
            } else if (text.endsWith("dip")) {
                result.put(name, Double.parseDouble(text.substring(0, text.length() - 3)));
            }
        }
        return result;
    }

    private static String attr(Element el, String ns, String localName) {
        if (!el.hasAttributeNS(ns, localName)) {
            return null;
        }
        return el.getAttributeNS(ns, localName);
    }

    private static String simpleTagName(String tagName) {
        int dot = tagName.lastIndexOf('.');
        return dot >= 0 ? tagName.substring(dot + 1) : tagName;
    }

    private static Path locateResource(String relative) throws IOException {
        List<Path> candidates = List.of(
                Path.of(relative),
                Path.of("app", relative),
                Path.of("android-app/app", relative));
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        throw new IOException("Could not locate " + relative + " from " + Path.of("").toAbsolutePath());
    }
}
