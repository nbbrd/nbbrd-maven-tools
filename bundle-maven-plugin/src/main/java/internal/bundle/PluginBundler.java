package internal.bundle;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.experimental.UtilityClass;
import nbbrd.bundle.maven.plugin.Plugin;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

@UtilityClass
public class PluginBundler {

    public void bundle(
            Path projectDirectory,
            Path input,
            Path output,
            String applicationRoot,
            String applicationType,
            String appName,
            String endorsedDir,
            List<Plugin> plugins,
            Instant timestamp)
            throws IOException {
        String base = Archive.name(applicationRoot);
        if (!"netbeans".equals(applicationType) && !"appassembler".equals(applicationType)) {
            throw new IllegalArgumentException("applicationType must be netbeans or appassembler");
        }
        String directory = null;
        if ("appassembler".equals(applicationType)) {
            if (endorsedDir == null || (directory = Archive.name(endorsedDir)).isEmpty()) {
                throw new IllegalArgumentException("endorsedDir must be a non-empty application-relative directory");
            }
        } else {
            Launchers.component(appName, "appName");
            if (endorsedDir != null) {
                throw new IllegalArgumentException("endorsedDir is only valid for appassembler");
            }
        }
        if (plugins == null || plugins.isEmpty()) {
            throw new IllegalArgumentException("At least one plugin is required");
        }
        Path app = regularInput(resolve(projectDirectory, input));
        Path destination = resolveDestination(resolve(projectDirectory, output));
        String format = format(destination);
        if ("zip".equals(format)) {
            ZipTimestamps.validate(timestamp);
        }
        List<Path> files = new ArrayList<>();
        for (Plugin plugin : plugins) {
            if (plugin == null || plugin.getFile() == null) {
                throw new IllegalArgumentException("Each plugin must specify a file");
            }
            if ("netbeans".equals(applicationType)) {
                Launchers.component(plugin.getCluster(), "Plugin cluster");
            } else if (plugin.getCluster() != null) {
                throw new IllegalArgumentException("Plugin cluster is only valid for netbeans");
            }
            Path file = regularInput(resolve(projectDirectory, plugin.getFile().toPath()));
            String extension = "netbeans".equals(applicationType) ? ".nbm" : ".jar";
            if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) {
                throw new IllegalArgumentException("Expected " + extension + " plugin: " + file);
            }
            files.add(file);
        }
        rejectOutputInput(destination, app);
        for (Path file : files) {
            rejectOutputInput(destination, file);
        }

        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), ".bundle-output-", ".tmp");
        try {
            try (Archive archive = new Archive(destination.getParent())) {
                archive.read(app);
                if (!base.isEmpty()
                        && archive.entries.keySet().stream().noneMatch(name -> name.startsWith(base + "/"))) {
                    throw new IllegalArgumentException("Application root '" + base + "' not found in " + app);
                }
                Set<String> names = new HashSet<>();
                for (String name : archive.entries.keySet()) {
                    if (!names.add(name.toLowerCase(Locale.ROOT))) {
                        throw new IllegalArgumentException("Case-insensitive archive collision: " + name);
                    }
                }
                Set<String> clusters = new LinkedHashSet<>();
                for (int i = 0; i < plugins.size(); i++) {
                    Path file = files.get(i);
                    if ("netbeans".equals(applicationType)) {
                        String cluster = plugins.get(i).getCluster();
                        addNbm(archive, names, base, cluster, file);
                        clusters.add(cluster);
                    } else {
                        addJar(archive, names, join(base, directory), file);
                    }
                }
                if ("netbeans".equals(applicationType)) {
                    registerClusters(archive, join(base, "etc/" + appName + ".clusters"), clusters);
                }
                archive.write(temporary, format, timestamp);
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void addJar(Archive archive, Set<String> names, String directory, Path file) throws IOException {
        try (ZipFile ignored = ZipFile.builder().setPath(file).get();
                InputStream input = Files.newInputStream(file)) {
            addFile(archive, names, join(directory, file.getFileName().toString()), input, 0644);
        }
    }

    private void addNbm(Archive archive, Set<String> names, String base, String cluster, Path file) throws IOException {
        int count = 0;
        try (ZipFile zip = ZipFile.builder().setPath(file).get()) {
            Enumeration<ZipArchiveEntry> entries = zip.getEntries();
            while (entries.hasMoreElements()) {
                ZipArchiveEntry entry = entries.nextElement();
                String name = Archive.name(entry.getName());
                if (!name.startsWith("netbeans/") || entry.isDirectory()) {
                    continue;
                }
                if (entry.isUnixSymlink()
                        || (entry.getUnixMode() & 0170000) != 0 && (entry.getUnixMode() & 0170000) != 0100000) {
                    throw new IllegalArgumentException("Unsupported NBM entry type: " + file + "!" + name);
                }
                if (!zip.canReadEntryData(entry) || name.endsWith(".external") || name.endsWith(".pack.gz")) {
                    throw new IllegalArgumentException("Unsupported offline NBM payload: " + file + "!" + name);
                }
                String target = join(join(base, cluster), name.substring("netbeans/".length()));
                int mode = entry.getUnixMode() == 0 ? 0644 : entry.getUnixMode() & 0777;
                try (InputStream input = zip.getInputStream(entry)) {
                    addFile(archive, names, target, input, mode);
                }
                count++;
            }
        }
        if (count == 0) {
            throw new IllegalArgumentException("No netbeans/ payload in NBM: " + file);
        }
    }

    private void addFile(Archive archive, Set<String> names, String name, InputStream input, int mode)
            throws IOException {
        name = Archive.name(name);
        if (!names.add(name.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Conflicting archive entry: " + name);
        }
        archive.add(new Archive.Entry(name, EntryType.FILE, mode, archive.store(input), null));
    }

    private void registerClusters(Archive archive, String name, Set<String> clusters) throws IOException {
        Archive.Entry entry = archive.entries.get(name);
        if (entry == null || entry.type != EntryType.FILE) {
            throw new IllegalArgumentException("Missing regular NetBeans cluster configuration: " + name);
        }
        String content = StandardCharsets.UTF_8
                .newDecoder()
                .decode(ByteBuffer.wrap(Files.readAllBytes(entry.content)))
                .toString();
        Set<String> existing = new HashSet<>();
        for (String line : content.split("\\r?\\n")) {
            existing.add(line.trim());
        }
        String newline = content.contains("\r\n") ? "\r\n" : "\n";
        StringBuilder result = new StringBuilder(content);
        for (String cluster : clusters) {
            if (existing.add(cluster)) {
                if (result.length() > 0 && result.charAt(result.length() - 1) != '\n') {
                    result.append(newline);
                }
                result.append(cluster).append(newline);
            }
        }
        Path replacement =
                archive.store(new ByteArrayInputStream(result.toString().getBytes(StandardCharsets.UTF_8)));
        archive.entries.put(name, new Archive.Entry(name, EntryType.FILE, entry.mode, replacement, null));
    }

    private Path resolve(Path base, Path path) {
        return (path.isAbsolute() ? path : base.resolve(path)).toAbsolutePath().normalize();
    }

    private Path regularInput(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Not a regular input file: " + file);
        }
        return file.toRealPath();
    }

    private Path resolveDestination(Path output) throws IOException {
        if (Files.exists(output) && !Files.isRegularFile(output)) {
            throw new IllegalArgumentException("Output is not a regular file: " + output);
        }
        Path existing = output;
        while (!Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (!existing.equals(output) && !Files.isDirectory(existing)) {
            throw new IllegalArgumentException("Output ancestor is not a directory: " + existing);
        }
        return existing.toRealPath().resolve(existing.relativize(output));
    }

    private void rejectOutputInput(Path output, Path input) throws IOException {
        if (output.equals(input) || (Files.exists(output) && Files.isSameFile(output, input))) {
            throw new IllegalArgumentException("Output must be distinct from all inputs: " + output);
        }
    }

    private String format(Path output) {
        String name = output.getFileName().toString();
        if (name.endsWith(".zip")) {
            return "zip";
        }
        if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
            return "tar.gz";
        }
        throw new IllegalArgumentException("outputFile must end in .zip, .tar.gz or .tgz: " + output);
    }

    private String join(String parent, String child) {
        return parent.isEmpty() ? child : child.isEmpty() ? parent : parent + "/" + child;
    }
}
