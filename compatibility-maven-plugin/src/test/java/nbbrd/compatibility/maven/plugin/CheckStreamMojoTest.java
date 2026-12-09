package nbbrd.compatibility.maven.plugin;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import nbbrd.compatibility.Filter;
import nbbrd.compatibility.Source;
import nbbrd.compatibility.Target;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;

class CheckStreamMojoTest {

    @Test
    void downstreamAcceptsSharedAndPerTargetValues() throws MojoExecutionException {
        CheckDownstreamMojo mojo = downstream();
        mojo.setTargetRefs(singletonList("v"));
        mojo.setTargetFroms(singletonList("2020"));
        mojo.setTargetTos(asList("2022", "2023", "2024"));
        mojo.setTargetLimits(singletonList(1));

        List<Target> targets = mojo.toTargets();
        assertThat(targets)
                .extracting(Target::getFilter)
                .containsExactly(
                        filter("v", "2020-01-01", "2022-01-01", 1),
                        filter("v", "2020-01-01", "2023-01-01", 1),
                        filter("v", "2020-01-01", "2024-01-01", 1));
    }

    @Test
    void upstreamAcceptsSharedAndPerSourceValues() throws MojoExecutionException {
        CheckUpstreamMojo mojo = upstream();
        mojo.setSourceBindings(singletonList("group:artifact"));
        mojo.setSourceVersionings(singletonList("semver"));
        mojo.setSourceRefs(asList("v1", "v2", "v3"));
        mojo.setSourceFroms(singletonList("2020"));
        mojo.setSourceTos(singletonList("2024"));
        mojo.setSourceLimits(singletonList(1));

        List<Source> sources = mojo.toSources();
        assertThat(sources)
                .extracting(Source::getBinding)
                .containsExactly("group:artifact", "group:artifact", "group:artifact");
        assertThat(sources).extracting(Source::getVersioning).containsExactly("semver", "semver", "semver");
        assertThat(sources)
                .extracting(Source::getFilter)
                .containsExactly(
                        filter("v1", "2020-01-01", "2024-01-01", 1),
                        filter("v2", "2020-01-01", "2024-01-01", 1),
                        filter("v3", "2020-01-01", "2024-01-01", 1));
    }

    @Test
    void rejectsOtherListSizesAndPreservesDefaults() throws MojoExecutionException {
        CheckDownstreamMojo downstream = downstream();
        assertThat(downstream.toTargets())
                .extracting(Target::getFilter)
                .containsExactly(Filter.DEFAULT, Filter.DEFAULT, Filter.DEFAULT);
        downstream.setTargetRefs(asList("v1", "v2"));
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(downstream::toTargets)
                .withMessage("targetRefs must have 1 or 3 elements");

        CheckUpstreamMojo upstream = upstream();
        assertThat(upstream.toSources())
                .extracting(Source::getFilter)
                .containsExactly(Filter.DEFAULT, Filter.DEFAULT, Filter.DEFAULT);
        assertThat(upstream.toSources()).extracting(Source::getBinding).containsExactly("first", "second", "third");
        upstream.setSourceRefs(asList("v1", "v2"));
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(upstream::toSources)
                .withMessage("sourceRefs must have 1 or 3 elements");
        upstream.setSourceRefs(emptyList());
        upstream.setSourceBindings(asList("first", "second"));
        assertThatExceptionOfType(MojoExecutionException.class)
                .isThrownBy(upstream::toSources)
                .withMessage("sourceBindings must have 1 or 3 elements");
        upstream.setSourceBindings(emptyList());
        assertThatExceptionOfType(MojoExecutionException.class).isThrownBy(upstream::toSources);
    }

    private static CheckDownstreamMojo downstream() {
        CheckDownstreamMojo result = new CheckDownstreamMojo();
        result.setTargets(asList(
                URI.create("https://example.com/1"),
                URI.create("https://example.com/2"),
                URI.create("https://example.com/3")));
        result.setTargetRefs(emptyList());
        result.setTargetFroms(emptyList());
        result.setTargetTos(emptyList());
        result.setTargetLimits(emptyList());
        return result;
    }

    private static CheckUpstreamMojo upstream() {
        CheckUpstreamMojo result = new CheckUpstreamMojo();
        result.setSources(asList(
                URI.create("https://example.com/1"),
                URI.create("https://example.com/2"),
                URI.create("https://example.com/3")));
        result.setSourceBindings(asList("first", "second", "third"));
        result.setSourceVersionings(emptyList());
        result.setSourceRefs(emptyList());
        result.setSourceFroms(emptyList());
        result.setSourceTos(emptyList());
        result.setSourceLimits(emptyList());
        return result;
    }

    private static Filter filter(String ref, String from, String to, int limit) {
        return Filter.builder()
                .ref(ref)
                .from(LocalDate.parse(from))
                .to(LocalDate.parse(to))
                .limit(limit)
                .build();
    }
}
