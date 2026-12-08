<!-- Sonar Marketing hosts these approved brand assets on its Kentico Kontent CDN (assets-eu-01.kc-usercontent.com). Shared URLs are intentional; consult Marketing before replacing them. -->
<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://assets-eu-01.kc-usercontent.com/ef593040-b591-0198-9506-ed88b30bc023/a23fc7ba-23f0-489a-829d-ed88c0748521/Sonar_Logo_Dark%20Backgrounds.svg">
    <img src="https://assets-eu-01.kc-usercontent.com/ef593040-b591-0198-9506-ed88b30bc023/82c13eba-d95c-4bb8-8007-7ce77c14e043/Sonar_Logo_Light%20Backgrounds.svg" alt="Sonar logo" width="400">
  </picture>
</p>

[![Build Status](https://github.com/SonarSource/sonar-scanner-gradle/actions/workflows/build.yml/badge.svg?branch=master)](https://github.com/SonarSource/sonar-scanner-gradle/actions/workflows/build.yml) [![Quality Gate](https://next.sonarqube.com/sonarqube/api/project_badges/measure?project=org.sonarsource.scanner.gradle%3Asonarqube-gradle-plugin&metric=alert_status)](https://next.sonarqube.com/sonarqube/dashboard?id=org.sonarsource.scanner.gradle%3Asonarqube-gradle-plugin)

<!-- sonar-marketing:start -->
<!-- Marketing maintains this section. For wording changes, consult the relevant Product Marketing Manager (PMM). Repository CODEOWNERS review accuracy and merge changes. -->

# SonarScanner for Gradle

SonarScanner for Gradle runs SonarQube analysis as part of a Gradle build and sends the results to SonarQube Server or SonarQube Cloud.

Read the [SonarScanner for Gradle documentation](https://docs.sonarsource.com/sonarqube-server/analyzing-source-code/scanners/sonarscanner-for-gradle), or learn more about the [SonarQube product family](https://www.sonarsource.com/products/sonarqube/).

<!-- sonar-marketing:end -->

User documentation
------------------

https://redirect.sonarsource.com/doc/gradle.html

Have Questions or Feedback?
---------------------------

For support questions ("How do I?", "I got this error, why?", ...), please head to the [SonarSource forum](https://community.sonarsource.com/c/help). There are chances that a question similar to yours has already been answered. 

Be aware that this forum is a community, so the standard pleasantries ("Hi", "Thanks", ...) are expected. And if you don't get an answer to your thread, you should sit on your hands for at least three days before bumping it. Operators are not standing by. :-)


Contributing
------------

If you would like to see a new feature, please create a new thread in the forum ["Suggest new features"](https://community.sonarsource.com/c/suggestions/features).

Please be aware that we are not actively looking for feature contributions. The truth is that it's extremely difficult for someone outside SonarSource to comply with our roadmap and expectations. Therefore, we typically only accept minor cosmetic changes and typo fixes.

With that in mind, if you would like to submit a code contribution, please create a pull request for this repository. Please explain your motives to contribute this change: what problem you are trying to fix, what improvement you are trying to make.

Make sure that you follow our [code style](https://github.com/SonarSource/sonar-developer-toolset#code-style) and all tests are passing.

Then, one of the members of our team will carefully review your pull request. You might be asked at this point for clarifications or your pull request might be rejected if we decide that it doesn't fit our roadmap and vision for the product.

Reporting Security Issues
-------------------------

A mature software vulnerability treatment process is a cornerstone of a robust information security management system. Contributions from the community play an important role in the evolution and security of our products, and in safeguarding the security and privacy of our users.

If you believe you have discovered a security vulnerability in Sonar's products, we encourage you to report it immediately.

To responsibly report a security issue, please email us at [security@sonarsource.com](mailto:security@sonarsource.com). Sonar’s security team will acknowledge your report, guide you through the next steps, or request additional information if necessary. Customers with a support contract can also report the vulnerability directly through the support channel.

For security vulnerabilities found in third-party libraries, please also contact the library's owner or maintainer directly.

### Responsible Disclosure Policy

For more information about disclosing a security vulnerability to Sonar, please refer to our community post: [Responsible Vulnerability Disclosure](https://community.sonarsource.com/t/responsible-vulnerability-disclosure/9317).


Developer documentation
-----------------------

### Building the project
To build the plugin and run the tests, you will need Java 21 and android SDK.

Prerequisites:
```bash
# install java, Maven, Gradle and Android SDK command-line tools
mise install
# use java 21
mise shell java@21
# install android platform
yes 2> /dev/null | sdkmanager --sdk_root="${ANDROID_HOME}" --licenses
sdkmanager --sdk_root="${ANDROID_HOME}" "platform-tools" "platforms;android-36" "build-tools;36.0.0"
```

Build and install a SNAPSHOT in the local Maven repository:
```bash
./gradlew clean build publishToMavenLocal
```

#### Update dependency locks
When dependencies change, regenerate all lockfiles by resolving the project dependencies,
buildscript and plugin classpath, `buildSrc` dependencies, and CycloneDX configurations:
```bash
./gradlew :buildSrc:dependencies dependencies buildEnvironment cyclonedxBom --write-locks
git diff -- gradle.lockfile buildscript-gradle.lockfile buildSrc/gradle.lockfile
```
Self-hosted Renovate runs these resolution tasks in write mode with Java 21, together with the
`wrapper` task. Per-update execution preserves the Java constraint during tool installation.
This lets the updated build resolve dependencies while refreshing the `buildSrc`
and buildscript locks, and includes all three lockfiles and regenerated wrapper files in the update.

Maven Local is excluded from build dependency resolution so normal builds, CI, and lockfile generation use
consistent published metadata rather than POM-only metadata that may be present in a developer's local repository.

### How the plugin works
In a conventional build, applying the plugin to a project adds a Sonar task to that project and a Sonar extension to that project and its subprojects. This root-only application keeps working for builds without Gradle Isolated Projects.

The plugin id `org.sonarqube` can also be applied in the settings script. This is the only configuration change required to use Gradle 9.7 or newer with `--isolated-projects`: it applies the plugin to every project before its build script is evaluated, because under isolation the root project is no longer allowed to register tasks or extensions in its subprojects.

```kotlin
// settings.gradle.kts
plugins {
    id("org.sonarqube") version "<version>"
}
```

```kotlin
// build.gradle.kts of any project, unchanged
sonar {
    properties {
        property("sonar.projectKey", "my-project")
    }
}
```

* Without Isolated Projects, the settings plugin behaves exactly like a root-only application. The same build therefore works with and without `--isolated-projects`.
* Under Isolated Projects, each project publishes its own metadata and resolver output, and only the root project owns the `sonar` task, so `./gradlew sonar` starts a single analysis.
* A convention plugin applied to every project (buildSrc or build-logic) that applies `org.sonarqube` is equivalent.
* Android modules: the Android Gradle plugin must be visible to `org.sonarqube`, so declare it next to it in the settings script, for example `id("com.android.application") version "<agp-version>" apply false`.

Migration assistance under Isolated Projects, so that users who enable the flag without reading the documentation get an actionable message instead of a partial analysis or a generic Gradle error:

| Situation | Result |
| --- | --- |
| Plugin applied in the root build script only, no `sonar { }` block in subprojects | The `sonar` task fails before any analysis, names the projects without the plugin and prints the settings configuration. |
| Plugin applied in the root build script only, a subproject build script contains `sonar { }` | Gradle reports `Could not find method sonar()` (or `Unresolved reference` in Kotlin DSL); the plugin prints the same migration instructions at the end of the build. |
| `subprojects { sonar { } }`, `allprojects { sonar { } }` or `project(":x") { sonar { } }` in the root build script | Gradle reports the cross-project access with its location; the plugin explains that the block must move to the subproject build script or a convention plugin. |
| Android Gradle plugin declared in a build script while `org.sonarqube` is declared in settings | Configuration fails with instructions to declare the Android Gradle plugin in settings, instead of silently analyzing Android modules as plain projects. Without isolation this is a warning. |

The isolated path is validated on Gradle 9.7.0 with multi-project Java builds, Android application and library modules (Android Gradle Plugin 9.2.1 and Android SDK 36) and a Kotlin Multiplatform JVM build (Kotlin Gradle Plugin 2.4.20). Selected local custom classpath producers and Kotlin JVM Jar tasks run before analysis without being added as task dependencies. Analyzing a subtree of the build (`:nested:sonar`) is not supported under isolation.

**Sonar extension**
The `sonar` extension enables an easy configuration of a project with the Domain Specific Language.

**Sonar task**
The Sonar task has the name `sonar`, so it can be executed by calling `./gradlew sonar`. It collects information from the project and all its subprojects, generating the properties for the analysis. Then, it runs the SonarScanner analysis using all those properties.
The task consumes each participating project's resolver output and runs after relevant producer tasks when they are scheduled.
If all projects are skipped (by adding `skipProject=true` to the sonar DSL), the analysis won't execute.


### Using the plugin directly in a project (no need to build/install it in advance)
A composite build can be used to substitute plugins with an included build.

In the target project, apply the `sonarqube` plugin:
```
plugins {
  id 'org.sonarqube'
}
```

Run with:
```
./gradlew sonar --include-build /path/to/sonar-scanner-gradle
```

### Debugging the plugin
See the previous point about including the plugin's build when building a target project.
To debug, simply add the parameter:
```
./gradlew sonar --include-build /path/to/sonar-scanner-gradle/build/classes/java/main/ -Dorg.gradle.debug=true
```

Now debug remotely by connecting to the port 5005.

### Integration Tests
By default, Integration Tests are skipped during the build. To run them, you need to follow these steps:

* Install the SNAPSHOT version of the root project in the local Maven repository.  
* Import the `integationTests` project as a Maven project and ensure that Android SDK is set.  
* Set `ANDROID_HOME` environment variable
* Run the following command from the `integrationTests` project:
    ```
    # unset environment variables that could interfere with the test execution
    unset SONAR_SCANNER_OPTS

    # mvn --errors clean verify -Dgradle.version="<gradle-version>" -DandroidGradle.version="<android-gradle-version>" -Dsonar.runtimeVersion="sonar-runtime-version"
    # for example:
    cd integrationTests
    mvn --errors clean verify -Dgradle.version="9.5.1" -DandroidGradle.version="9.2.0" -Dsonar.runtimeVersion="LATEST_RELEASE[26.4]"
    ```

### Using the plugin SNAPSHOT previously installed in the local Maven repository

```groovy
buildscript {
    repositories { 
      mavenCentral()
      mavenLocal()
    }
    dependencies { classpath 'org.sonarsource.scanner.gradle:sonarqube-gradle-plugin:<THE VERSION>' }
}

apply plugin: 'org.sonarqube'
```

### Release and deploy on Gradle plugin repository

Follow the [Scanner for Gradle Release Process](https://xtranet-sonarsource.atlassian.net/wiki/spaces/SSG/pages/1181729/Scanner+for+Gradle+Release+Process)

https://plugins.gradle.org/docs/publish-plugin

    ./gradlew release


License
-------

Copyright 2011-2025 SonarSource.

Licensed under the [GNU Lesser General Public License, Version 3.0](http://www.gnu.org/licenses/lgpl.txt))
