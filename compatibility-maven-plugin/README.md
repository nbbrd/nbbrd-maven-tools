[← NBBRD Maven tools](../README.md)

# compatibility-maven-plugin

Compatibility is a Maven plugin that checks the compatibility between projects.

Its main use case is when a library/application has extensions/plugins developed outside the main repository, the
developers need to ensure that everything stays compatible. A minor modification on one side may trigger a major problem
on the other side.

The main purpose of this plugin is to automate the compatibility check as much as possible to catch problems as early as possible.

## Setup

Add the plugin to your `pom.xml`
(see [choosing a version](../README.md#choosing-a-version) for `nbbrd-maven-tools.version`):

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>compatibility-maven-plugin</artifactId>
    <version>${nbbrd-maven-tools.version}</version>
</plugin>
```

## Goals

| Goal                                    | Description                                                                                            |
|-----------------------------------------|--------------------------------------------------------------------------------------------------------|
| [`check-downstream`](#check-downstream) | Checks that downstream projects (targets) are still compatible with the current project (source).      |
| [`check-upstream`](#check-upstream)     | Checks that the current project (target) is still compatible with its upstream dependencies (sources). |
| [`split-job`](#split-job)               | Splits a job file into individual job files for parallel execution.                                    |
| [`merge-reports`](#merge-reports)       | Merges multiple compatibility reports into a single report.                                            |

## Usage

Dependency graph of the examples used in this document:
```mermaid
%%{init: {"flowchart": {"htmlLabels": false}} }%%
graph BT
    S1["`**jdplus-main** 
    _application_`"]
    S2["`**sdmx-dl**
    _library_`"]
    T1["`**jdplus-sdmx**
    _plugin_`"]
    T2["`**jdplus-nowcasting**
    _plugin_`"]
    T1 --> S1 & S2
    T2 --> S1
```

### check-downstream

```mermaid
%%{init: {"flowchart": {"htmlLabels": false}} }%%
graph TD
    subgraph SOURCES["`source`"]
        S1["`jdplus-main`"]
    end
    subgraph TARGETS["`targets`"]
        T1["`jdplus-sdmx`"]
        T2["`jdplus-nowcasting`"]
    end
    SOURCES -. check-downstream .-> TARGETS
```

With a pom file:

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>compatibility-maven-plugin</artifactId>
    <executions>
        <execution>
            <phase>validate</phase>
            <goals>
                <goal>check-downstream</goal>
            </goals>
            <configuration>
                <source>https://github.com/jdemetra/jdplus-main</source>
                <sourceBinding>eu.europa.ec.joinup.sat:jdplus*</sourceBinding>
                <sourceRef>v3.4.0</sourceRef>
                <targets>https://github.com/nbbrd/jdplus-sdmx,https://github.com/jdemetra/jdplus-nowcasting</targets>
                <targetRefs>v</targetRefs>
                <targetLimits>1</targetLimits>
                <logErrors>true</logErrors>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Without a pom file (standalone mode):

```bash
mvn com.github.nbbrd.nbbrd-maven-tools:compatibility-maven-plugin:check-downstream \
  -D "compatibility.source=https://github.com/jdemetra/jdplus-main" \
  -D "compatibility.sourceBinding=eu.europa.ec.joinup.sat:jdplus*" \
  -D "compatibility.sourceRef=v3.4.0" \
  -D "compatibility.targets=https://github.com/nbbrd/jdplus-sdmx,https://github.com/jdemetra/jdplus-nowcasting" \
  -D "compatibility.targetRefs=v" \
  -D "compatibility.targetLimits=1" \
  -D "compatibility.logErrors=true"
```

For `targetRefs`, `targetFroms`, `targetTos`, and `targetLimits`, provide either one value
for every target or one value per target, in the same order as `targets`. Reference filters
match substrings, so `v` matches any tag containing `v`, not just tags starting with it.
Limits select the most recent matching tags by Git creator date, not by version number.

### check-upstream

```mermaid
%%{init: {"flowchart": {"htmlLabels": false}} }%%
graph BT
    subgraph SOURCES["`sources`"]
        S1["`jdplus-main`"]
        S2["`sdmx-dl`"]
    end
    subgraph TARGETS["`target`"]
        T1["`jdplus-sdmx`"]
    end
    TARGETS -. check-upstream .-> SOURCES
```
With a pom file:

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>compatibility-maven-plugin</artifactId>
    <executions>
        <execution>
            <phase>validate</phase>
            <goals>
                <goal>check-upstream</goal>
            </goals>
            <configuration>
                <sources>https://github.com/jdemetra/jdplus-main,https://github.com/nbbrd/sdmx-dl</sources>
                <sourceBindings>eu.europa.ec.joinup.sat,com.github.nbbrd.sdmx-dl</sourceBindings>
                <sourceLimits>1</sourceLimits>
                <target>https://github.com/nbbrd/jdplus-sdmx</target>
                <targetRef>v3.3.0</targetRef>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Without a pom file (standalone mode):

```bash
mvn com.github.nbbrd.nbbrd-maven-tools:compatibility-maven-plugin:check-upstream \
  -D "compatibility.sources=https://github.com/jdemetra/jdplus-main,https://github.com/nbbrd/sdmx-dl" \
  -D "compatibility.sourceBindings=eu.europa.ec.joinup.sat,com.github.nbbrd.sdmx-dl" \
  -D "compatibility.sourceLimits=1" \
  -D "compatibility.target=https://github.com/nbbrd/jdplus-sdmx" \
  -D "compatibility.targetRef=v3.3.0"
```

For `sourceBindings`, `sourceVersionings`, `sourceRefs`, `sourceFroms`, `sourceTos`, and
`sourceLimits`, provide either one value for every source or one value per source, in the
same order as `sources`. Reference filters and limits have the same behavior as above.

### split-job

Without a pom file (standalone mode):

```bash
mvn com.github.nbbrd.nbbrd-maven-tools:compatibility-maven-plugin:split-job \
  -D "compatibility.jobFile=job.json" \
  -D "compatibility.workingDir=./jobs"
```

### merge-reports

Without a pom file (standalone mode):

```bash
mvn com.github.nbbrd.nbbrd-maven-tools:compatibility-maven-plugin:merge-reports \
  -D "compatibility.reports=r1.json,r2.json" \
  -D "compatibility.reportFile=merged.md"
```

## Troubleshooting

**Unknown error at runtime**:  
Run the plugin with the `-X` option to enable debug mode.

**Filename too long exception**:  
Run the plugin with the `compatibility.workingDir` parameter set to a shorter path.
