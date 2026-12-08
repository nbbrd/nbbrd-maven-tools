[← NBBRD Maven tools](../README.md)

# Pages Maven Plugin

Generate a static HTML index of a directory's immediate contents. This is useful
for publishing an index of documentation versions or other GitHub Pages content.
The generated page uses a responsive layout and links to URL-encoded entry names.

## Quick start

Add the plugin to `<build><plugins>` and configure the directory to list
(see [choosing a version](../README.md#choosing-a-version) for `nbbrd-maven-tools.version`):

```xml
<plugin>
    <groupId>com.github.nbbrd.nbbrd-maven-tools</groupId>
    <artifactId>pages-maven-plugin</artifactId>
    <version>${nbbrd-maven-tools.version}</version>
    <configuration>
        <directory>${project.basedir}/docs</directory>
        <outputFile>${project.basedir}/public/index.html</outputFile>
        <title>Documentation</title>
        <directoriesOnly>true</directoriesOnly>
    </configuration>
</plugin>
```

Run the goal explicitly:

```shell
mvn pages:generate-index
```

The goal is not bound to a lifecycle phase. Without configuration, it lists the
project directory (or the current directory when Maven runs without a project),
uses the directory name as the page title, and writes `index.html` into the
listed directory. Relative `directory` and `outputFile` values are resolved from
the project base directory.

## Configuration

| Parameter | Property | Default | Purpose |
| --- | --- | --- | --- |
| `directory` | `pages.directory` | `${project.basedir}` | Directory whose immediate contents are listed. |
| `title` | `pages.title` | Directory name | Page title and heading. |
| `outputFile` | `pages.outputFile` | `index.html` in `directory` | Output HTML file. Its parent directories are created as needed. |
| `directoriesOnly` | `pages.directoriesOnly` | `false` | List directories only. |
| `sortOrder` | `pages.sortOrder` | `ascending` | Sort by entry name in `ascending` or `descending` order. |
| `includes` | `pages.includes` | Unset | Include entries matching at least one glob pattern. |
| `excludes` | `pages.excludes` | Unset | Exclude entries matching any glob pattern. |
| `templateFile` | `pages.templateFile` | Unset | UTF-8 Mustache template; relative paths are resolved from the project base directory. |

Entries are sorted by name using case-sensitive Java string ordering. Globs use
the operating system's Java NIO glob syntax and match entire immediate entry
names, without a trailing slash for directories. Case sensitivity follows the
filesystem provider. An empty `includes` list includes all entries; excludes
take precedence. These filters also apply to `directoriesOnly` mode and custom
templates. Invalid patterns or sort orders fail the build.

For example:

```xml
<configuration>
    <sortOrder>descending</sortOrder>
    <includes>
        <include>v*</include>
        <include>latest</include>
    </includes>
    <excludes>
        <exclude>*-rc*</exclude>
    </excludes>
</configuration>
```

For command-line use, pass comma-separated patterns, for example
`-Dpages.includes=v*,latest` and `-Dpages.excludes=*-rc*`. Use XML list
configuration for a glob containing a comma, such as `{latest,v*}`.

When the output file is inside the listed directory,
it is omitted from the listing. Symbolic links are never followed: a symlink is
shown as a file entry when listing all entries and is omitted in
`directoriesOnly` mode. A symbolic link cannot be used as the source directory.

## Custom template

Set `templateFile` to a Mustache template to replace the default page:

```xml
<templateFile>${project.basedir}/index.mustache</templateFile>
```

For example:

```html
<!DOCTYPE html>
<html lang="en">
<head><meta charset="UTF-8"><title>{{title}}</title></head>
<body>
<h1>{{title}}</h1>
<ul>
{{#entries}}
  <li><a href="{{href}}">{{name}}{{#directory}}/{{/directory}}</a></li>
{{/entries}}
</ul>
</body>
</html>
```

The template receives `title` and an `entries` list, already sorted and filtered
according to the configuration. Each entry has `name` (the filename without a
trailing slash), `href` (a URL-encoded relative path with a trailing slash for
directories), and `directory` (a boolean). Standard Mustache `{{...}}`
interpolation HTML-escapes values. Template syntax or read errors fail the build
without writing the output.
