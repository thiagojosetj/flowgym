package io.github.thiagojosetj.gym;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Guards parity between the default Portuguese ({@code values/strings.xml}) and English
 * ({@code values-en/strings.xml}) string resources so translations, plural quantities, and
 * format specifiers never drift silently.
 */
public class StringResourcesParityTest {

    private static final Pattern FORMAT_SPECIFIER =
            Pattern.compile("%(?:(\\d+)\\$)?[-#+ 0,(]*(?:\\d+)?(?:\\.\\d+)?([a-zA-Z%])");

    @Test
    public void englishStringsAndPluralsMatchDefaultResourcesInKeysAndPlaceholders() throws Exception {
        File ptFile = locateResource("src/main/res/values/strings.xml");
        File enFile = locateResource("src/main/res/values-en/strings.xml");

        ParsedResources pt = parse(ptFile);
        ParsedResources en = parse(enFile);

        assertFalse("Default strings.xml must not be empty", pt.translatableStrings.isEmpty());
        assertEquals(
                "Missing or extra translatable <string> keys in values-en/strings.xml",
                pt.translatableStrings.keySet(),
                en.translatableStrings.keySet());
        assertTrue(
                "Non-translatable strings must not be duplicated in values-en/strings.xml",
                Collections.disjoint(pt.nonTranslatableNames, en.translatableStrings.keySet()));

        assertEquals(
                "Missing or extra <plurals> keys in values-en/strings.xml",
                pt.plurals.keySet(),
                en.plurals.keySet());

        for (String key : pt.translatableStrings.keySet()) {
            assertEquals(
                    "Format specifiers mismatch for string '" + key + "'",
                    extractPlaceholders(pt.translatableStrings.get(key)),
                    extractPlaceholders(en.translatableStrings.get(key)));
        }

        for (String key : pt.plurals.keySet()) {
            Map<String, String> ptQuantities = pt.plurals.get(key);
            Map<String, String> enQuantities = en.plurals.get(key);
            assertTrue("pt-rBR plurals '" + key + "' must declare one, many, other",
                    ptQuantities.keySet().containsAll(Set.of("one", "many", "other")));
            assertEquals("en plurals '" + key + "' must declare one and other",
                    new TreeSet<>(Set.of("one", "other")),
                    new TreeSet<>(enQuantities.keySet()));
            assertEquals(
                    "Format specifiers mismatch for plurals '" + key + "' (one)",
                    extractPlaceholders(ptQuantities.get("one")),
                    extractPlaceholders(enQuantities.get("one")));
            assertEquals(
                    "Format specifiers mismatch for plurals '" + key + "' (other)",
                    extractPlaceholders(ptQuantities.get("other")),
                    extractPlaceholders(enQuantities.get("other")));
        }
    }

    private static List<String> extractPlaceholders(String value) {
        List<String> out = new ArrayList<>();
        Matcher matcher = FORMAT_SPECIFIER.matcher(value);
        int implicitIndex = 1;
        while (matcher.find()) {
            String conv = matcher.group(2);
            if ("%".equals(conv)) {
                continue;
            }
            String explicit = matcher.group(1);
            int idx = explicit != null ? Integer.parseInt(explicit) : implicitIndex++;
            out.add(idx + "$" + conv);
        }
        Collections.sort(out);
        return out;
    }

    private static ParsedResources parse(File file) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
        Map<String, String> translatableStrings = new LinkedHashMap<>();
        Set<String> nonTranslatableNames = new LinkedHashSet<>();
        Map<String, Map<String, String>> plurals = new LinkedHashMap<>();

        NodeList stringNodes = doc.getElementsByTagName("string");
        for (int i = 0; i < stringNodes.getLength(); i++) {
            Element el = (Element) stringNodes.item(i);
            String name = el.getAttribute("name");
            if ("false".equals(el.getAttribute("translatable"))) {
                nonTranslatableNames.add(name);
            } else {
                translatableStrings.put(name, el.getTextContent());
            }
        }

        NodeList pluralNodes = doc.getElementsByTagName("plurals");
        for (int i = 0; i < pluralNodes.getLength(); i++) {
            Element el = (Element) pluralNodes.item(i);
            String name = el.getAttribute("name");
            Map<String, String> quantities = new LinkedHashMap<>();
            NodeList items = el.getElementsByTagName("item");
            for (int j = 0; j < items.getLength(); j++) {
                Element item = (Element) items.item(j);
                quantities.put(item.getAttribute("quantity"), item.getTextContent());
            }
            plurals.put(name, quantities);
        }
        return new ParsedResources(translatableStrings, nonTranslatableNames, plurals);
    }

    private static File locateResource(String relative) {
        File direct = new File(relative);
        if (direct.isFile()) {
            return direct;
        }
        File fromRoot = new File("android-app/app", relative);
        if (fromRoot.isFile()) {
            return fromRoot;
        }
        throw new AssertionError("Resource not found: " + relative);
    }

    private record ParsedResources(
            Map<String, String> translatableStrings,
            Set<String> nonTranslatableNames,
            Map<String, Map<String, String>> plurals
    ) {
    }
}
