package io.github.thiagojosetj.gym;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Guards {@code :app} production Java sources against Android API level 30+ / Java 11+ library
 * calls that compile under JDK 21 but throw {@code NoSuchMethodError} on Android API 28-33
 * because core library desugaring is disabled (AGENTS.md §8.1).
 */
public class AppApiCompatibilityTest {

    private static final class ForbiddenRule {
        final String label;
        final Pattern pattern;

        ForbiddenRule(String label, String regex) {
            this.label = label;
            this.pattern = Pattern.compile(regex);
        }
    }

    private static final List<ForbiddenRule> RULES = List.of(
            new ForbiddenRule(
                    "List.of/copyOf (requires Android API 30+)",
                    "\\bList\\.(?:of|copyOf)\\s*\\("),
            new ForbiddenRule(
                    "Map.of/ofEntries/copyOf/entry (requires Android API 30+)",
                    "\\bMap\\.(?:of|ofEntries|copyOf|entry)\\s*\\("),
            new ForbiddenRule(
                    "Set.of/copyOf (requires Android API 30+)",
                    "\\bSet\\.(?:of|copyOf)\\s*\\("),
            new ForbiddenRule(
                    "Java 11+ String.isBlank() (unsupported on Android API 28-33)",
                    "(?<!\\bday)\\s*\\.\\s*isBlank\\s*\\("),
            new ForbiddenRule(
                    "Java 11+ String method (unsupported on Android API 28-33)",
                    "\\.\\s*(?:strip|stripLeading|stripTrailing|lines|repeat|formatted|indent|transform|translateEscapes)\\s*\\("),
            new ForbiddenRule(
                    "Local*.ofInstant (requires Android API 34+)",
                    "\\bLocal(?:Date|Time|DateTime)\\.ofInstant\\s*\\("),
            new ForbiddenRule(
                    "Collectors.toUnmodifiable* (requires Android API 30+)",
                    "\\bCollectors\\.toUnmodifiable(?:List|Set|Map)\\s*\\("),
            new ForbiddenRule(
                    "Stream.toList() (requires Android API 34+)",
                    "\\.\\s*toList\\s*\\(\\s*\\)"),
            new ForbiddenRule(
                    "InputStream.readAllBytes/readNBytes/transferTo (requires Android API 33+)",
                    "\\.\\s*(?:readAllBytes|readNBytes|transferTo)\\s*\\("),
            new ForbiddenRule(
                    "Files.readString/writeString (requires Android API 34+)",
                    "\\bFiles\\.(?:readString|writeString)\\s*\\("),
            new ForbiddenRule(
                    "Path.of (requires Android API 34+)",
                    "\\bPath\\.of\\s*\\("),
            new ForbiddenRule(
                    "Optional.isEmpty() (requires Android API 33+)",
                    "\\bOptional(?:\\.[a-zA-Z0-9_]+\\([^)]*\\))?\\.isEmpty\\s*\\("),
            new ForbiddenRule(
                    "Objects.checkIndex/FromToIndex/FromIndexSize (requires Android API 30+)",
                    "\\bObjects\\.check(?:Index|FromToIndex|FromIndexSize)\\s*\\("),
            new ForbiddenRule(
                    "Duration.to*Part() (requires Android API 31+)",
                    "\\.\\s*to(?:Days|Hours|Minutes|Seconds|Millis|Nanos)Part\\s*\\("));

