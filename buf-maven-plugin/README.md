[← NBBRD Maven tools](../README.md)

# Buf Maven Plugin

Lint protobuf files with [buf](https://buf.build/docs/lint/) and custom Java rules,
and check for breaking changes against a baseline.

The plugin resolves the buf executable for the build machine's platform from
Maven Central (`build.buf:buf:exe:<platform>:<version>`), like any other Maven
artifact: repository mirrors, proxies, checksums and the local repository apply.
No global installation is needed.

| Goal | Default phase | Purpose |
| --- | --- | --- |
| [`lint`](#quick-start) | `validate` | Lint protobuf files with buf and [custom rules](#custom-rules). |
| [`breaking`](#breaking-change-checks) | `verify` | Detect breaking changes against a baseline. |
| [`diagnose`](#diagnosing-buf-configuration) | none | Report the resolved buf setup without linting. |
| [`explain-ignores`](#explaining-lint-exemptions) | none | List declared lint exemptions and their justification. |
| [`prepare`](#preparing-buf-for-spotless) | `initialize` | Expose the buf executable to other plugins, such as Spotless. |

## Quick start

Add the plugin to `<build><plugins>` of the project containing `src/main/proto`
(see [choosing a version](../README.md#choosing-a-version) for `nbbrd-maven-tools.version`):

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>buf-maven-plugin</artifactId>
    <version>${nbbrd-maven-tools.version}</version>
    <executions>
        <execution>
            <goals>
                <goal>lint</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

Run:

```shell
mvn validate
```

Problems are logged as `file:line:column: message [rule]` and fail the build:

```text
[ERROR] src\main\proto\demo\v1\greeter.proto:6:10: Field name "userName" should be lower_snake_case, such as "user_name". [FIELD_LOWER_SNAKE_CASE]
[ERROR] Failed to execute goal ...:lint (default) on project demo: buf found 1 problem(s)
```

The goal binds to `validate` by default and is skipped when the input does not
exist.

### Diagnosing Buf configuration

Run the on-demand `diagnose` goal to report the resolved Buf executable and
version, selected input, effective `buf.yaml` source, discovered Java custom
rules, and configured disabled rule IDs:

```shell
mvn buf:diagnose
```

The goal does not run lint or write to the project. If `configFile` is unset,
it reports the `buf.yaml` discovered from the input directory and its parents,
or that Buf defaults apply when no file is found.

### Explaining lint exemptions

Run `mvn buf:explain-ignores` to report declared `except`, `ignore`, and
`ignore_only` entries and inline `// buf:lint:ignore` directives. The report
shows their locations, applicable module configuration, Buf rule descriptions,
and adjacent comments where present. It reports disabled Java custom rules
separately. Buf comment ignores default to enabled in v2 and disabled in v1;
Java custom rules always honor leading ignore comments.

The goal reports declarations, not actual suppressed violations. It does not
run lint or modify project files. External policy exemptions are not expanded.

### Preparing Buf for Spotless

The `prepare` goal resolves the Buf executable and sets the Maven project
property `buf.resolvedExecutable` to its absolute path. It honors `buf.version`
and `buf.executable` and does not require protobuf inputs. Bind it to
`initialize` so the property is available to later build goals:

Set `buf.version` so Spotless validates the same Buf version as the plugin:

```xml
<properties>
    <buf.version>1.75.0</buf.version>
</properties>
```

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>buf-maven-plugin</artifactId>
    <version>${nbbrd-maven-tools.version}</version>
    <executions>
        <execution>
            <phase>initialize</phase>
            <goals>
                <goal>prepare</goal>
            </goals>
        </execution>
    </executions>
</plugin>
<plugin>
    <groupId>com.diffplug.spotless</groupId>
    <artifactId>spotless-maven-plugin</artifactId>
    <configuration>
        <protobuf>
            <buf>
                <version>${buf.version}</version>
                <pathToExe>${buf.resolvedExecutable}</pathToExe>
            </buf>
        </protobuf>
    </configuration>
</plugin>
```

Define `buf.version` in the project (or on the command line) so that both
plugins use the same Buf version; otherwise Spotless uses its own default.

For direct goal invocations, run preparation before Spotless in the same Maven
session, for example `mvn buf:prepare spotless:apply`. A clean multi-module
build can use `mvn -T 2 clean buf:prepare spotless:apply`. Do not run these
goals in separate Maven processes: project properties set by a goal are not
persistent across sessions.

### Breaking-change checks

The separate `breaking` goal checks the configured input against a required
baseline. It runs in the `verify` phase by default and can also be added to a
specific execution:

```xml
<execution>
    <goals>
        <goal>breaking</goal>
    </goals>
    <configuration>
        <against>src/against</against>
        <againstConfig>src/against/buf.yaml</againstConfig>
    </configuration>
</execution>
```

`against` is passed to `buf breaking --against`. It supports Buf's source,
module, and image inputs: local directories and files, Git references, Buf
module references, and the CLI input formats `binpb`, `dir`, `git`, `json`,
`mod`, `protofile`, `tar`, `txtpb`, `yaml`, and `zip`. Relative local paths are
resolved from the Maven project directory. `againstConfig` is optional and
provides a separate `buf.yaml` for the baseline; `configFile` configures the
current input. The goal shares `version`, `executable`, `input`, `failOnError`,
`githubAnnotations`, and `skip` with `lint`.

The goal fails if its input (by default `src/main/proto`) does not exist, so
removing all protobuf files cannot silently bypass the check. Configure the
goal only in modules with protobuf inputs, or explicitly skip it with
`buf.skip`. `against` must be set, and reported breaking changes fail the build
by default. Run the check directly with:

```shell
mvn buf:breaking -Dbuf.against=buf.build/acme/api
```

For a Gitflow project, run this from `develop` to compare against the local
`main` branch:

```shell
mvn buf:breaking "-Dbuf.against=.git#branch=main,subdir=src/main/proto"
```

Update the local `main` branch first, and adjust `subdir` to the protobuf
directory within the repository.

### Rules configuration

buf style and structural rules are organized in
[categories](https://buf.build/docs/lint/rules/) (`MINIMAL`, `BASIC`,
`STANDARD`, `COMMENTS`, `UNARY_RPC`) and configured in the `lint` section of a
[`buf.yaml`](https://buf.build/docs/configuration/v2/buf-yaml/) file. Without
configuration, buf applies its `STANDARD` rules.

```yaml
version: v2
modules:
  - path: src/main/proto
lint:
  use:              # categories and/or rules to enable
    - STANDARD
    - COMMENT_SERVICE
  except:           # categories and/or rules to disable
    - RPC_REQUEST_STANDARD_NAME
  ignore:           # files or directories to skip
    - src/main/proto/legacy
  ignore_only:      # files or directories to skip for some rules
    FIELD_LOWER_SNAKE_CASE:
      - src/main/proto/legacy.proto
```

A rule can also be suppressed on an element with a
`// buf:lint:ignore <RULE>` comment just before it, unless
`disallow_comment_ignores: true` is set.

buf looks up `buf.yaml` in the input directory and its parents; another file
can be set with `configFile`. The input must be a module of that file:

- a `buf.yaml` in the input directory needs no `modules` section;
- a `buf.yaml` elsewhere, or a `configFile`, must list the input in `modules`,
  with paths relative to its own directory (`buf.yaml`) or to the project
  directory (`configFile`).

Custom rules are not affected by this configuration, except for comment
ignores (see [custom rules](#custom-rules)).

### Multi-module projects

Each Maven module lints its own input and is skipped when it has none, so the
plugin can be declared once in the parent POM. Rules can be shared either with
a `buf.yaml` workspace at the root that lists every module input:

```yaml
version: v2
modules:
  - path: module-a/src/main/proto
  - path: module-b/src/main/proto
lint:
  use:
    - STANDARD
```

or with a shared `configFile` that lists `src/main/proto` as module, which
resolves against each project directory (imports between Maven modules then
require the workspace):

```xml
<configuration>
  <configFile>${maven.multiModuleProjectDirectory}/buf-lint.yaml</configFile>
</configuration>
```

### Standalone execution

The goal also runs without `pom.xml`, from the current directory; custom rules
are not available in this mode:

```shell
mvn com.github.nbbrd.nbbrd-maven-tools:buf-maven-plugin:lint -Dbuf.input=proto
```

The buf executable is then cached in `.cache/buf` of the local repository.

## Custom rules

Custom rules are written in Java against `buf-api` and run on the files
linted by buf, after buf has compiled them. They receive linked
[protobuf-java descriptors](https://protobuf.dev/reference/java/api-docs/com/google/protobuf/Descriptors.html),
so imported types can be inspected too.

1. Create a jar project depending on the API:

   ```xml
   <dependency>
       <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
       <artifactId>buf-api</artifactId>
       <version>${nbbrd-maven-tools.version}</version>
       <scope>provided</scope>
   </dependency>
   ```

2. Implement `nbbrd.buf.spi.LintRule` and report problems on descriptors; their
   locations are resolved from the source code info:

   ```java
   public final class RpcDtoSuffixRule implements LintRule {

       @Override
       public String getLintRuleId() {
           return "RPC_DTO_SUFFIX";
       }

       @Override
       public void check(FileDescriptor file, LintReporter reporter) {
           for (ServiceDescriptor service : file.getServices()) {
               for (MethodDescriptor method : service.getMethods()) {
                   if (!method.getInputType().getName().endsWith("RequestDto")) {
                       reporter.report(method, "RPC request type should end with \"RequestDto\".");
                   }
               }
           }
       }
   }
   ```

   Rule identifiers must be in `SCREAMING_SNAKE_CASE`; other rules are ignored.

3. Register the rule in `META-INF/services/nbbrd.buf.spi.LintRule`, or with
   `@ServiceProvider(LintRule.class)` from
   [java-service-util](https://github.com/nbbrd/java-service-util).

4. Add the jar to the plugin dependencies:

   ```xml
   <plugin>
       <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
       <artifactId>buf-maven-plugin</artifactId>
       ...
       <dependencies>
           <dependency>
               <groupId>com.example</groupId>
               <artifactId>my-proto-rules</artifactId>
               <version>1.0.0</version>
           </dependency>
       </dependencies>
   </plugin>
   ```

Built-in buf rules that conflict with custom conventions can be disabled with
`except` in `buf.yaml`. Custom rules are skipped when buf reports compilation
errors.

Custom rules are disabled by identifier with `disabledRules`, since buf rejects
unknown identifiers in `buf.yaml`:

```xml
<configuration>
    <disabledRules>
        <disabledRule>RPC_DTO_ID</disabledRule>
    </disabledRules>
</configuration>
```

Like buf rules, they are also ignored on an element with a
`// buf:lint:ignore <RULE>` leading comment on the element or one of its
parents, or on the `syntax` or `package` statement for file-level problems.
Unlike buf rules, these comments are always honored, regardless of
`disallow_comment_ignores` or of the presence of `buf.yaml`.

See [`src/it/setup-rules`](src/it/setup-rules) for sample rules that check the
naming, `id` field and `oneof result { ok; err }` structure of RPC messages.

## Configuration reference

| Parameter | Property | Default | Purpose |
| --- | --- | --- | --- |
| `version` | `buf.version` | `1.75.0` | buf version to resolve from Maven repositories. |
| `executable` | `buf.executable` | Unset | Local buf executable; disables resolution. |
| `input` | `buf.input` | `src/main/proto` | Directory of protobuf files or buf workspace to lint. |
| `configFile` | `buf.configFile` | `buf.yaml` in the input or its parents | buf configuration file (`--config`). |
| `against` | `buf.against` | Unset | Required baseline for the `breaking` goal; a Buf source, module, or image input. |
| `againstConfig` | `buf.againstConfig` | Unset | Optional buf configuration file for the breaking-check baseline (`--against-config`). |
| `disabledRules` | `buf.disabledRules` | Unset | Identifiers of custom rules to disable (comma-separated as property). |
| `failOnError` | `buf.failOnError` | `true` | Fail the build when problems are found; otherwise log warnings. |
| `githubAnnotations` | `buf.githubAnnotations` | `true` on GitHub Actions | Print workflow commands that annotate problems on pull requests. |
| `skip` | `buf.skip` | `false` | Skip the goal. |

The `prepare` goal sets the output property `buf.resolvedExecutable`; this is
separate from the `buf.executable` input parameter.

The resolved executable is copied to `${project.build.directory}/buf` to be made
executable, and the image built for custom rules is written there.

## GitHub Actions annotations

When running on GitHub Actions (`GITHUB_ACTIONS=true`), each problem is also
printed as a [workflow command](https://docs.github.com/actions/reference/workflow-commands-for-github-actions)
(`::error` or, with `failOnError=false`, `::warning`), so that it is shown inline
on pull requests. Set `githubAnnotations` to `false` to disable it.
