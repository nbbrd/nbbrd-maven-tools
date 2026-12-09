package internal.buf;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

/** Reads declared lint exemptions without executing lint. */
public final class IgnoreReport {

    private final Path file;
    private final Path root;
    private final List<String> lines;
    private final MappingNode document;
    private final String version;

    private IgnoreReport(Path file, Path root, List<String> lines, MappingNode document, String version) {
        this.file = file;
        this.root = root;
        this.lines = lines;
        this.document = document;
        this.version = version;
    }

    public static IgnoreReport read(Path file, Path root) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            Node document = new Yaml(options).compose(reader);
            if (!(document instanceof MappingNode)) {
                throw new IOException("Expected a mapping in " + file);
            }
            String version = scalar(value((MappingNode) document, "version"));
            if (!"v1".equals(version) && !"v1beta1".equals(version) && !"v2".equals(version)) {
                throw new IOException("Unsupported buf configuration version in " + file + ": " + version);
            }
            return new IgnoreReport(
                    file, root, Files.readAllLines(file, StandardCharsets.UTF_8), (MappingNode) document, version);
        } catch (YAMLException ex) {
            throw new IOException("Cannot parse " + file + ": " + ex.getMessage(), ex);
        }
    }

    public static List<Path> workspaceConfigurations(Path workspace, Path input) throws IOException {
        try (Reader reader = Files.newBufferedReader(workspace, StandardCharsets.UTF_8)) {
            Node document = new Yaml(new LoaderOptions()).compose(reader);
            if (!(document instanceof MappingNode)) {
                throw new IOException("Expected a mapping in " + workspace);
            }
            Node directories = value((MappingNode) document, "directories");
            if (!(directories instanceof SequenceNode)) {
                throw new IOException("Expected directories sequence in " + workspace);
            }
            List<Path> result = new ArrayList<>();
            for (Node node : ((SequenceNode) directories).getValue()) {
                String name = scalar(node);
                if (name == null) {
                    throw new IOException("Expected directory in " + workspace + ":" + line(node));
                }
                Path root = workspace.getParent().resolve(name).normalize();
                if (input.startsWith(root) || root.startsWith(input)) {
                    Path config = root.resolve("buf.yaml");
                    if (Files.isRegularFile(config)) {
                        result.add(config);
                    }
                }
            }
            return result;
        } catch (YAMLException ex) {
            throw new IOException("Cannot parse " + workspace + ": " + ex.getMessage(), ex);
        }
    }

    public String getVersion() {
        return version;
    }

    public List<Scope> scopes(Path input) throws IOException {
        Node defaultLint = value(document, "lint");
        Node modules = value(document, "modules");
        if (!"v2".equals(version) || modules == null) {
            return Collections.singletonList(
                    new Scope(root, defaultLint, "module " + root, Collections.emptyList(), Collections.emptyList()));
        }
        if (!(modules instanceof SequenceNode)) {
            throw new IOException("Expected modules sequence in " + file);
        }
        List<Scope> result = new ArrayList<>();
        for (Node node : ((SequenceNode) modules).getValue()) {
            if (!(node instanceof MappingNode)) {
                throw new IOException("Expected module mapping in " + file + ":" + line(node));
            }
            MappingNode module = (MappingNode) node;
            String path = scalar(value(module, "path"));
            if (path == null) {
                throw new IOException("Missing module path in " + file + ":" + line(node));
            }
            Path moduleRoot = root.resolve(path).normalize();
            if (!input.startsWith(moduleRoot) && !moduleRoot.startsWith(input)) {
                continue;
            }
            Node moduleLint = value(module, "lint");
            result.add(new Scope(
                    moduleRoot,
                    moduleLint != null ? moduleLint : defaultLint,
                    "module " + path + (moduleLint != null ? " (module lint)" : " (workspace lint)"),
                    paths(value(module, "includes")),
                    paths(value(module, "excludes"))));
        }
        return result;
    }

    public List<String> declarations(Scope scope, Map<String, String> descriptions) throws IOException {
        if (scope.lint == null) {
            return Collections.emptyList();
        }
        if (!(scope.lint instanceof MappingNode)) {
            throw new IOException("Expected lint mapping in " + file + ":" + line(scope.lint));
        }
        MappingNode lint = (MappingNode) scope.lint;
        List<String> result = new ArrayList<>();
        for (String key : new String[] {"except", "ignore"}) {
            Node entries = value(lint, key);
            if (entries == null) {
                continue;
            }
            if (!(entries instanceof SequenceNode)) {
                throw new IOException("Expected " + key + " sequence in " + file + ":" + line(entries));
            }
            for (Node entry : ((SequenceNode) entries).getValue()) {
                String text = requireScalar(entry);
                result.add(location(entry) + " " + key + " " + text
                        + ("except".equals(key) ? description(text, descriptions) : " (all Buf lint rules)")
                        + rationale(entry));
            }
        }
        Node only = value(lint, "ignore_only");
        if (only != null) {
            if (!(only instanceof MappingNode)) {
                throw new IOException("Expected ignore_only mapping in " + file + ":" + line(only));
            }
            for (NodeTuple entry : ((MappingNode) only).getValue()) {
                String rule = requireScalar(entry.getKeyNode());
                if (!(entry.getValueNode() instanceof SequenceNode)) {
                    throw new IOException("Expected ignore_only paths in " + file + ":" + line(entry.getValueNode()));
                }
                for (Node path : ((SequenceNode) entry.getValueNode()).getValue()) {
                    result.add(location(path) + " ignore_only " + rule + " " + requireScalar(path)
                            + description(rule, descriptions) + rationale(entry.getKeyNode()) + rationale(path));
                }
            }
        }
        return result;
    }

    public boolean commentsEnabled(Scope scope) throws IOException {
        if (scope.lint == null) {
            return "v2".equals(version);
        }
        if (!(scope.lint instanceof MappingNode)) {
            throw new IOException("Expected lint mapping in " + file + ":" + line(scope.lint));
        }
        String key = "v2".equals(version) ? "disallow_comment_ignores" : "allow_comment_ignores";
        String text = scalar(value((MappingNode) scope.lint, key));
        if (text == null) {
            return "v2".equals(version);
        }
        if (!"true".equals(text) && !"false".equals(text)) {
            throw new IOException("Invalid " + key + " in " + file + ": " + text);
        }
        return "v2".equals(version) ? !"true".equals(text) : "true".equals(text);
    }

    public boolean hasPolicies() {
        return value(document, "policies") != null;
    }

    public static String description(String rule, Map<String, String> descriptions) {
        String description = descriptions.get(rule);
        return description != null ? " - " + description : " - description unavailable (custom or unknown rule)";
    }

    private List<Path> paths(Node node) throws IOException {
        if (node == null) {
            return Collections.emptyList();
        }
        if (!(node instanceof SequenceNode)) {
            throw new IOException("Expected path sequence in " + file + ":" + line(node));
        }
        List<Path> result = new ArrayList<>();
        for (Node path : ((SequenceNode) node).getValue()) {
            result.add(root.resolve(requireScalar(path)).normalize());
        }
        return result;
    }

    private String requireScalar(Node node) throws IOException {
        String text = scalar(node);
        if (text == null) {
            throw new IOException("Expected scalar in " + file + ":" + line(node));
        }
        return text;
    }

    private String location(Node node) {
        return file + ":" + line(node);
    }

    private String rationale(Node node) {
        int index = node.getStartMark().getLine();
        List<String> comments = new ArrayList<>();
        for (int i = index - 1; i >= 0; i--) {
            String text = lines.get(i).trim();
            if (!text.startsWith("#")) {
                break;
            }
            comments.add(0, text.substring(1).trim());
        }
        String source = lines.get(index);
        int end = node.getEndMark().getLine() == index ? node.getEndMark().getColumn() : source.length();
        String remainder = source.substring(Math.min(end, source.length())).trim();
        if (remainder.startsWith(":")) {
            remainder = remainder.substring(1).trim();
        }
        if (remainder.startsWith("#")) {
            comments.add(remainder.substring(1).trim());
        }
        comments.removeIf(String::isEmpty);
        return comments.isEmpty() ? "" : " | comment: " + String.join(" ", comments);
    }

    private static int line(Node node) {
        return node.getStartMark().getLine() + 1;
    }

    private static Node value(MappingNode mapping, String key) {
        for (NodeTuple entry : mapping.getValue()) {
            if (key.equals(scalar(entry.getKeyNode()))) {
                return entry.getValueNode();
            }
        }
        return null;
    }

    private static String scalar(Node node) {
        return node instanceof ScalarNode ? ((ScalarNode) node).getValue() : null;
    }

    public static final class Scope {
        private final Path root;
        private final Node lint;
        private final String label;
        private final List<Path> includes;
        private final List<Path> excludes;

        private Scope(Path root, Node lint, String label, List<Path> includes, List<Path> excludes) {
            this.root = root;
            this.lint = lint;
            this.label = label;
            this.includes = includes;
            this.excludes = excludes;
        }

        public String getLabel() {
            return label
                    + (includes.isEmpty() ? "" : " includes " + includes)
                    + (excludes.isEmpty() ? "" : " excludes " + excludes);
        }

        public boolean contains(Path path) {
            return path.startsWith(root)
                    && (includes.isEmpty() || includes.stream().anyMatch(path::startsWith))
                    && excludes.stream().noneMatch(path::startsWith);
        }
    }
}
