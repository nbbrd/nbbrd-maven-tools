package nbbrd.pages.maven.plugin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GenerateIndexMojoTest {

    @TempDir
    Path temp;

    @Test
    void generatesDirectoryOnlyIndexWithEscapedLabelsAndSortedEntries() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Files.createDirectories(docs.resolve("2.0"));
        Files.createDirectories(docs.resolve("1 & zero"));
        Files.createFile(docs.resolve("README.md"));
        Files.createFile(docs.resolve("a # é %.txt"));
        Path output = temp.resolve("public/index.html");

        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.title = "Documentation & <guides>";
        mojo.outputFile = output.toFile();
        mojo.directoriesOnly = true;
        mojo.execute();

        String html = new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("<title>Documentation &amp; &lt;guides&gt;</title>")
                .contains("<h1>Documentation &amp; &lt;guides&gt;</h1>")
                .contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .contains("<li><a href=\"1%20%26%20zero/\">1 &amp; zero/</a></li>")
                .contains("<li><a href=\"2.0/\">2.0/</a></li>")
                .doesNotContain("<pre>")
                .doesNotContain("README.md")
                .doesNotContain("a # é %.txt")
                .doesNotContain("index.html");
        assertThat(html.indexOf("1 &amp; zero/")).isLessThan(html.indexOf("2.0/"));
    }

    @Test
    void defaultsToIndexHtmlAndListsFiles() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Files.createFile(docs.resolve("a # é %.txt"));
        Files.createDirectories(docs.resolve("folder"));

        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.execute();

        Path output = docs.resolve("index.html");
        assertThat(Files.exists(output)).isTrue();
        String html = new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("<title>docs</title>")
                .contains("<li><a href=\"a%20%23%20%C3%A9%20%25.txt\">a # é %.txt</a></li>")
                .contains("<li><a href=\"folder/\">folder/</a></li>")
                .doesNotContain(">index.html</li>");
    }

    @Test
    void percentEncodesReservedCharactersInPathSegments() {
        assertThat(GenerateIndexMojo.encodePathSegment("a?b#c%")).isEqualTo("a%3Fb%23c%25");
    }

    @Test
    void defaultTemplatePreservesEscapingAndListLayout() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Files.createDirectories(docs.resolve("a=b"));
        Files.createFile(docs.resolve("b`file"));

        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.title = "Docs = ` & '";
        mojo.execute();

        String html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("<title>Docs = ` &amp; &#39;</title>")
                .contains("<ul>\n"
                        + "<li><a href=\"a%3Db/\">a=b/</a></li>\n"
                        + "<li><a href=\"b%60file\">b`file</a></li>\n"
                        + "</ul>\n");
    }

    @Test
    void filtersByNameAndSortsDescending() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Files.createDirectories(docs.resolve("v1"));
        Files.createDirectories(docs.resolve("v2"));
        Files.createDirectories(docs.resolve("v2-rc"));
        Files.createDirectories(docs.resolve("v3"));
        Files.createFile(docs.resolve("v2.txt"));
        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.directoriesOnly = true;
        mojo.sortOrder = "descending";
        mojo.includes = Arrays.asList("v1*", "v2*");
        mojo.excludes = Collections.singletonList("*-rc");
        mojo.execute();

        String html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("<li><a href=\"v2/\">v2/</a></li>\n<li><a href=\"v1/\">v1/</a></li>")
                .doesNotContain("v2-rc")
                .doesNotContain("v3/")
                .doesNotContain("v2.txt");

        mojo.includes = Collections.emptyList();
        mojo.excludes = Collections.singletonList("v?");
        mojo.execute();
        html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("v2-rc/")
                .doesNotContain("v1/")
                .doesNotContain("v2/")
                .doesNotContain("v3/");
    }

    @Test
    void invalidSortingOrGlobsFailBeforeWritingOutput() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Path output = docs.resolve("index.html");
        Files.write(output, "previous".getBytes(StandardCharsets.UTF_8));
        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.sortOrder = "random";
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("pages.sortOrder");

        mojo.sortOrder = "ascending";
        mojo.includes = Collections.singletonList("[");
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("pages.includes");
        mojo.includes = Collections.emptyList();
        mojo.excludes = Collections.singletonList("[");
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("pages.excludes");
        assertThat(new String(Files.readAllBytes(output), StandardCharsets.UTF_8))
                .isEqualTo("previous");
    }

    @Test
    void rendersCustomTemplateWithEscapedValuesAndDirectorySections() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Files.createDirectories(docs.resolve("a & b"));
        Files.createFile(docs.resolve("z #.txt"));
        Path template = temp.resolve("index.mustache");
        Files.write(
                template,
                ("<h1>{{title}}</h1>\n"
                                + "{{#entries}}<a href=\"{{href}}\">{{name}}{{#directory}}/{{/directory}}</a>\n"
                                + "{{/entries}}")
                        .getBytes(StandardCharsets.UTF_8));

        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.title = "Docs & <guides>";
        mojo.templateFile = Paths.get("index.mustache").toFile();
        mojo.execute();

        String html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html)
                .isEqualTo("<h1>Docs &amp; &lt;guides&gt;</h1>\n"
                        + "<a href=\"a%20%26%20b/\">a &amp; b/</a>\n"
                        + "<a href=\"z%20%23.txt\">z #.txt</a>\n");

        mojo.directoriesOnly = true;
        mojo.execute();
        html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html).doesNotContain("z #.txt").contains("a &amp; b/");
    }

    @Test
    void reportsTemplateErrorsBeforeWritingOutput() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Path output = docs.resolve("index.html");
        Files.write(output, "previous".getBytes(StandardCharsets.UTF_8));
        Path template = temp.resolve("index.mustache");
        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.templateFile = template.toFile();

        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("index.mustache");
        Files.write(template, "{{#entries}}".getBytes(StandardCharsets.UTF_8));
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("Cannot render template")
                .withMessageContaining("index.mustache");
        assertThat(new String(Files.readAllBytes(output), StandardCharsets.UTF_8))
                .isEqualTo("previous");
    }

    @Test
    void doesNotFollowSymbolicLinks() throws Exception {
        Path docs = Files.createDirectories(temp.resolve("docs"));
        Path target = Files.createDirectories(docs.resolve("target"));
        Path linkedDirectory = docs.resolve("linked");
        Path linkedSource = temp.resolve("linked-source");
        try {
            Files.createSymbolicLink(linkedDirectory, target.getFileName());
            Files.createSymbolicLink(linkedSource, docs);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable: " + ex.getMessage());
        }

        GenerateIndexMojo mojo = new GenerateIndexMojo();
        mojo.projectDirectory = temp.toFile();
        mojo.directory = docs.toFile();
        mojo.execute();

        String html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html)
                .contains("<li><a href=\"linked\">linked</a></li>")
                .contains("<li><a href=\"target/\">target/</a></li>");

        mojo.directoriesOnly = true;
        mojo.execute();
        html = new String(Files.readAllBytes(docs.resolve("index.html")), StandardCharsets.UTF_8);
        assertThat(html).doesNotContain("href=\"linked\"").contains("<li><a href=\"target/\">target/</a></li>");

        mojo.directory = linkedSource.toFile();
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(mojo::execute)
                .withMessageContaining("Index source is not a directory");
    }

    @Test
    void rejectsNonDirectoryInput() {
        Path file = temp.resolve("file.txt");
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(() -> {
                    GenerateIndexMojo mojo = new GenerateIndexMojo();
                    mojo.projectDirectory = temp.toFile();
                    mojo.directory = file.toFile();
                    mojo.execute();
                })
                .withMessageContaining("Index source is not a directory");
    }
}
