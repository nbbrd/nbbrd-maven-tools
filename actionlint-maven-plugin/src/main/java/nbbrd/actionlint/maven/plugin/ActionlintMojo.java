package nbbrd.actionlint.maven.plugin;

import internal.actionlint.HttpProxy;
import internal.actionlint.Installer;
import internal.actionlint.Platform;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.settings.Proxy;
import org.apache.maven.settings.Settings;
import org.jspecify.annotations.Nullable;

/** Shared actionlint configuration and executable resolution. */
public abstract class ActionlintMojo extends AbstractMojo {

    static final String WORKFLOWS = ".github/workflows";

    /** Default actionlint version; its checksums must be pinned in the plugin resources. */
    static final String DEFAULT_VERSION = "1.7.12";

    /** actionlint version to download. */
    @Parameter(property = "actionlint.version", defaultValue = DEFAULT_VERSION)
    String version;

    /** Local actionlint executable; disables downloading when set. */
    @Parameter(property = "actionlint.executable")
    File executable;

    /** Base URL of actionlint releases; the version tag and archive name are appended. */
    @Parameter(property = "actionlint.baseUrl", defaultValue = "https://github.com/rhysd/actionlint/releases/download")
    String baseUrl;

    /** Directory where downloaded archives are cached; archives are verified on each use. */
    @Parameter(property = "actionlint.cacheDirectory", defaultValue = "${settings.localRepository}/.cache/actionlint")
    File cacheDirectory;

    /** Directory where the executable is extracted from the cached archive; the cache directory without project. */
    @Parameter(defaultValue = "${project.build.directory}/actionlint", readonly = true, required = true)
    File installDirectory;

    /** Base directory for workflow discovery and relative paths; the current directory without project. */
    @Parameter(defaultValue = "${project.basedir}", readonly = true)
    File projectDirectory;

    @Parameter(defaultValue = "${session.executionRootDirectory}", readonly = true)
    File executionRootDirectory;

    /** Files to lint; defaults to YAML files in .github/workflows. */
    @Parameter
    List<File> files;

    /** actionlint configuration file. */
    @Parameter(property = "actionlint.configFile")
    File configFile;

    /** Regular expressions of error messages to ignore. */
    @Parameter
    List<String> ignores;

    /** shellcheck executable for run scripts; actionlint uses the one on PATH by default. */
    @Parameter(property = "actionlint.shellcheck")
    String shellcheck;

    /** pyflakes executable for Python scripts; actionlint uses the one on PATH by default. */
    @Parameter(property = "actionlint.pyflakes")
    String pyflakes;

    @Parameter(defaultValue = "${settings}", readonly = true)
    Settings settings;

    @Parameter(defaultValue = "${settings.offline}", readonly = true)
    boolean offline;

    List<String> selectFiles() throws IOException {
        List<String> result = new ArrayList<>();
        if (files != null && !files.isEmpty()) {
            for (File file : files) {
                result.add(file.getPath());
            }
            return result;
        }
        Path directory = projectDirectory.toPath().resolve(WORKFLOWS);
        if (!Files.isDirectory(directory)) {
            return result;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.{yml,yaml}")) {
            for (Path file : stream) {
                if (Files.isRegularFile(file)) {
                    result.add(WORKFLOWS + "/" + file.getFileName());
                }
            }
        }
        result.sort(Comparator.naturalOrder());
        return result;
    }

    protected void initializeProjectPaths() {
        if (projectDirectory == null) {
            // standalone execution, without pom.xml: project paths are unresolved
            projectDirectory = executionRootDirectory;
            installDirectory = cacheDirectory;
        }
    }

    protected Path resolveExecutable() throws IOException {
        if (executable != null) {
            return executable.toPath();
        }
        if (version == null || !version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) {
            throw new IllegalArgumentException("Invalid actionlint version, expected x.y.z: " + version);
        }
        return Installer.builder()
                .version(version)
                .baseUrl(baseUrl)
                .cacheDirectory(cacheDirectory.toPath())
                .installDirectory(installDirectory.toPath())
                .platform(Platform.current())
                .offline(offline)
                .proxy(selectProxy())
                .onInfo(getLog()::info)
                .onWarn(getLog()::warn)
                .build()
                .install();
    }

    @Nullable HttpProxy selectProxy() {
        if (settings == null) {
            return null;
        }
        String scheme = URI.create(baseUrl).getScheme();
        Proxy result = null;
        for (Proxy candidate : settings.getProxies()) {
            if (!candidate.isActive()) {
                continue;
            }
            if (candidate.getProtocol().equalsIgnoreCase(scheme)) {
                result = candidate;
                break;
            }
            if (result == null && "http".equalsIgnoreCase(candidate.getProtocol())) {
                result = candidate;
            }
        }
        if (result == null) {
            return null;
        }
        if (result.getUsername() != null && !result.getUsername().isEmpty()) {
            getLog().warn("Proxy authentication is not supported; connecting to proxy '" + result.getId()
                    + "' without credentials");
        }
        HttpProxy.Builder builder = HttpProxy.builder().host(result.getHost()).port(result.getPort());
        if (result.getNonProxyHosts() != null) {
            for (String host : result.getNonProxyHosts().split("[|,]")) {
                if (!host.trim().isEmpty()) {
                    builder.nonProxyHost(host.trim());
                }
            }
        }
        return builder.build();
    }
}
