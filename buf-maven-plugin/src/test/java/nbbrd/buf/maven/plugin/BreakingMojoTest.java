package nbbrd.buf.maven.plugin;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.nio.file.Path;
import org.apache.maven.plugin.MojoFailureException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BreakingMojoTest {

    @Test
    void missingInputFails(@TempDir Path dir) {
        BreakingMojo mojo = new BreakingMojo();
        mojo.projectDirectory = dir.toFile();
        mojo.against = "baseline";

        assertThatExceptionOfType(MojoFailureException.class)
                .isThrownBy(mojo::execute)
                .withMessage("No protobuf input found in " + dir.resolve("src/main/proto"));

        mojo.input = dir.resolve("custom-proto").toFile();
        assertThatExceptionOfType(MojoFailureException.class)
                .isThrownBy(mojo::execute)
                .withMessage("No protobuf input found in " + mojo.input);
    }

    @Test
    void explicitSkipAllowsMissingInput(@TempDir Path dir) {
        BreakingMojo mojo = new BreakingMojo();
        mojo.projectDirectory = dir.toFile();
        mojo.skip = true;

        assertThatCode(mojo::execute).doesNotThrowAnyException();
    }
}
