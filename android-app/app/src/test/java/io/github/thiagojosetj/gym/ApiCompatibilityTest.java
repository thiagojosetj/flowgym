package io.github.thiagojosetj.gym;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The trap `AGENTS.md` section 8.1 measured and the gate does not catch: core library desugaring is
 * off, so a Java 9+ library call compiles, passes lint and `assembleRelease`, and then throws
 * `NoSuchMethodError` on a phone running API 28 to 33. `LocalDate.ofInstant(Instant, ZoneId)` is
 * API 34 and has already broken this app once.
 *
 * <p>Writing it in the rules did not stop it, so it is checked. The scan covers the main sources of
 * both modules: test sources are irrelevant because they run on the JVM, never on a phone.
 *
 * <p>It lives in `:app` rather than `:domain` because the gate always runs
 * `:app:testDebugUnitTest`, so a check placed here cannot be skipped by running one module.
 */
public class ApiCompatibilityTest {

    /** What is forbidden, and what to write instead. The message is the fix, not a scolding. */
    private static final String[][] FORBIDDEN = {
            {"List.of(", "Collections.unmodifiableList(new ArrayList<>(...)) - List.of is API 30"},
            {"List.copyOf(", "new ArrayList<>(other) - List.copyOf is API 30"},
            {"Map.of(", "a LinkedHashMap filled by hand - Map.of is API 30"},
            {"Map.copyOf(", "new LinkedHashMap<>(other) - Map.copyOf is API 30"},
            {"Set.of(", "a LinkedHashSet filled by hand - Set.of is API 30"},
            {"Set.copyOf(", "new LinkedHashSet<>(other) - Set.copyOf is API 30"},
            {".isBlank()", "trim().isEmpty() - String.isBlank is API 33"},
            {".strip()", "trim() - String.strip is API 33"},
            {"LocalDate.ofInstant(", "instant.atZone(zone).toLocalDate() - this one is API 34 and"
                    + " already broke this app once"},
            {"Optional.isEmpty()", "!optional.isPresent() - Optional.isEmpty is API 30"},
            {".toList()", "collect(Collectors.toList()) - Stream.toList is API 34"},
    };

    /**
     * Calls that read like the forbidden ones but are not. Each needs a reason, so adding one is a
     * decision somebody makes on purpose and a reviewer can see.
     */
    private static final String[][] ALLOWED = {
            {"TrainingCalendarView.java", "day.isBlank()",
                    "TrainingCalendar.Day.isBlank() is this project's own method on its own type,"
                            + " declared in TrainingCalendar.java - not String.isBlank"},
    };

    @Test
    public void noMainSourceCallsAnApiThatIsMissingOnApi28() throws Exception {
        List<File> sources = new ArrayList<>();
        collectJava(new File("src/main/java"), sources);
        collectJava(new File("../domain/src/main/java"), sources);
        // A scan that quietly stops finding files passes forever. This is what stops that.
        assertTrue("no source was read - the scan is looking in the wrong place", !sources.isEmpty());
        assertTrue("suspiciously few sources: " + sources.size(), sources.size() > 50);

        List<String> found = new ArrayList<>();
        for (File source : sources) {
            String code = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
            found.addAll(violationsIn(code, source.getName()));
        }

        assertEquals("API that does not exist on API 28-33:\n  " + String.join("\n  ", found),
                0, found.size());
    }

    @Test
    public void theScanWouldCatchEachForbiddenCall() throws Exception {
        String broken = "class Sample {\n"
                + "    void go() {\n"
                + "        var a = List.of(1);\n"
                + "        var b = Map.of(\"k\", 1);\n"
                + "        var c = name.strip();\n"
                + "        var d = LocalDate.ofInstant(instant, zone);\n"
                + "    }\n"
                + "}\n";

        List<String> found = violationsIn(broken, "Sample.java");

        assertEquals("every forbidden call should be reported: " + found, 4, found.size());
        assertTrue(found.toString(), found.toString().contains("LocalDate.ofInstant("));
    }

    @Test
    public void theScanIgnoresCommentsAndTextThatOnlyTalkAboutTheTrap() throws Exception {
        // docs and javadoc name these calls on purpose, to warn about them. A scan that flagged the
        // warning would push people to delete the warning, which is the opposite of the point.
        String talking = "/**\n"
                + " * Trap: {@code LocalDate.ofInstant(Instant, ZoneId)} is API 34.\n"
                + " */\n"
                + "class Sample {\n"
                + "    // Never write List.of(...) here.\n"
                + "    String message = \"do not use Set.of( in this project\";\n"
                + "}\n";

        assertEquals(Arrays.asList(), violationsIn(talking, "Sample.java"));
    }

    @Test
    public void theAllowedListOnlyExcusesTheExactCallItNames() throws Exception {
        // day.isBlank() is allowed in TrainingCalendarView and nowhere else: the allowance is tied
        // to the file, so the same text elsewhere is still a finding.
        String code = "class Sample { void go() { if (day.isBlank()) { return; } } }";

        assertEquals(Arrays.asList(), violationsIn(code, "TrainingCalendarView.java"));
        assertEquals(1, violationsIn(code, "SomewhereElse.java").size());
    }

    /** One entry per forbidden call, with the file, the line number and what to write instead. */
    private static List<String> violationsIn(String code, String fileName) {
        String[] lines = withoutCommentsAndText(code).split("\n", -1);
        List<String> violations = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            for (String[] rule : FORBIDDEN) {
                if (!line.contains(rule[0]) || isAllowed(fileName, line)) {
                    continue;
                }
                violations.add(fileName + ":" + (i + 1) + " uses " + rule[0]
                        + " - write " + rule[1]);
            }
        }
        return violations;
    }

    private static boolean isAllowed(String fileName, String line) {
        for (String[] allowed : ALLOWED) {
            if (fileName.equals(allowed[0]) && line.contains(allowed[1])) {
                return true;
            }
        }
        return false;
    }

    /**
     * The code with comments, string literals and char literals blanked out, newlines kept so the
     * line numbers still mean something. Without this the scan reports every rule that warns about
     * the calls it is looking for.
     */
    private static String withoutCommentsAndText(String code) {
        StringBuilder out = new StringBuilder(code.length());
        int i = 0;
        while (i < code.length()) {
            char c = code.charAt(i);
            if (c == '/' && i + 1 < code.length() && code.charAt(i + 1) == '/') {
                while (i < code.length() && code.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < code.length() && code.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < code.length() && !(code.charAt(i) == '*' && code.charAt(i + 1) == '/')) {
                    if (code.charAt(i) == '\n') {
                        out.append('\n');
                    }
                    i++;
                }
                i = Math.min(i + 2, code.length());
            } else if (c == '"' || c == '\'') {
                char quote = c;
                i++;
                while (i < code.length() && code.charAt(i) != quote) {
                    i += code.charAt(i) == '\\' ? 2 : 1;
                }
                i++;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static void collectJava(File directory, List<File> into) {
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                collectJava(child, into);
            } else if (child.getName().endsWith(".java")) {
                into.add(child);
            }
        }
    }
}
