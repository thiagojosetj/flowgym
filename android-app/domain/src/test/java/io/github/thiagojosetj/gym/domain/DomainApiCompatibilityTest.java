package io.github.thiagojosetj.gym.domain;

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
 * Guards the pure-Java {@code :domain} module against Android API level 30+ / Java 11+ library
 * calls that compile under JDK 17/21 but throw {@code NoSuchMethodError} on Android API 28-33
 * because core library desugaring is disabled (ADR-0004, AGENTS.md §8.1).
 */
public class DomainApiCompatibilityTest {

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
                    "forbidden Android import (ADR-0004)",
                    "^\\s*import\\s+(?:static\\s+)?(?:android|androidx)\\."),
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
                    "Java 11+ String method (unsupported on Android API 28-33)",
                    "\\.\\s*(?:isBlank|strip|stripLeading|stripTrailing|lines|repeat|formatted|indent|transform|translateEscapes)\\s*\\("),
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
                    "Optional.isEmpty() (requires Android API 33+)",
                    "\\bOptional(?:\\.[a-zA-Z0-9_]+\\([^)]*\\))?\\.isEmpty\\s*\\("),
            new ForbiddenRule(
                    "Objects.checkIndex/FromToIndex/FromIndexSize (requires Android API 30+)",
                    "\\bObjects\\.check(?:Index|FromToIndex|FromIndexSize)\\s*\\("));

    @Test
    public void domainMainSourcesUseOnlyAndroidApi28CompatibleApis() throws IOException {
        Path domainMainRoot = locateDomainMainJavaRoot();
        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(domainMainRoot)) {
            javaFiles = walk
                    .filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        }
        assertFalse("Expected Java sources under " + domainMainRoot.toAbsolutePath(), javaFiles.isEmpty());

        List<String> violations = new ArrayList<>();
        for (Path file : javaFiles) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            String relativePath = domainMainRoot.relativize(file).toString().replace('\\', '/');
            violations.addAll(findViolations(relativePath, source));
        }

        assertEquals("Forbidden API 30+/Android usages found in :domain:\n"
                + String.join("\n", violations), Collections.emptyList(), violations);
    }

    @Test
    public void scannerIgnoresCommentsAndStringsButCatchesRealCalls() {
        String sample = ""
                + "package example;\n"
                + "// Not List.copyOf(x) or LocalDate.ofInstant(i, z)\n"
                + "/* Multi-line comment: Map.of(\"k\", \"v\") and s.isBlank() */\n"
                + "import android.content.Context;\n"
                + "class Sample {\n"
                + "    String literal = \"List.of(\\\"a\\\") and .isBlank()\";\n"
                + "    char quote = '\"';\n"
                + "    void bad(String s) {\n"
                + "        List.of(\"a\");\n"
                + "        List.copyOf(Collections.emptyList());\n"
                + "        boolean b = s.isBlank();\n"
                + "        LocalDate.ofInstant(null, null);\n"
                + "        boolean empty = Optional.empty().isEmpty();\n"
                + "    }\n"
                + "}\n";

        List<String> violations = findViolations("Sample.java", sample);
        assertEquals(6, violations.size());
        assertTrue(violations.get(0).contains("Sample.java:4:"));
        assertTrue(violations.get(0).contains("forbidden Android import"));
        assertTrue(violations.get(1).contains("Sample.java:9:"));
        assertTrue(violations.get(1).contains("List.of/copyOf"));
        assertTrue(violations.get(2).contains("Sample.java:10:"));
        assertTrue(violations.get(2).contains("List.of/copyOf"));
        assertTrue(violations.get(3).contains("Sample.java:11:"));
        assertTrue(violations.get(3).contains("Java 11+ String method"));
        assertTrue(violations.get(4).contains("Sample.java:12:"));
        assertTrue(violations.get(4).contains("Local*.ofInstant"));
        assertTrue(violations.get(5).contains("Sample.java:13:"));
        assertTrue(violations.get(5).contains("Optional.isEmpty()"));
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

    private static Path locateDomainMainJavaRoot() {
        List<Path> candidates = List.of(
                Path.of("src/main/java"),
                Path.of("domain/src/main/java"),
                Path.of("android-app/domain/src/main/java"));
        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new AssertionError("Could not locate :domain src/main/java from " + Path.of("").toAbsolutePath());
    }
}
