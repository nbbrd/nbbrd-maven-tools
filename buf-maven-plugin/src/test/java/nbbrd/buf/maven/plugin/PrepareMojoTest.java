package nbbrd.buf.maven.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.nio.file.Paths;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrepareMojoTest {

    @Test
    void setsAbsoluteResolvedExecutablePropertyWithoutProtobufInput(@TempDir Path dir) throws Exception {
        PrepareMojo mojo = new PrepareMojo();
        mojo.project = new MavenProject();
        mojo.projectDirectory = dir.toFile();
        mojo.workDirectory = dir.resolve("target/buf").toFile();
        mojo.executable = dir.resolve("tools/buf").toFile();

        mojo.execute();

        assertThat(mojo.project.getProperties())
                .containsEntry(
                        PrepareMojo.RESOLVED_EXECUTABLE_PROPERTY,
                        dir.resolve("tools/buf").toString());
        assertThat(dir.resolve("src/main/proto")).doesNotExist();
    }

    @Test
    void resolvesRelativeExecutableFromProjectDirectory(@TempDir Path dir) throws Exception {
        PrepareMojo mojo = new PrepareMojo();
        mojo.project = new MavenProject();
        mojo.projectDirectory = dir.toFile();
        mojo.workDirectory = dir.resolve("target/buf").toFile();
        mojo.executable = Paths.get("tools", "buf").toFile();

        mojo.execute();

        assertThat(mojo.project.getProperties())
                .containsEntry(
                        PrepareMojo.RESOLVED_EXECUTABLE_PROPERTY,
                        dir.resolve("tools/buf").toString());
    }
}
