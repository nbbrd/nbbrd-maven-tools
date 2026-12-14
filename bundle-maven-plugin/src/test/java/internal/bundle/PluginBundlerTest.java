package internal.bundle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import nbbrd.bundle.maven.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PluginBundlerTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-01-02T03:04:06Z");

    @TempDir
    Path temp;

    @Test
    void installsNbmsIntoClustersAndRegistersEachOnce() throws IOException {
        Path app = zip("app.zip", "app/etc/demo.clusters", "platform\r\nexisting\r\n");
        Path one = zip(
                "one.nbm",
                "Info/info.xml",
                "metadata",
                "netbeans/modules/one.jar",
                "one",
                "netbeans/config/Modules/one.xml",
                "enabled");
        Path two = zip("two.nbm", "netbeans/modules/two.jar", "two");
        Path output = temp.resolve("out.zip");
        bundle(app, output, "netbeans", null, plugin(one, "extra"), plugin(two, "extra"));
        try (Archive archive = new Archive(temp)) {
            archive.read(output);
            assertThat(text(archive, "app/extra/modules/one.jar")).isEqualTo("one");
            assertThat(text(archive, "app/extra/modules/two.jar")).isEqualTo("two");
            assertThat(text(archive, "app/extra/config/Modules/one.xml")).isEqualTo("enabled");
            assertThat(text(archive, "app/etc/demo.clusters")).isEqualTo("platform\r\nexisting\r\nextra\r\n");
            assertThat(archive.entries).doesNotContainKey("app/extra/Info/info.xml");
        }
        Path second = temp.resolve("out2.zip");
        bundle(app, second, "netbeans", null, plugin(one, "extra"), plugin(two, "extra"));
        assertThat(Files.readAllBytes(second)).isEqualTo(Files.readAllBytes(output));
    }

    @Test
    void installsJarsNonRecursivelyWithoutChangingLaunchers() throws IOException {
        Path app = zip("app.zip", "app/bin/demo", "ENDORSED_DIR=plugins\n");
        Path jar = zip("plugin.jar", "META-INF/services/example.Plugin", "example.PluginImpl");
        Path library = zip("dependency.jar", "library.txt", "library");
        Path output = temp.resolve("out.tgz");
        bundle(app, output, "appassembler", "plugins", plugin(jar, null), plugin(library, null));
        try (Archive archive = new Archive(temp)) {
            archive.read(output);
            assertThat(text(archive, "app/bin/demo")).isEqualTo("ENDORSED_DIR=plugins\n");
            assertThat(Files.readAllBytes(archive.entries.get("app/plugins/plugin.jar").content))
                    .isEqualTo(Files.readAllBytes(jar));
            assertThat(archive.entries).containsKey("app/plugins/dependency.jar");
        }
    }

    @Test
    void rejectsCollisionsWithoutReplacingExistingOutput() throws IOException {
        Path app = zip("app.zip", "app/etc/demo.clusters", "platform\n", "app/extra/modules/one.jar", "original");
        Path plugin = zip("one.nbm", "netbeans/modules/one.jar", "replacement");
        Path output = temp.resolve("out.zip");
        Files.write(output, "previous".getBytes(StandardCharsets.UTF_8));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> bundle(app, output, "netbeans", null, plugin(plugin, "extra")))
                .withMessageContaining("Conflicting archive entry");
        assertThat(new String(Files.readAllBytes(output), StandardCharsets.UTF_8))
                .isEqualTo("previous");
    }

    @Test
    void rejectsOfflinePayloadsAndUnsafeDirectories() throws IOException {
        Path app = zip("app.zip", "app/etc/demo.clusters", "platform\n");
        Path external = zip("external.nbm", "netbeans/modules/library.jar.external", "URL");
        Path packed = zip("packed.nbm", "netbeans/modules/library.jar.pack.gz", "packed");
        for (Path file : Arrays.asList(external, packed)) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> bundle(app, temp.resolve("out.zip"), "netbeans", null, plugin(file, "extra")))
                    .withMessageContaining("Unsupported offline NBM payload");
        }
        Path jar = zip("plugin.jar", "test", "data");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> bundle(app, temp.resolve("out.zip"), "appassembler", "../plugins", plugin(jar, null)))
                .withMessageContaining("Unsafe archive path");
    }

    @Test
    void refusesToOverwriteAnyInput() throws IOException {
        Path app = zip("app.zip", "app/bin/demo", "script");
        Path jar = zip("plugin.jar", "test", "data");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> bundle(app, app, "appassembler", "plugins", plugin(jar, null)))
                .withMessageContaining("distinct from all inputs");
    }

    private void bundle(Path app, Path output, String type, String endorsedDir, Plugin... plugins) throws IOException {
        PluginBundler.bundle(temp, app, output, "app", type, "demo", endorsedDir, Arrays.asList(plugins), TIMESTAMP);
    }

    private static Plugin plugin(Path file, String cluster) {
        Plugin result = new Plugin();
        result.setFile(file.toFile());
        result.setCluster(cluster);
        return result;
    }

    private Path zip(String name, String... entries) throws IOException {
        Path result = temp.resolve(name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(result))) {
            for (int i = 0; i < entries.length; i += 2) {
                zip.putNextEntry(new ZipEntry(entries[i]));
                zip.write(entries[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return result;
    }

    private static String text(Archive archive, String name) throws IOException {
        return new String(Files.readAllBytes(archive.entries.get(name).content), StandardCharsets.UTF_8);
    }
}
