package nbbrd.pages.maven.plugin;

import com.github.mustachejava.DefaultMustacheFactory;
import com.github.mustachejava.MustacheException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Generate an HTML index page for the contents of a directory. */
@Mojo(name = "generate-index", threadSafe = true, requiresProject = false)
public final class GenerateIndexMojo extends AbstractMojo {

    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();
    private static final String DEFAULT_TEMPLATE = "/nbbrd/pages/maven/plugin/index.mustache";

    /** Directory whose immediate contents are listed. */
    @Parameter(property = "pages.directory", defaultValue = "${project.basedir}")
    File directory;

    /** Text used for the page title and heading; defaults to the directory name. */
    @Parameter(property = "pages.title")
    String title;

    /** Output HTML file; defaults to {@code index.html} in the source directory. */
    @Parameter(property = "pages.outputFile")
    File outputFile;

    /** List directories only. */
    @Parameter(property = "pages.directoriesOnly", defaultValue = "false")
    boolean directoriesOnly;

    /** Sort entry names in ascending or descending order. */
    @Parameter(property = "pages.sortOrder", defaultValue = "ascending")
    String sortOrder;

    /** Glob patterns for entry names to include; an empty list includes every entry. */
    @Parameter(property = "pages.includes")
    List<String> includes;

    /** Glob patterns for entry names to exclude. */
    @Parameter(property = "pages.excludes")
    List<String> excludes;

    /** Optional UTF-8 Mustache template for the generated page. */
    @Parameter(property = "pages.templateFile")
    File templateFile;

    @Parameter(defaultValue = "${project.basedir}", readonly = true)
    File projectDirectory;

    @Override
    public void execute() throws MojoExecutionException {
        Path baseDirectory = projectDirectory != null
                ? projectDirectory.toPath().toAbsolutePath().normalize()
                : Paths.get(".").toAbsolutePath().normalize();
        Path sourceDirectory = resolve(directory != null ? directory : baseDirectory.toFile(), baseDirectory);
        Path destination =
                outputFile != null ? resolve(outputFile, baseDirectory) : sourceDirectory.resolve("index.html");

        if (!Files.isDirectory(sourceDirectory, LinkOption.NOFOLLOW_LINKS)) {
            throw new MojoExecutionException("Index source is not a directory: " + sourceDirectory);
        }

        try {
            String pageTitle = title != null ? title : getDirectoryName(sourceDirectory);
            List<Path> entries = listEntries(sourceDirectory, destination);
            Path template = templateFile != null ? resolve(templateFile, baseDirectory) : null;
            String html = renderTemplate(template, pageTitle, entries);
            Path parent = destination.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(destination, html.getBytes(StandardCharsets.UTF_8));
            getLog().info("Generated directory index: " + destination);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot generate directory index: " + ex.getMessage(), ex);
        }
    }

    private List<Path> listEntries(Path sourceDirectory, Path destination) throws IOException, MojoExecutionException {
        List<PathMatcher> includeMatchers = compilePatterns(sourceDirectory.getFileSystem(), includes, "includes");
        List<PathMatcher> excludeMatchers = compilePatterns(sourceDirectory.getFileSystem(), excludes, "excludes");
        Comparator<Path> comparator =
                Comparator.comparing(path -> path.getFileName().toString());
        if ("descending".equalsIgnoreCase(sortOrder)) {
            comparator = comparator.reversed();
        } else if (sortOrder != null && !"ascending".equalsIgnoreCase(sortOrder)) {
            throw new MojoExecutionException(
                    "Invalid pages.sortOrder '" + sortOrder + "': use ascending or descending");
        }
        try (Stream<Path> paths = Files.list(sourceDirectory)) {
            return paths.filter(path -> !path.toAbsolutePath().normalize().equals(destination))
                    .filter(path -> !directoriesOnly || isDirectory(path))
                    .filter(path -> includeMatchers.isEmpty() || matchesAny(includeMatchers, path.getFileName()))
                    .filter(path -> !matchesAny(excludeMatchers, path.getFileName()))
                    .sorted(comparator)
                    .collect(Collectors.toList());
        }
    }

