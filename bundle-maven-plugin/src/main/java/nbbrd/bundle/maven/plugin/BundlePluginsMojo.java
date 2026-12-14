package nbbrd.bundle.maven.plugin;

import internal.bundle.PluginBundler;
import java.io.File;
import java.io.IOException;
import java.util.List;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Preinstall local plugins in an application distribution. */
@Mojo(name = "bundle-plugins", defaultPhase = LifecyclePhase.PACKAGE, threadSafe = true)
public final class BundlePluginsMojo extends AbstractMojo {

    /** Original application archive. */
    @Parameter(property = "bundle.inputFile", required = true)
    File inputFile;

    /** Output archive, distinct from all inputs. */
    @Parameter(property = "bundle.outputFile", required = true)
    File outputFile;

    /** Application root within the archive; dot denotes the archive root. */
    @Parameter(property = "bundle.applicationRoot", defaultValue = ".")
    String applicationRoot;

    /** Application layout: netbeans or appassembler. */
    @Parameter(property = "bundle.applicationType", required = true)
    String applicationType;

    /** NetBeans configuration basename. */
    @Parameter(property = "bundle.appName", defaultValue = "${project.artifactId}")
    String appName;

    /** Appassembler endorsedDir, relative to the application root. */
    @Parameter(property = "bundle.endorsedDir")
    String endorsedDir;

    /** Local NBM files with clusters, or local JAR files. */
    @Parameter(required = true)
    List<Plugin> plugins;

    /** Base directory for relative paths. */
    @Parameter(defaultValue = "${project.basedir}", readonly = true, required = true)
    File projectDirectory;

    /** Reproducible timestamp, ISO-8601 or seconds since the Unix epoch. */
    @Parameter(property = "bundle.outputTimestamp", defaultValue = "${project.build.outputTimestamp}", required = true)
    String outputTimestamp;

    /** Skip bundling. Required Maven parameters must still be configured. */
    @Parameter(property = "bundle.skip", defaultValue = "false")
    boolean skip;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Plugin bundling has been skipped.");
            return;
        }
        try {
            if (inputFile == null || outputFile == null || projectDirectory == null) {
                throw new IllegalArgumentException("inputFile, outputFile and projectDirectory are required");
            }
            if (outputTimestamp == null || outputTimestamp.trim().isEmpty()) {
                throw new IllegalArgumentException("outputTimestamp is required for reproducible bundles");
            }
            PluginBundler.bundle(
                    projectDirectory.toPath(),
                    inputFile.toPath(),
                    outputFile.toPath(),
                    applicationRoot,
                    applicationType,
                    appName,
                    endorsedDir,
                    plugins,
                    BundleJdkMojo.parseTimestamp(outputTimestamp));
            getLog().info("Bundled plugins: " + outputFile);
        } catch (IllegalArgumentException ex) {
            throw new MojoFailureException(ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot bundle plugins: " + ex.getMessage(), ex);
        }
    }
}
