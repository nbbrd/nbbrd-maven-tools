package nbbrd.actionlint.maven.plugin;

import internal.actionlint.Actionlint;
import internal.actionlint.Problem;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Lint GitHub Actions workflow files with actionlint. */
@Mojo(name = "lint", defaultPhase = LifecyclePhase.VALIDATE, threadSafe = true, requiresProject = false)
public final class LintMojo extends ActionlintMojo {

    /** Fail the build when problems are found. */
    @Parameter(property = "actionlint.failOnError", defaultValue = "true")
    boolean failOnError;

    /** Print GitHub Actions workflow commands so that problems are annotated on pull requests. */
    @Parameter(property = "actionlint.githubAnnotations", defaultValue = "${env.GITHUB_ACTIONS}")
    boolean githubAnnotations;

    @Parameter(defaultValue = "${env.GITHUB_WORKSPACE}", readonly = true)
    File githubWorkspace;

    /** Skip linting. */
    @Parameter(property = "actionlint.skip", defaultValue = "false")
    boolean skip;

    /** Lint only in the top-level project of a multi-module build; other modules are skipped. */
    @Parameter(property = "actionlint.runOnlyAtRoot", defaultValue = "true")
    boolean runOnlyAtRoot;

    @Parameter(defaultValue = "${session.topLevelProject.basedir}", readonly = true)
    File topLevelDirectory;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("actionlint has been skipped.");
            return;
        }
        if (runOnlyAtRoot && !isTopLevelProject()) {
            getLog().debug("actionlint runs only in the top-level project");
            return;
        }
        initializeProjectPaths();
        try {
            List<String> targets = selectFiles();
            if (targets.isEmpty()) {
                getLog().info("No workflow files found in "
                        + projectDirectory.toPath().resolve(WORKFLOWS));
                return;
            }
            getLog().info("Linting " + targets.size() + " workflow file(s) with actionlint");
            List<Problem> problems = Actionlint.builder()
                    .executable(resolveExecutable())
                    .workingDirectory(projectDirectory.toPath())
                    .files(targets)
                    .ignores(ignores != null ? ignores : Collections.emptyList())
                    .configFile(configFile != null ? configFile.toPath() : null)
                    .shellcheck(shellcheck)
                    .pyflakes(pyflakes)
                    .build()
                    .run();
            report(problems);
        } catch (IllegalArgumentException ex) {
            throw new MojoFailureException(ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot run actionlint: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MojoExecutionException("actionlint has been interrupted", ex);
        }
    }

    private boolean isTopLevelProject() {
        return topLevelDirectory == null
                || projectDirectory == null
                || topLevelDirectory
                        .toPath()
                        .toAbsolutePath()
                        .normalize()
                        .equals(projectDirectory.toPath().toAbsolutePath().normalize());
    }

    private void report(List<Problem> problems) throws MojoFailureException {
        if (problems.isEmpty()) {
            getLog().info("actionlint found no problems");
            return;
        }
        for (Problem problem : problems) {
            if (failOnError) {
                getLog().error(problem.toString());
            } else {
                getLog().warn(problem.toString());
            }
            if (githubAnnotations) {
                // workflow commands must start the line, so the Maven log prefix cannot be used
                System.out.println(toWorkflowCommand(failOnError ? "error" : "warning", problem));
            }
        }
        String summary = "actionlint found " + problems.size() + " problem(s)";
        if (failOnError) {
            throw new MojoFailureException(summary);
        }
        getLog().warn(summary);
    }

    String toWorkflowCommand(String level, Problem problem) {
        Path file = projectDirectory.toPath().resolve(problem.getFile()).normalize();
        if (githubWorkspace != null) {
            Path workspace = githubWorkspace.toPath().normalize();
            if (file.startsWith(workspace)) {
                file = workspace.relativize(file);
            }
        }
        return "::" + level
                + " file=" + escapeProperty(file.toString().replace('\\', '/'))
                + ",line=" + problem.getLine()
                + ",col=" + problem.getColumn()
                + ",title=" + escapeProperty("actionlint [" + problem.getKind() + "]")
                + "::" + escapeData(problem.getMessage());
    }

    private static String escapeData(String text) {
        return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A");
    }

    private static String escapeProperty(String text) {
        return escapeData(text).replace(":", "%3A").replace(",", "%2C");
    }
}
