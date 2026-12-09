package nbbrd.buf.maven.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import nbbrd.buf.spi.LintRule;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Report buf's resolved executable and the effective lint configuration without running lint. */
@Mojo(name = "diagnose", threadSafe = true, requiresProject = false)
public final class DiagnosticMojo extends AbstractBufMojo {

    /** IDs of custom rules to disable. */
    @Parameter(property = "buf.disabledRules")
    List<String> disabledRules;

    @Override
    public void execute() throws MojoExecutionException {
        initializePaths();
        File originalWorkDirectory = workDirectory;
        Path temporaryDirectory = null;
        MojoExecutionException failure = null;
        try {
            temporaryDirectory = Files.createTempDirectory(getTemporaryParent(projectDirectory), "buf-diagnose");
            workDirectory = temporaryDirectory.toFile();

            Path resolvedExecutable = getExecutable();
            getLog().info("buf executable: " + resolvedExecutable);
            getLog().info("buf version: " + readVersion(resolvedExecutable, temporaryDirectory));
            getLog().info("Input: " + toInput() + " (" + resolveInputPath() + ")");

            Path configuration = findConfigurationFile();
            getLog().info("Configuration source: "
                    + (configuration == null
                            ? "(buf defaults; no buf.yaml found)"
                            : configFile != null ? "explicit " + configuration : "auto-discovered " + configuration));

            List<LintRule> rules = loadRules();
            List<String> ruleIds =
                    rules.stream().map(LintRule::getLintRuleId).sorted().collect(Collectors.toList());
            getLog().info("Discovered Java custom rules (" + ruleIds.size() + "):");
            if (ruleIds.isEmpty()) {
                getLog().info("  (none)");
            } else {
                for (String id : ruleIds) {
                    getLog().info("  " + id
                            + (disabledRules != null && disabledRules.contains(id) ? " (disabled)" : ""));
                }
            }
            getLog().info("Disabled custom rule IDs: " + formatIds(disabledRules));
        } catch (IllegalArgumentException ex) {
            failure = new MojoExecutionException("Cannot diagnose buf configuration: " + ex.getMessage(), ex);
        } catch (IOException ex) {
            failure = new MojoExecutionException("Cannot diagnose buf configuration: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            failure = new MojoExecutionException("buf diagnosis has been interrupted", ex);
        } finally {
            workDirectory = originalWorkDirectory;
            if (temporaryDirectory != null) {
                try {
                    deleteDirectory(temporaryDirectory);
                } catch (IOException ex) {
                    if (failure == null) {
                        failure = new MojoExecutionException(
                                "Cannot remove temporary buf diagnostic directory '" + temporaryDirectory + "'", ex);
                    } else {
                        failure.addSuppressed(ex);
                    }
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    Path resolveInputPath() {
        Path path = input.toPath();
        return (path.isAbsolute() ? path : projectDirectory.toPath().resolve(path))
                .toAbsolutePath()
                .normalize();
    }

    Path findConfigurationFile() {
        if (configFile != null) {
            Path path = configFile.toPath();
            return (path.isAbsolute() ? path : projectDirectory.toPath().resolve(path))
                    .toAbsolutePath()
                    .normalize();
        }
        Path directory = resolveInputPath();
        if (Files.isRegularFile(directory)) {
            directory = directory.getParent();
        }
        while (directory != null) {
            Path candidate = directory.resolve("buf.yaml");
            if (Files.isRegularFile(candidate)) {
                return candidate.toAbsolutePath().normalize();
            }
            directory = directory.getParent();
        }
        return null;
    }

    protected String readVersion(Path executable, Path temporaryDirectory) throws IOException, InterruptedException {
        Path outputFile = Files.createTempFile(temporaryDirectory, "buf-version", ".log");
        try {
            Process process = new ProcessBuilder(executable.toString(), "--version")
                    .directory(projectDirectory)
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile.toFile())
                    .start();
            if (!processCompletedWithinTimeout(process)) {
                throw new IOException("buf --version timed out after 5 seconds");
            }
            String output = new String(Files.readAllBytes(outputFile), StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0) {
                throw new IOException("buf --version failed with exit code " + process.exitValue() + ": " + output);
            }
            if (output.isEmpty()) {
                throw new IOException("buf --version returned no version information");
            }
            return output;
        } finally {
            Files.deleteIfExists(outputFile);
        }
    }

    private boolean processCompletedWithinTimeout(Process process) throws InterruptedException {
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor();
                return false;
            }
            return true;
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            try {
                process.waitFor();
            } catch (InterruptedException waitException) {
                ex.addSuppressed(waitException);
            }
            throw ex;
        }
    }

    static Path getTemporaryParent(File projectDirectory) throws IOException {
        Path temporary =
                Paths.get(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
        Path project = projectDirectory.toPath().toRealPath();
        Path existingParent = temporary;
        while (existingParent != null && !Files.exists(existingParent)) {
            existingParent = existingParent.getParent();
        }
        if (existingParent == null) {
            throw new IOException("Cannot locate a temporary directory");
        }
        Path resolved = existingParent
                .toRealPath()
                .resolve(existingParent.relativize(temporary))
                .normalize();
        if (resolved.startsWith(project)) {
            temporary = project.getParent();
            if (temporary == null) {
                throw new IOException("Cannot locate a temporary directory outside the project");
            }
        }
        return temporary;
    }

    private static String formatIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return "(none)";
        }
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(Comparator.naturalOrder());
        return String.join(", ", sorted);
    }

    static void deleteDirectory(Path directory) throws IOException {
        Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                if (exception != null) {
                    throw exception;
                }
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