    private static List<PathMatcher> compilePatterns(FileSystem fileSystem, List<String> patterns, String parameter)
            throws MojoExecutionException {
        if (patterns == null) {
            return Collections.emptyList();
        }
        List<PathMatcher> result = new ArrayList<>();
        for (String pattern : patterns) {
            try {
                result.add(fileSystem.getPathMatcher("glob:" + pattern));
            } catch (IllegalArgumentException ex) {
                throw new MojoExecutionException("Invalid pages." + parameter + " glob '" + pattern + "'", ex);
            }
        }
        return result;
    }

    private static boolean matchesAny(List<PathMatcher> matchers, Path name) {
        return matchers.stream().anyMatch(matcher -> matcher.matches(name));
    }

    private static boolean isDirectory(Path path) {
        return Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
    }

    private static Path resolve(File file, Path baseDirectory) {
        Path path = file.toPath();
        return (path.isAbsolute() ? path : baseDirectory.resolve(path))
                .toAbsolutePath()
                .normalize();
    }

    private static String getDirectoryName(Path directory) {
        Path fileName = directory.getFileName();
        return fileName != null ? fileName.toString() : directory.toString();
    }

    private static String renderTemplate(Path templateFile, String title, List<Path> entries) throws IOException {
        Map<String, Object> context = new HashMap<>();
        context.put("title", title);
        context.put(
                "entries",
                entries.stream().map(GenerateIndexMojo::templateEntry).collect(Collectors.toList()));
        String templateName = templateFile == null ? DEFAULT_TEMPLATE : templateFile.toString();
        try (Reader reader = openTemplate(templateFile)) {
            StringWriter output = new StringWriter();
            DefaultMustacheFactory factory =
                    templateFile == null ? defaultTemplateFactory() : new DefaultMustacheFactory();
            factory.compile(reader, templateName).execute(output, context);
            return output.toString();
        } catch (MustacheException ex) {
            throw new IOException("Cannot render template '" + templateName + "': " + ex.getMessage(), ex);
        }
    }

    private static Reader openTemplate(Path templateFile) throws IOException {
        if (templateFile != null) {
            return Files.newBufferedReader(templateFile, StandardCharsets.UTF_8);
        }
        InputStream resource = GenerateIndexMojo.class.getResourceAsStream(DEFAULT_TEMPLATE);
        if (resource == null) {
            throw new IOException("Default template not found: " + DEFAULT_TEMPLATE);
        }
        try (Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            StringBuilder contents = new StringBuilder();
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                contents.append(buffer, 0, count);
            }
            // Preserve the original LF output regardless of checkout line endings.
            return new StringReader(contents.toString().replace("\r\n", "\n"));
        }
    }

    private static DefaultMustacheFactory defaultTemplateFactory() {
        // Keep the original default page's escaping without changing custom templates.
        return new DefaultMustacheFactory() {
            @Override
            public void encode(String value, Writer writer) {
                try {
                    writer.write(escapeHtml(value));
                } catch (IOException ex) {
                    throw new MustacheException("Cannot escape template value", ex);
                }
            }
        };
    }

    private static Map<String, Object> templateEntry(Path path) {
        String name = path.getFileName().toString();
        boolean directory = isDirectory(path);
        Map<String, Object> result = new HashMap<>();
        result.put("name", name);
        result.put("href", encodePathSegment(name) + (directory ? "/" : ""));
        result.put("directory", directory);
        return result;
    }

    static String encodePathSegment(String segment) {
        StringBuilder result = new StringBuilder();
        for (byte value : segment.getBytes(StandardCharsets.UTF_8)) {
            int unsigned = value & 0xFF;
            if (isUnreserved(unsigned)) {
                result.append((char) unsigned);
            } else {
                result.append('%').append(HEX_DIGITS[unsigned >>> 4]).append(HEX_DIGITS[unsigned & 0x0F]);
            }
        }
        return result.toString();
    }

    private static boolean isUnreserved(int value) {
        return value >= 'a' && value <= 'z'
                || value >= 'A' && value <= 'Z'
                || value >= '0' && value <= '9'
                || value == '-'
                || value == '.'
                || value == '_'
                || value == '~';
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