    @Test
    public void appMainSourcesUseOnlyAndroidApi28CompatibleApis() throws IOException {
        Path appMainRoot = locateAppMainJavaRoot();
        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(appMainRoot)) {
            javaFiles = walk
                    .filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        }
        assertFalse("Expected Java sources under " + appMainRoot.toAbsolutePath(), javaFiles.isEmpty());

        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            String relativePath = appMainRoot.relativize(file).toString().replace('\\', '/');
            violations.addAll(findViolations(relativePath, source));
        }

        assertEquals("Forbidden API 30+ usages found in :app:\n"
                + String.join("\n", violations), Collections.emptyList(), violations);
    }

    @Test
    public void scannerIgnoresCommentsStringsAndCalendarDayBlankButCatchesRealApi30Calls() {
        String sample = ""
                + "package example;\n"
                + "// Not List.copyOf(x) or LocalDate.ofInstant(i, z)\n"
                + "/* Multi-line comment: Map.of(\"k\", \"v\") and s.isBlank() */\n"
                + "class Sample {\n"
                + "    String literal = \"List.of(\\\"a\\\") and .isBlank()\";\n"
                + "    void ok(Day day) { if (day.isBlank()) return; }\n"
                + "    void bad(String s) {\n"
                + "        List.of(\"a\");\n"
                + "        boolean b = s.isBlank();\n"
                + "        LocalDate.ofInstant(null, null);\n"
                + "        Stream.empty().toList();\n"
                + "    }\n"
                + "}\n";

        List<String> violations = findViolations("Sample.java", sample);
        assertEquals(4, violations.size());
        assertTrue(violations.get(0).contains("Sample.java:8:"));
        assertTrue(violations.get(1).contains("Sample.java:9:"));
        assertTrue(violations.get(2).contains("Sample.java:10:"));
        assertTrue(violations.get(3).contains("Sample.java:11:"));
    }

    static List<String> findViolations(String path, String source) {
        String stripped = stripCommentsAndLiteralsPreservingNewlines(source);
        String[] lines = stripped.split("\n", -1);
        List<String> violations = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNumber = i + 1;
            for (ForbiddenRule rule : RULES) {
                Matcher matcher = rule.pattern.matcher(line);
                if (matcher.find()) {
                    violations.add(path + ":" + lineNumber + ": " + rule.label + " -> " + line.trim());
                }
            }
        }
        return violations;
    }

    private static String stripCommentsAndLiteralsPreservingNewlines(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int n = source.length();
        int i = 0;
        while (i < n) {
            char c = source.charAt(i);
            char next = (i + 1 < n) ? source.charAt(i + 1) : '\0';

            if (c == '/' && next == '/') {
                i += 2;
                while (i < n && source.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            if (c == '/' && next == '*') {
                i += 2;
                while (i < n) {
                    char ch = source.charAt(i);
                    if (ch == '\n') {
                        out.append('\n');
                    } else if (ch == '*' && i + 1 < n && source.charAt(i + 1) == '/') {
                        i += 2;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == '"' && i + 2 < n && next == '"' && source.charAt(i + 2) == '"') {
                out.append("\"\"");
                i += 3;
                while (i < n) {
                    char ch = source.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        if (source.charAt(i + 1) == '\n') {
                            out.append('\n');
                        }
                        i += 2;
                    } else if (ch == '"' && i + 2 < n && source.charAt(i + 1) == '"'
                            && source.charAt(i + 2) == '"') {
                        i += 3;
                        break;
                    } else {
                        if (ch == '\n') {
                            out.append('\n');
                        }
                        i++;
                    }
                }
                continue;
            }
            if (c == '"') {
                out.append('"');
                i++;
                while (i < n) {
                    char ch = source.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        i += 2;
                    } else if (ch == '"') {
                        out.append('"');
                        i++;
                        break;
                    } else if (ch == '\n') {
                        out.append('\n');
                        i++;
                        break;
                    } else {
                        i++;
                    }
                }
                continue;
            }
            if (c == '\'') {
                out.append('\'');
                i++;
                while (i < n) {
                    char ch = source.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        i += 2;
                    } else if (ch == '\'') {
                        out.append('\'');
                        i++;
                        break;
                    } else if (ch == '\n') {
                        out.append('\n');
                        i++;
                        break;
                    } else {
                        i++;
                    }
                }
                continue;
            }
            if (c != '\r') {
                out.append(c);
            }
            i++;
        }
        return out.toString();
    }

    private static Path locateAppMainJavaRoot() {
        List<Path> candidates = List.of(
                Path.of("src/main/java"),
                Path.of("app/src/main/java"),
                Path.of("android-app/app/src/main/java"));
        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new AssertionError("Could not locate :app src/main/java from " + Path.of("").toAbsolutePath());
    }
}
