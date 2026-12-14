# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres
to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Add a goal to bundle application plugins [#240](https://github.com/nbbrd/nbbrd-maven-tools/issues/240)

## [1.7.1] - 2026-12-09

### Fixed

- Fix missing Javadoc jar in 1.7.0 release

## [1.7.0] - 2026-12-09

### Added

- Add a Buf breaking-change check [#225](https://github.com/nbbrd/nbbrd-maven-tools/issues/225)
- Add an actionlint diagnostic goal [#224](https://github.com/nbbrd/nbbrd-maven-tools/issues/224)
- Add a Buf diagnostic goal [#223](https://github.com/nbbrd/nbbrd-maven-tools/issues/223)
- Add a Buf preparation goal for Spotless [#222](https://github.com/nbbrd/nbbrd-maven-tools/issues/222)
- Add a goal to explain Buf lint exceptions [#221](https://github.com/nbbrd/nbbrd-maven-tools/issues/221)
- Allow shared values in compatibility checks [#235](https://github.com/nbbrd/nbbrd-maven-tools/issues/235)
- Add plugin to generate an index page [#86](https://github.com/nbbrd/nbbrd-maven-tools/issues/86)

## [1.6.1] - 2026-11-27

### Fixed

- Allow `${project.version}` in the version property naming rule

## [1.6.0] - 2026-11-24

### Added

- Add Maven Enforcer rule to enforce version property naming conventions [#215](https://github.com/nbbrd/nbbrd-maven-tools/issues/215)
- Add Maven plugin to lint GitHub Actions workflows with actionlint [#216](https://github.com/nbbrd/nbbrd-maven-tools/issues/216)
- Add Maven plugin to lint protobuf files [#219](https://github.com/nbbrd/nbbrd-maven-tools/issues/219)

## [1.5.0] - 2026-11-10

### Added

- Add plugin to bundle java runtime inside an application archive [#209](https://github.com/nbbrd/nbbrd-maven-tools/issues/209)

## [1.4.2] - 2026-11-06

### Fixed

- Fix invalid changelog

## [1.4.1] - 2026-11-06

### Fixed

- Fix missing Javadoc jar

## [1.4.0] - 2026-11-06

### Added

- Add plugin to change the icons of Windows executables [#200](https://github.com/nbbrd/nbbrd-maven-tools/issues/200)

## [1.3.1] - 2026-10-15

### Fixed

- Fix requireJavadocJar rule to support custom exempted packagings

## [1.3.0] - 2026-08-20

### Added

- Add enforcer rule to ensure that a Javadoc jar is attached for every non-pom artifact [#161](https://github.com/nbbrd/nbbrd-maven-tools/issues/161)
- Add enforcer rule to ensure that an artifactId matches a pattern for given packagings [#162](https://github.com/nbbrd/nbbrd-maven-tools/issues/162)
- Add direct links to sources and targets in the Markdown compatibility report [#127](https://github.com/nbbrd/nbbrd-maven-tools/issues/127)

## [1.2.0] - 2026-04-21

### Added

- Add ability to retrieve artifact latest version [#126](https://github.com/nbbrd/nbbrd-maven-tools/issues/126)
- Add Lombok recovery code [#124](https://github.com/nbbrd/nbbrd-maven-tools/issues/124)

### Fixed

- Fix process deadlock [#125](https://github.com/nbbrd/nbbrd-maven-tools/issues/125)

## [1.1.1] - 2025-07-03

### Fixed

- Fix formatting of errors in markdown

## [1.1.0] - 2025-07-02

### Added

- Add parsing of error messages in Maven verify command
- Add option to log errors [#34](https://github.com/nbbrd/nbbrd-maven-tools/issues/34)

### Changed

- Migrate OSSRH to Central Portal

## [1.0.3] - 2025-05-23

### Fixed

- Fix retrieval of artifact version when using wildcards

## [1.0.2] - 2025-05-19

### Fixed

- Fix concurrent access to local project

## [1.0.1] - 2025-05-13

### Fixed

- Fix limits default value in mojos
- Fix sourceBinding default value in mojos
- Fix empty label in MarkdownFormat
- Fix missing BOM module

## [1.0.0] - 2025-05-12

### Added

- Initial release

[Unreleased]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.7.1...HEAD
[1.7.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.7.0...v1.7.1
[1.7.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.6.1...v1.7.0
[1.6.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.6.0...v1.6.1
[1.6.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.5.0...v1.6.0
[1.5.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.4.2...v1.5.0
[1.4.2]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.4.1...v1.4.2
[1.4.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.4.0...v1.4.1
[1.4.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.3.1...v1.4.0
[1.3.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.1.1...v1.2.0
[1.1.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.0.3...v1.1.0
[1.0.3]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/nbbrd/nbbrd-maven-tools/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/nbbrd/nbbrd-maven-tools/compare/develop...v1.0.0
