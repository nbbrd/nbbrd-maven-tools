package nbbrd.buf.maven.plugin;

import internal.buf.Buf;
import internal.buf.IgnoreReport;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import nbbrd.buf.spi.LintRule;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.InputLocation;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/** Explain declared Buf lint exemptions without running lint. */
@Mojo(name = "explain-ignores", threadSafe = true, requiresProject = false)
public final class ExplainIgnoresMojo extends AbstractBufMojo {

    private static final Pattern DIRECTIVE = Pattern.compile("^\\s*//\\s*buf:lint:ignore\\s+(\\S+)(?:\\s+(.*))?$");

    /** IDs of Java custom rules to disable. */
    @Parameter(property = "buf.disabledRules")
    List<String> disabledRules;

    @Parameter(defaultValue = "${mojoExecution}", readonly = true)
    MojoExecution execution;

    @Parameter(defaultValue = "${session}", readonly = true)
    MavenSession session;

    @Override
    public void execute() throws MojoExecutionException {
        initializePaths();
        File originalWorkDirectory = workDirectory;
        Path temporaryDirectory = null;
        MojoExecutionException failure = null;
        try {
            temporaryDirectory = Files.createTempDirectory(
                    DiagnosticMojo.getTemporaryParent(projectDirectory), "buf-explain-ignores");
            workDirectory = temporaryDirectory.toFile();
            Path executablePath = getExecutable();
            if (!executablePath.isAbsolute()) {
                executablePath = projectDirectory
                        .toPath()
                        .resolve(executablePath)
                        .toAbsolutePath()
                        .normalize();
            }
            Path project = projectDirectory.toPath().toAbsolutePath().normalize();
            Path inputPath = input.toPath();
            inputPath = (inputPath.isAbsolute() ? inputPath : project.resolve(inputPath)).normalize();
            String bufInput = inputPath.equals(project)
                    ? "."
                    : inputPath.startsWith(project)
                            ? project.relativize(inputPath).toString()
                            : inputPath.toString();
            Path configPath =
                    configFile != null ? project.resolve(configFile.toPath()).normalize() : null;
            Buf buf = Buf.builder()
                    .executable(executablePath)
                    .workingDirectory(project)
                    .input(bufInput)
                    .configFile(configPath)
                    .build();
            explain(buf, project, inputPath, configPath);
        } catch (IllegalArgumentException | IOException ex) {
            failure = new MojoExecutionException("Cannot explain buf lint ignores: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            failure = new MojoExecutionException("Explaining buf lint ignores was interrupted", ex);
        } finally {
            workDirectory = originalWorkDirectory;
            if (temporaryDirectory != null) {
                try {
                    DiagnosticMojo.deleteDirectory(temporaryDirectory);
                } catch (IOException ex) {
                    if (failure == null) {
                        failure = new MojoExecutionException("Cannot remove " + temporaryDirectory, ex);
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

    private void explain(Buf buf, Path project, Path inputPath, Path explicitConfig)
            throws IOException, InterruptedException {
        getLog().info("Declared exemptions only; actual suppressed violations are not evaluated.");
        Map<String, String> files = Files.exists(inputPath) ? buf.listFiles() : Collections.emptyMap();
        if (!Files.exists(inputPath)) {
            getLog().info("No protobuf input found in " + inputPath);
        }
        Set<Path> configurations = new LinkedHashSet<>();
        if (explicitConfig != null) {
            configurations.add(explicitConfig);
        } else {
            Path config = findConfig(inputPath);
            if (config != null) {
                configurations.add(config);
            }
            if (config == null) {
                Path workspace = findWorkspace(inputPath);
                if (workspace != null) {
                    configurations.addAll(IgnoreReport.workspaceConfigurations(workspace, inputPath));
                }
                for (String file : files.values()) {
                    Path moduleConfig = findConfig(project.resolve(file).normalize());
                    if (moduleConfig != null) {
                        configurations.add(moduleConfig);
                    }
                }
            }
        }
        Map<String, Map<String, String>> descriptionsByVersion = new LinkedHashMap<>();
        Map<Path, IgnoreReport.Scope> fileScopes = new LinkedHashMap<>();
        Map<IgnoreReport.Scope, Boolean> commentsEnabled = new LinkedHashMap<>();
        Map<IgnoreReport.Scope, Map<String, String>> scopeDescriptions = new LinkedHashMap<>();
        for (Path config : configurations) {
            Path root = explicitConfig != null ? project : config.getParent();
            IgnoreReport report = IgnoreReport.read(config, root);
            Map<String, String> descriptions = descriptionsByVersion.get(report.getVersion());
            if (descriptions == null) {
                descriptions = buf.lintRuleDescriptions(report.getVersion());
                descriptionsByVersion.put(report.getVersion(), descriptions);
            }
            if (report.hasPolicies()) {
                getLog().warn(config + ": policy exemptions are not expanded by this report");
            }
            for (IgnoreReport.Scope scope : report.scopes(inputPath)) {
                boolean enabled = report.commentsEnabled(scope);
                commentsEnabled.put(scope, enabled);
                scopeDescriptions.put(scope, descriptions);
                getLog().info("Scope: " + scope.getLabel() + "; Buf comment ignores "
                        + (enabled ? "enabled" : "disabled"));
                for (String declaration : report.declarations(scope, descriptions)) {
                    getLog().info("  " + declaration);
                }
                for (String name : files.values()) {
                    Path path = project.resolve(name).toAbsolutePath().normalize();
                    if (scope.contains(path)) {
                        fileScopes.put(path, scope);
                    }
                }
            }
        }
        Map<String, String> defaultDescriptions = descriptionsByVersion.get("v2");
        if (defaultDescriptions == null) {
            defaultDescriptions = buf.lintRuleDescriptions("v2");
        }
        for (String name : files.values()) {
            Path path = project.resolve(name).toAbsolutePath().normalize();
            IgnoreReport.Scope scope = fileScopes.get(path);
            boolean enabled = scope == null || commentsEnabled.get(scope);
            reportDirectives(path, enabled, scope == null ? defaultDescriptions : scopeDescriptions.get(scope));
        }
        reportDisabledRules();
    }

    private void reportDirectives(Path file, boolean enabled, Map<String, String> descriptions) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> comments = new ArrayList<>();
        boolean blockComment = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            Matcher matcher = DIRECTIVE.matcher(blockComment ? "" : line);
            if (matcher.matches()) {
                String rule = matcher.group(1);
                String comment = comments.isEmpty() ? "" : " | comment: " + String.join(" ", comments);
                if (matcher.group(2) != null && !matcher.group(2).trim().isEmpty()) {
                    comment += " | directive text: " + matcher.group(2).trim();
                }
                getLog().info(file + ":" + (i + 1) + " directive " + rule
                        + " (Buf comment ignores " + (enabled ? "enabled" : "disabled")
                        + "; Java custom rules always honor leading ignores)"
                        + IgnoreReport.description(rule, descriptions) + comment + directiveTarget(lines, i));
            } else if (!blockComment && line.startsWith("//")) {
                comments.add(line.substring(2).trim());
            } else {
                comments.clear();
            }
            blockComment = endsInBlockComment(line, blockComment);
        }
    }

    private static String directiveTarget(List<String> lines, int index) {
        for (int i = index + 1; i < lines.size(); i++) {
            String text = lines.get(i).trim();
            if (text.startsWith("//")) {
                continue;
            }
            return text.isEmpty()
                    ? " | detached from following declaration"
                    : " | before line " + (i + 1) + ": " + text;
        }
        return " | no following declaration";
    }

    private static boolean endsInBlockComment(String line, boolean blockComment) {
        boolean quoted = false;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            char next = i + 1 < line.length() ? line.charAt(i + 1) : 0;
            if (blockComment) {
                if (current == '*' && next == '/') {
                    blockComment = false;
                    i++;
                }
            } else if (quoted) {
                if (current == '\\') {
                    i++;
                } else if (current == quote) {
                    quoted = false;
                }
            } else if (current == '"' || current == '\'') {
                quoted = true;
                quote = current;
            } else if (current == '/' && next == '/') {
                break;
            } else if (current == '/' && next == '*') {
                blockComment = true;
                i++;
            }
        }
        return blockComment;
    }

    private void reportDisabledRules() {
        Set<String> discovered = new LinkedHashSet<>();
        for (LintRule rule : loadRules()) {
            discovered.add(rule.getLintRuleId());
        }
        getLog().info("Disabled Java custom rules (independent of buf.yaml):");
        if (disabledRules == null || disabledRules.isEmpty()) {
            getLog().info("  (none)");
            return;
        }
        for (String id : disabledRules) {
            getLog().info("  " + disabledRuleLocation(id) + " " + id
                    + (discovered.contains(id) ? " (discovered)" : " (not discovered)")
                    + " - no description provided by the Java custom-rule SPI");
        }
        getLog().info("  Java custom rules honor leading ignore comments regardless of Buf comment settings.");
    }

    private String disabledRuleLocation(String id) {
        if (session != null && session.getUserProperties().containsKey("buf.disabledRules")) {
            return "user property -Dbuf.disabledRules";
        }
        if (execution != null && execution.getConfiguration() != null) {
            Xpp3Dom node = execution.getConfiguration().getChild("disabledRules");
            if (node != null) {
                for (Xpp3Dom child : node.getChildren()) {
                    if (id.equals(child.getValue()) && child.getInputLocation() instanceof InputLocation) {
                        InputLocation location = (InputLocation) child.getInputLocation();
                        if (location.getSource() != null) {
                            return location.getSource().getLocation() + ":" + location.getLineNumber();
                        }
                    }
                }
            }
        }
        return "effective Maven configuration buf.disabledRules (source location unavailable)";
    }

    private static Path findConfig(Path path) {
        Path directory = Files.isDirectory(path) ? path : path.getParent();
        while (directory != null) {
            Path candidate = directory.resolve("buf.yaml");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            if (Files.isRegularFile(directory.resolve("buf.work.yaml"))) {
                return null;
            }
            directory = directory.getParent();
        }
        return null;
    }

    private static Path findWorkspace(Path path) {
        Path directory = Files.isDirectory(path) ? path : path.getParent();
        while (directory != null) {
            Path candidate = directory.resolve("buf.work.yaml");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            if (Files.isRegularFile(directory.resolve("buf.yaml"))) {
                return null;
            }
            directory = directory.getParent();
        }
        return null;
    }
}
