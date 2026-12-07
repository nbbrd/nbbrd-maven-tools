package nbbrd.buf.maven.plugin;

import com.google.protobuf.DescriptorProtos.FileDescriptorSet;
import internal.buf.Buf;
import internal.buf.Problem;
import internal.buf.RuleRunner;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.Collectors;
import nbbrd.buf.spi.LintRule;
import nbbrd.buf.spi.LintRuleLoader;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Lint protobuf files with buf and custom Java rules. */
@Mojo(name = "lint", defaultPhase = LifecyclePhase.VALIDATE, threadSafe = true, requiresProject = false)
public final class LintMojo extends AbstractBufMojo {

    /** IDs of custom rules to disable. */
    @Parameter(property = "buf.disabledRules")
    List<String> disabledRules;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("buf has been skipped.");
            return;
        }
        initializePaths();
        if (!input.exists()) {
            getLog().info("No protobuf input found in " + input);
            return;
        }
        try {
            List<LintRule> rules = loadRules();
            getLog().info("Linting " + toInput() + " with buf and " + rules.size() + " custom rule(s)");
            Buf buf = Buf.builder()
                    .executable(getExecutable())
                    .workingDirectory(projectDirectory.toPath())
                    .input(toInput())
                    .configFile(configFile != null ? configFile.toPath() : null)
                    .build();
            List<Problem> problems = new ArrayList<>(buf.lint());
            if (!rules.isEmpty()) {
                if (problems.stream().anyMatch(problem -> Buf.COMPILE_RULE.equals(problem.getRule()))) {
                    getLog().warn("Custom rules have been skipped because of compilation errors");
                } else {
                    problems.addAll(checkRules(buf, rules));
                }
            }
            report(problems);
        } catch (IllegalArgumentException ex) {
            throw new MojoFailureException(ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new MojoExecutionException("Cannot run buf: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MojoExecutionException("buf has been interrupted", ex);
        }
    }

    private List<LintRule> loadRules() {
        ClassLoader classLoader = getClass().getClassLoader();
        List<LintRule> result = LintRuleLoader.builder()
                .backend(type -> ServiceLoader.load(type, classLoader), loader -> loader)
                .build()
                .get();
        return disabledRules != null ? filterRules(result, disabledRules) : result;
    }

    List<LintRule> filterRules(List<LintRule> rules, List<String> disabled) {
        Set<String> ids = rules.stream().map(LintRule::getLintRuleId).collect(Collectors.toSet());
        for (String id : disabled) {
            if (!ids.contains(id)) {
                getLog().warn("Unknown custom rule cannot be disabled: " + id);
            }
        }
        return rules.stream()
                .filter(rule -> !disabled.contains(rule.getLintRuleId()))
                .collect(Collectors.toList());
    }

    private List<Problem> checkRules(Buf buf, List<LintRule> rules) throws IOException, InterruptedException {
        Path image = workDirectory.toPath().resolve("image.binpb");
        Files.createDirectories(image.getParent());
        buf.build(image);
        Map<String, String> files = buf.listFiles();
        FileDescriptorSet descriptors;
        try (InputStream stream = Files.newInputStream(image)) {
            descriptors = FileDescriptorSet.parseFrom(stream);
        }
        return RuleRunner.builder().rules(rules).build().check(descriptors, files);
    }

    private void report(List<Problem> problems) throws MojoFailureException {
        report(problems, "problem(s)", "problems");
    }
}
