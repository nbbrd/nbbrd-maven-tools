# NBBRD Maven tools

[![Download](https://img.shields.io/github/release/nbbrd/nbbrd-maven-tools.svg)](https://github.com/nbbrd/nbbrd-maven-tools/releases/latest)
[![Changes](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fnbbrd%2Fnbbrd-maven-tools%2Fbadges%2Funreleased-changes.json)](https://github.com/nbbrd/nbbrd-maven-tools/blob/develop/CHANGELOG.md)

## Overview

NBBRD Maven tools is a collection of Maven plugins and utilities to support the development of Java projects.
Each tool is independent: pick only the ones you need.

## Which tool do I need?

| I want to... | Use |
|--------------|-----|
| Fail the build on mistakes in my GitHub Actions workflows | [actionlint-maven-plugin](actionlint-maven-plugin/README.md) |
| Lint my `.proto` files, write my own protobuf rules, or detect breaking API changes | [buf-maven-plugin](buf-maven-plugin/README.md) (+ `buf-api` for custom rules) |
| Enforce POM conventions (version property names, javadoc jar, artifactId pattern) | [nbbrd-enforcer-rules](nbbrd-enforcer-rules/README.md) |
| Check that my library still works with the plugins/extensions built on top of it (or the reverse) | [compatibility-maven-plugin](compatibility-maven-plugin/README.md) |
| Ship my application with a Java runtime or preinstalled plugins for offline use | [bundle-maven-plugin](bundle-maven-plugin/README.md) |
| Change the icon of a Windows `.exe` launcher, from any OS | [exe-icon-maven-plugin](exe-icon-maven-plugin/README.md) |
| Generate an `index.html` listing directories, e.g. documentation versions on GitHub Pages | [pages-maven-plugin](pages-maven-plugin/README.md) |
| Align the versions of all these artifacts | `nbbrd-maven-bom` |

## Goals at a glance

| Plugin | Goal | Default phase | Purpose |
|--------|------|---------------|---------|
| actionlint | [`lint`](actionlint-maven-plugin/README.md#quick-start) | `validate` | Lint GitHub Actions workflows. |
| actionlint | [`diagnose`](actionlint-maven-plugin/README.md#diagnose-the-actionlint-setup) | none | Report the resolved actionlint setup. |
| buf | [`lint`](buf-maven-plugin/README.md#quick-start) | `validate` | Lint protobuf files with buf and custom Java rules. |
| buf | [`breaking`](buf-maven-plugin/README.md#breaking-change-checks) | `verify` | Detect breaking changes against a baseline. |
| buf | [`diagnose`](buf-maven-plugin/README.md#diagnosing-buf-configuration) | none | Report the resolved buf setup. |
| buf | [`explain-ignores`](buf-maven-plugin/README.md#explaining-lint-exemptions) | none | List declared lint exemptions. |
| buf | [`prepare`](buf-maven-plugin/README.md#preparing-buf-for-spotless) | `initialize` | Expose the buf executable to other plugins (e.g. Spotless). |
| compatibility | [`check-downstream`](compatibility-maven-plugin/README.md#check-downstream) | none | Check downstream projects against the current one. |
| compatibility | [`check-upstream`](compatibility-maven-plugin/README.md#check-upstream) | none | Check the current project against its upstream dependencies. |
| compatibility | [`split-job`](compatibility-maven-plugin/README.md#split-job) | none | Split a job file for parallel execution. |
| compatibility | [`merge-reports`](compatibility-maven-plugin/README.md#merge-reports) | none | Merge several compatibility reports. |
| bundle | [`bundle-jdk`](bundle-maven-plugin/README.md#quick-start) | `package` | Bundle Java runtimes with an application archive. |
| bundle | [`bundle-plugins`](bundle-maven-plugin/README.md#preinstall-plugins) | `package` | Preinstall NetBeans or Appassembler plugins in an application archive. |
| exe-icon | [`replace-icon`](exe-icon-maven-plugin/README.md#usage) | none | Replace the icon of a Windows executable. |
| pages | [`generate-index`](pages-maven-plugin/README.md#quick-start) | none | Generate a directory index page. |

Goals without a default phase must be bound to a phase in an `<execution>` or invoked explicitly.

## Getting started

### Requirements

- Maven 3.9.11 or later.
- Java 8 or later, except `exe-icon-maven-plugin` which requires Java 21 or later.
- Network access to Maven Central (or a mirror) when required dependencies are not cached. External tools
  such as actionlint and buf are downloaded and cached automatically: no global installation is needed.

### Choosing a version

All artifacts are released together with the same version, available on
[Maven Central](https://central.sonatype.com/namespace/com.github.nbbrd.nbbrd-maven-tools) and listed on the
[releases page](https://github.com/nbbrd/nbbrd-maven-tools/releases/latest).
The examples in this documentation use a `nbbrd-maven-tools.version` property that you define once:

```xml
<properties>
    <!-- replace with the latest release -->
    <nbbrd-maven-tools.version>1.7.1</nbbrd-maven-tools.version>
</properties>
```

If you use the [`requireVersionPropertyNaming`](nbbrd-enforcer-rules/README.md#requireversionpropertynaming) rule,
name it `dep.plugin.nbbrd-maven-tools.version` instead.

### Running goals

- **In a build**: declare the plugin in `<build><plugins>` with an `<execution>`; the goal then runs with the
  lifecycle (`mvn verify`, `mvn package`, ...).
- **On demand, with a POM**: once the plugin is declared in the POM, use its short prefix,
  e.g. `mvn buf:diagnose` or `mvn pages:generate-index`.
- **Standalone, without a POM**: use the full coordinates, e.g.
  `mvn com.github.nbbrd.nbbrd-maven-tools:actionlint-maven-plugin:lint`.
  Supported by actionlint, buf, compatibility and pages goals.
- **Parameters**: most parameters have a user property that can be set on the command line,
  e.g. `-Dactionlint.skip=true` or `-Dbuf.failOnError=false`. See each plugin's configuration reference.
- **CI**: the linting plugins (actionlint and buf) annotate problems inline on GitHub pull requests when running
  on GitHub Actions.

## Developing

This project is written in Java and uses [Apache Maven](https://maven.apache.org/) as a build tool.  
Building the complete reactor requires [JDK 21 or later](https://whichjdk.com/).
Existing artifacts retain their Java 8 target; `exe-icon-maven-plugin` requires Java 21.
Java dependencies are hosted on [Maven Central](https://search.maven.org/).
The icon plugin build also downloads pinned Node/npm distributions and npm dependencies into local build directories; no global installation is needed.

The code can be build using any IDE or by just type-in the following commands in a terminal:

```shell
git clone https://github.com/nbbrd/nbbrd-maven-tools.git
cd nbbrd-maven-tools
mvn clean install
```

## Contributing

Any contribution is welcome and should be done through pull requests and/or issues.

## Licensing

The code of this project is licensed under the [European Union Public Licence (EUPL)](https://joinup.ec.europa.eu/page/eupl-text-11-12).
