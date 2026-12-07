package nbbrd.buf.maven.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiagnosticMojoTest {

    @Test
    void findsConfigurationFromInputAndHonorsExplicitFile(@TempDir Path dir) throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        Path input = Files.createDirectories(project.resolve("src/main/proto"));
        Path discovered = Files.createFile(project.resolve("buf.yaml"));
        DiagnosticMojo mojo = new DiagnosticMojo();
        mojo.projectDirectory = project.toFile();
        mojo.input = input.toFile();

        assertThat(mojo.findConfigurationFile()).isEqualTo(discovered);

        Path explicit = Files.createFile(project.resolve("buf-lint.yaml"));
        mojo.configFile = Paths.get("buf-lint.yaml").toFile();
        assertThat(mojo.findConfigurationFile()).isEqualTo(explicit);
    }

    @Test
    void diagnosisDoesNotCreateProjectFiles(@TempDir Path dir) throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        Path input = Files.createDirectories(project.resolve("src/main/proto"));
        Files.createFile(project.resolve("buf.yaml"));
        DiagnosticMojo mojo = new DiagnosticMojo();
        mojo.projectDirectory = project.toFile();
        mojo.input = input.toFile();
        mojo.executable = javaExecutable().toFile();
        mojo.workDirectory = project.resolve("target/buf").toFile();
        mojo.disabledRules = Arrays.asList("RPC_DTO_ID");

        mojo.execute();

        assertThat(project.resolve("target")).doesNotExist();
        assertThat(project.resolve("src/main/proto")).isDirectory();
        assertThat(project.resolve("buf.yaml")).isRegularFile();
        assertThat(mojo.workDirectory).isEqualTo(project.resolve("target/buf").toFile());
    }

    @Test
    void readsVersionWithoutLeavingTemporaryFiles(@TempDir Path dir) throws Exception {
        DiagnosticMojo mojo = new DiagnosticMojo();
        mojo.projectDirectory = dir.toFile();
        assertThat(mojo.readVersion(javaExecutable(), dir)).isNotEmpty();
        assertThat(dir).isEmptyDirectory();
    }

    private static Path javaExecutable() {
        Path executable = Paths.get(System.getProperty("java.home"), "bin", "java");
        return System.getProperty("os.name").startsWith("Windows") ? executable.resolveSibling("java.exe") : executable;
    }
}
