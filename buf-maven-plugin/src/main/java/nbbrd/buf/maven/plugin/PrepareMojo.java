package nbbrd.buf.maven.plugin;

import java.io.IOException;
import java.nio.file.Path;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/** Resolve the buf executable and expose its absolute path as a Maven project property. */
@Mojo(name = "prepare", defaultPhase = LifecyclePhase.INITIALIZE, threadSafe = true)
public final class PrepareMojo extends AbstractBufMojo {

    static final String RESOLVED_EXECUTABLE_PROPERTY = "buf.resolvedExecutable";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    @Override
    public void execute() throws MojoExecutionException {
        if (skip) {
            getLog().info("buf preparation has been skipped.");
            return;
        }
        initializePaths();
        try {
            Path resolvedExecutable = getExecutable();
            if (!resolvedExecutable.isAbsolute()) {
                resolvedExecutable = projectDirectory.toPath().resolve(resolvedExecutable);
            }
            resolvedExecutable = resolvedExecutable.toAbsolutePath().normalize();
            project.getProperties().setProperty(RESOLVED_EXECUTABLE_PROPERTY, resolvedExecutable.toString());
            getLog().info("Prepared buf executable: " + resolvedExecutable);
        } catch (IllegalArgumentException ex) {
            throw new MojoExecutionException("Cannot prepare buf executable: " + ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot prepare buf executable: " + ex.getMessage(), ex);
        }
    }
}
