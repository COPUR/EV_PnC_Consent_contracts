package com.evpnc.consent.contracts;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Verifies CON-51 CI workflow compliance with Java 25 LTS, configurable self-hosted runner
 * labels ({@code vars.CI_RUNNER_LABELS}), and full 40-char SHA action pinning.
 */
class ContractsCiWorkflowTest {

    private static final Pattern USES_PATTERN = Pattern.compile("uses:\\s+([^\\s#]+)");
    private static final Pattern SHA_PIN_PATTERN = Pattern.compile("^[^@]+@[0-9a-f]{40}$");

    private static Path repoRoot() {
        String prop = System.getProperty("contracts.root", ".");
        return Path.of(prop).toAbsolutePath().normalize();
    }

    @Test
    void ciWorkflowTargetsJava25LtsAndConfigurableRunnerLabels() throws Exception {
        Path ciPath = repoRoot().resolve(".github/workflows/ci.yml");
        assertTrue(Files.isRegularFile(ciPath), "Missing .github/workflows/ci.yml");
        String yaml = Files.readString(ciPath, StandardCharsets.UTF_8);

        assertTrue(yaml.contains("validate contracts (Java 25)"), "Job name must reference Java 25");
        assertTrue(yaml.contains("java-version: \"25\""), "CI must install Java 25 LTS");
        assertTrue(yaml.contains("vars.CI_RUNNER_LABELS"),
            "CI must support vars.CI_RUNNER_LABELS for self-hosted copur-free runners");
        assertFalse(yaml.contains("java-version: \"26\""), "CI must not use non-LTS Java 26");
        assertFalse(yaml.contains("Java 26"), "CI job display name must not reference Java 26");
        assertFalse(yaml.contains("runs-on: ubuntu-latest"), "CI must not hardcode runs-on: ubuntu-latest");
        assertFalse(yaml.contains("python3"), "CI must not invoke Python");

        String buildGradle = Files.readString(repoRoot().resolve("build.gradle"), StandardCharsets.UTF_8);
        assertTrue(buildGradle.contains("options.release.set(25)"), "build.gradle must set options.release.set(25)");
        assertFalse(buildGradle.contains("JavaLanguageVersion.of(26)"),
            "build.gradle must not require non-LTS JDK 26 toolchain on Java 25 runners");
    }

    @Test
    void ciWorkflowPinsEveryActionToFullCommitSha() throws Exception {
        String yaml = Files.readString(
            repoRoot().resolve(".github/workflows/ci.yml"), StandardCharsets.UTF_8);
        Matcher matcher = USES_PATTERN.matcher(yaml);
        int count = 0;
        while (matcher.find()) {
            count++;
            String ref = matcher.group(1);
            assertTrue(SHA_PIN_PATTERN.matcher(ref).matches(),
                () -> "Action ref must use 40-char commit SHA: " + ref);
        }
        assertTrue(count >= 3, "Expected at least 3 SHA-pinned actions in ci.yml");
    }
}
