package nbbrd.actionlint.maven.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiagnosticMojoTest {

    @TempDir
    Path temp;

    @Test
    void reportsConfigurationWithoutLintingOrInstallingIntoProject() throws Exception {
        Path workflows = Files.createDirectories(temp.resolve(LintMojo.WORKFLOWS));
        Files.createFile(workflows.resolve("ci.yml"));
        RecordingDiagnosticMojo mojo = new RecordingDiagnosticMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.cacheDirectory = temp.resolve("cache").toFile();
        mojo.installDirectory = temp.resolve("target/actionlint").toFile();

        mojo.execute();

        assertThat(mojo.selectedFiles).containsExactly(".github/workflows/ci.yml");
        assertThat(mojo.reportedCheckers).containsExactly("ShellCheck (shellcheck)", "Pyflakes (pyflakes)");
        assertThat(mojo.cacheUsedByResolution).isNotNull();
        assertThat(mojo.cacheUsedByResolution).doesNotExist();
        assertThat(mojo.cacheUsedByResolution
                        .toAbsolutePath()
                        .normalize()
                        .startsWith(temp.toAbsolutePath().normalize()))
                .isFalse();
        assertThat(mojo.cacheDirectory).isEqualTo(temp.resolve("cache").toFile());
        assertThat(mojo.installDirectory)
                .isEqualTo(temp.resolve("target/actionlint").toFile());
        assertThat(temp.resolve("target")).doesNotExist();
        assertThat(temp.resolve("cache")).doesNotExist();
    }

    @Test
    void terminatesCheckerProbeAfterTimeout() throws Exception {
        TimedOutProcess process = new TimedOutProcess();

        assertThat(new DiagnosticMojo().processCompletedWithinTimeout(process)).isFalse();
        assertThat(process.wasForcefullyTerminated).isTrue();
        assertThat(process.wasWaitedFor).isTrue();
    }

    @Test
    void terminatesVersionProbeAndReportsTimeout() {
        TimedOutProcess process = new TimedOutProcess();
        DiagnosticMojo mojo = new DiagnosticMojo() {
            @Override
            Process startProcess(ProcessBuilder builder) {
                return process;
            }
        };
        mojo.projectDirectory = temp.toFile();

        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> mojo.readVersion(temp.resolve("actionlint")))
                .withMessageContaining("actionlint -version timed out after 5 seconds");
        assertThat(process.wasForcefullyTerminated).isTrue();
        assertThat(process.wasWaitedFor).isTrue();
        assertThat(temp).isEmptyDirectory();
    }

    @Test
    void readsVersionOutputFromCompletedProcess() throws Exception {
        DiagnosticMojo mojo = new DiagnosticMojo();
        mojo.projectDirectory = temp.toFile();
        Path java = Paths.get(System.getProperty("java.home"), "bin", "java");
        if (System.getProperty("os.name").startsWith("Windows")) {
            java = java.resolveSibling("java.exe");
        }

        assertThat(mojo.readVersion(java)).contains("version");
        assertThat(temp).isEmptyDirectory();
    }

    private final class RecordingDiagnosticMojo extends DiagnosticMojo {

        private final List<String> selectedFiles = new ArrayList<>();

        private final List<String> reportedCheckers = new ArrayList<>();

        private Path cacheUsedByResolution;

        @Override
        List<String> selectFiles() throws IOException {
            List<String> result = super.selectFiles();
            selectedFiles.addAll(result);
            return result;
        }

        @Override
        protected Path resolveExecutable() {
            cacheUsedByResolution = cacheDirectory.toPath();
            return temp.resolve("unused-actionlint");
        }

        @Override
        protected String readVersion(Path executable) {
            return "1.7.12";
        }

        @Override
        protected void reportChecker(String name, String command) {
            reportedCheckers.add(name + " (" + command + ")");
        }
    }

    private static final class TimedOutProcess extends Process {

        private boolean wasForcefullyTerminated;

        private boolean wasWaitedFor;

        @Override
        public OutputStream getOutputStream() {
            return new ByteArrayOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(new byte[0]);
        }

        @Override
        public InputStream getErrorStream() {
            return new ByteArrayInputStream(new byte[0]);
        }

        @Override
        public int waitFor() {
            wasWaitedFor = true;
            return 137;
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) {
            return false;
        }

        @Override
        public int exitValue() {
            throw new IllegalThreadStateException();
        }

        @Override
        public void destroy() {
            wasForcefullyTerminated = true;
        }

        @Override
        public Process destroyForcibly() {
            wasForcefullyTerminated = true;
            return this;
        }

        @Override
        public boolean isAlive() {
            return !wasWaitedFor;
        }
    }
}
