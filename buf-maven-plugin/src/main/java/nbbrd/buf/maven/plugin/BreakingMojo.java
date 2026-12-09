package nbbrd.buf.maven.plugin;

import internal.buf.Buf;
import internal.buf.Problem;
import java.io.File;
import java.io.IOException;
import java.util.List;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Check protobuf files for breaking changes against a user-specified baseline. */
@Mojo(name = "breaking", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true, requiresProject = false)
public final class BreakingMojo extends AbstractBufMojo {

    /** Buf source, module, image, or Git reference to check against. */
    @Parameter(property = "buf.against")
    String against;

    /** Optional buf.yaml configuration for the baseline input. */
    @Parameter(property = "buf.againstConfig")
    File againstConfig;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("buf breaking has been skipped.");
            return;
        }
        initializePaths();
        if (!input.exists()) {
            throw new MojoFailureException("No protobuf input found in " + input);
        }
        if (against == null || against.trim().isEmpty()) {
            throw new MojoFailureException("Missing buf breaking baseline: configure buf.against");
        }
        try {
            getLog().info("Checking " + toInput() + " for breaking changes against " + against + " with buf");
            Buf buf = Buf.builder()
                    .executable(getExecutable())
                    .workingDirectory(projectDirectory.toPath())
                    .input(toInput())
                    .configFile(configFile != null ? configFile.toPath() : null)
                    .build();
            List<Problem> problems = buf.breaking(against, againstConfig != null ? againstConfig.toPath() : null);
            report(problems, "breaking change(s)", "breaking changes");
        } catch (IllegalArgumentException ex) {
            throw new MojoFailureException(ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot run buf breaking: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MojoExecutionException("buf breaking has been interrupted", ex);
        }
    }
}
