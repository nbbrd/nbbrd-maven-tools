package internal.buf;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IgnoreReportTest {

    @Test
    void moduleConfigurationReplacesWorkspaceAndPreservesLocations(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("buf.yaml");
        Files.write(
                config,
                ("version: v2\n"
                                + "modules:\n"
                                + "  - path: a\n"
                                + "  - path: b\n"
                                + "    lint:\n"
                                + "      disallow_comment_ignores: true\n"
                                + "      except: [FIELD_LOWER_SNAKE_CASE]\n"
                                + "lint:\n"
                                + "  except:\n"
                                + "    # Kept for compatibility\n"
                                + "    - PACKAGE_VERSION_SUFFIX\n")
                        .getBytes(StandardCharsets.UTF_8));
        IgnoreReport report = IgnoreReport.read(config, dir);
        List<IgnoreReport.Scope> scopes = report.scopes(dir);

        assertThat(scopes).hasSize(2);
        assertThat(report.commentsEnabled(scopes.get(0))).isTrue();
        assertThat(report.commentsEnabled(scopes.get(1))).isFalse();
        assertThat(report.declarations(scopes.get(0), Collections.emptyMap()))
                .singleElement()
                .asString()
                .contains(":11", "PACKAGE_VERSION_SUFFIX", "Kept for compatibility");
        assertThat(report.declarations(scopes.get(1), Collections.emptyMap()))
                .singleElement()
                .asString()
                .contains(":7", "FIELD_LOWER_SNAKE_CASE")
                .doesNotContain("PACKAGE_VERSION_SUFFIX");
        assertThat(report.scopes(dir.resolve("a"))).hasSize(1);
    }

    @Test
    void v1CommentIgnoresAreDisabledByDefault(@TempDir Path dir) throws Exception {
        Path config = dir.resolve("buf.yaml");
        Files.write(config, "version: v1\nlint:\n  except: [ENUM_PASCAL_CASE]\n".getBytes(StandardCharsets.UTF_8));
        IgnoreReport report = IgnoreReport.read(config, dir);
        assertThat(report.commentsEnabled(report.scopes(dir).get(0))).isFalse();
    }
}
