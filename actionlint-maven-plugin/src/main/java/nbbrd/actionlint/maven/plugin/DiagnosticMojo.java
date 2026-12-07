package nbbrd.actionlint.maven.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;

/** Report actionlint's resolved executable and the current diagnostic configuration. */
@Mojo(name = "diagnose", threadSafe = true, requiresProject = false)
public class DiagnosticMojo extends ActionlintMojo {

    @Override
    public void execute() throws MojoExecutionException {
        initializeProjectPaths();
        File originalCacheDirectory = cacheDirectory;
        File originalInstallDirectory = installDirectory;
        Path temporaryCacheDirectory = null;
        try {
            List<String> targets = selectFiles();
            if (executable == null && isWithinProject(cacheDirectory.toPath())) {
                temporaryCacheDirectory = Files.createTempDirectory(getTemporaryParent(), "actionlint-diagnose");
                cacheDirectory = temporaryCacheDirectory.toFile();
            }
            installDirectory = cacheDirectory;
            Path actionlint = resolveExecutable();
            getLog().info("actionlint executable: " + actionlint);
            getLog().info("actionlint version: " + readVersion(actionlint));
            getLog().info("Workflow files (" + targets.size() + "):");
            if (targets.isEmpty()) {
                getLog().info("  (none)");
            } else {
                for (String target : targets) {
                    getLog().info("  " + target);
                }
            }
            Path config = configFile != null ? configFile.toPath() : null;
            if (config != null && !config.isAbsolute()) {
                config = projectDirectory.toPath().resolve(config).normalize();
            }
            getLog().info("Configuration file: " + (config != null ? config : "(none)"));
            getLog().info("Ignore patterns: " + (ignores != null && !ignores.isEmpty() ? ignores : "(none)"));
            reportChecker("ShellCheck", shellcheck != null ? shellcheck : "shellcheck");
            reportChecker("Pyflakes", pyflakes != null ? pyflakes : "pyflakes");
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot diagnose actionlint configuration: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MojoExecutionException("actionlint diagnosis has been interrupted", ex);
        } finally {
            cacheDirectory = originalCacheDirectory;
            installDirectory = originalInstallDirectory;
            if (temporaryCacheDirectory != null) {
                try {
                    deleteDirectory(temporaryCacheDirectory);
                } catch (IOException ex) {
                    getLog().warn("Cannot remove temporary actionlint cache '" + temporaryCacheDirectory + "'", ex);
                }
            }
        }
    }

    protected String readVersion(Path executable) throws IOException, InterruptedException {
        Path outputFile = Files.createTempFile(getTemporaryParent(), "actionlint-version", ".log");
        try {
            Process process = startProcess(new ProcessBuilder(executable.toString(), "-version")
                    .directory(projectDirectory.toPath().toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile.toFile()));
            if (!processCompletedWithinTimeout(process)) {
                throw new IOException("actionlint -version timed out after 5 seconds");
            }
            String output = new String(Files.readAllBytes(outputFile), StandardCharsets.UTF_8).trim();
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                throw new IOException("actionlint -version failed with exit code " + exitCode + ": " + output);
            }
            return output;
        } finally {
            Files.deleteIfExists(outputFile);
        }
    }

    Process startProcess(ProcessBuilder builder) throws IOException {
        return builder.start();
    }

    protected void reportChecker(String name, String command) throws IOException, InterruptedException {
        boolean available = isCheckerAvailable(command);
        getLog().info(name + " (" + command + "): " + (available ? "available" : "not available"));
    }

    protected boolean isCheckerAvailable(String command) throws IOException, InterruptedException {
        Path output = Files.createTempFile(getTemporaryParent(), "actionlint-checker", ".log");
        try {
            Process process;
            try {
                process = new ProcessBuilder(command, "--version")
                        .directory(projectDirectory.toPath().toFile())
                        .redirectErrorStream(true)
                        .redirectOutput(output.toFile())
                        .start();
            } catch (IOException | IllegalArgumentException ex) {
                return false;
            }
            return processCompletedWithinTimeout(process) && process.exitValue() == 0;
        } finally {
            Files.deleteIfExists(output);
        }
    }

    boolean processCompletedWithinTimeout(Process process) throws InterruptedException {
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

    private boolean isWithinProject(Path path) throws IOException {
        Path project = projectDirectory.toPath().toRealPath();
        Path absolute = path.toAbsolutePath().normalize();
        Path existingParent = absolute;
        while (existingParent != null && !Files.exists(existingParent)) {
            existingParent = existingParent.getParent();
        }
        if (existingParent == null) {
            return false;
        }
        Path resolved = existingParent
                .toRealPath()
                .resolve(existingParent.relativize(absolute))
                .normalize();
        return resolved.startsWith(project);
    }

    private Path getTemporaryParent() throws IOException {
        Path temporary =
                Paths.get(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
        Path project = projectDirectory.toPath().toRealPath();
        if (isWithinProject(temporary)) {
            temporary = project.getParent();
            if (temporary == null) {
                throw new IOException("Cannot locate a temporary directory outside the project");
            }
        }
        return temporary;
    }

    private static void deleteDirectory(Path directory) throws IOException {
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
