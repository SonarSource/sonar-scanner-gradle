/*
 * SonarQube Scanner for Gradle
 * Copyright (C) 2015-2025 SonarSource
 * mailto:info AT sonarsource DOT com
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02
 */
package org.sonarqube.gradle;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SonarMetadataTest {
  @TempDir Path tempDir;

  @Test
  void aggregatesNestedModulesAndSkipsTheirChildren() {
    SonarProjectMetadata root = metadata(":", false, Map.of("sonar.projectKey", "acme:main", "sonar.sources", ""), List.of());
    SonarProjectMetadata child = metadata(":app", false, Map.of("sonar.sources", "src", "sonar.projectName", "app"), List.of("sonar.sources"));
    SonarProjectMetadata nested = metadata(":app:core", false, Map.of("sonar.tests", "test"), List.of());
    SonarProjectMetadata skipped = metadata(":other", true, Map.of(), List.of());
    SonarProjectMetadata skippedDescendant = metadata(":other:leaf", false, Map.of("sonar.sources", "leaf"), List.of());

    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(List.of(root, child, nested, skipped, skippedDescendant));

    assertThat(result.properties).containsEntry("sonar.modules", ":app")
      .containsEntry(":app.sonar.moduleKey", "acme:main:app")
      .containsEntry(":app.sonar.modules", ":app:core")
      .containsEntry(":app.:app:core.sonar.moduleKey", "acme:main:app:core")
      .containsEntry("sonar.kotlin.gradleProjectRoot", root.projectDirectory)
      .doesNotContainKey(":other.sonar.sources")
      .doesNotContainKey(":other:leaf.sonar.sources");
    assertThat(result.userDefinedKeys).contains(":app.sonar.sources");
  }

  @Test
  void roundTripsMetadataAndAddsKotlinBuildScripts() throws Exception {
    SonarProjectMetadata root = metadata(":", false, Map.of("sonar.projectKey", "main", "sonar.sources", "src"), List.of());
    SonarProjectMetadata child = metadata(":lib", false, Map.of("sonar.sources", ""), List.of());
    File file = tempDir.resolve(SonarResolverTask.OUTPUT_FILE_NAME).toFile();
    ResolutionSerializer.write(file, configuration(child));

    SonarProjectMetadata restored = ResolutionSerializer.readProjectConfiguration(file).metadata;
    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(List.of(root, restored));

    assertThat(restored.projectPath).isEqualTo(":lib");
    assertThat(restored.buildFile).isEqualTo(child.buildFile).isNotEqualTo(root.buildFile);
    assertThat(result.properties.get("sonar.sources").toString()).contains("src", "settings.gradle.kts", root.buildFile, restored.buildFile);
  }

  @Test
  void resolverWritesProjectMetadataEvenForASkippedProjectWithoutClasspath() throws Exception {
    Project project = ProjectBuilder.builder().withName("module").withProjectDir(tempDir.toFile()).build();
    SonarResolverTask task = project.getTasks().create(SonarResolverTask.TASK_NAME, SonarResolverTask.class);
    task.getProjectName().set(":module");
    task.getTopLevelProject().set(false);
    task.getSkipProject().set(true);
    task.setOutputDirectory(tempDir.resolve("nested").toFile());
    task.getProjectMetadata().set(builder(":module", tempDir)
      .skipped(true)
      .properties(Map.of("sonar.sources", "module-src"), List.of("sonar.sources"))
      .defaultProjectKey("org:root:module")
      .scanAllSourcesOverridden(true)
      .build());

    task.run();
    ProjectProperties restored = ResolutionSerializer.readProjectConfiguration(task.getOutputFile());

    assertThat(restored.hasResolvedFiles()).isFalse();
    assertThat(restored.metadata.version).isEqualTo(SonarProjectMetadata.FORMAT_VERSION);
    assertThat(restored.metadata.projectPath).isEqualTo(":module");
    assertThat(restored.metadata.skipped).isTrue();
    assertThat(restored.metadata.properties).containsEntry("sonar.sources", "module-src");
    assertThat(restored.metadata.userDefinedKeys).containsExactly("sonar.sources");
    assertThat(restored.metadata.defaultProjectKey).isEqualTo("org:root:module");
    assertThat(restored.metadata.scanAllSourcesOverridden).isTrue();
    assertThat(restored.metadata.projectDirectory).isEqualTo(tempDir.toString());
    assertThat(restored.metadata.buildFile).isEqualTo(tempDir.resolve("build.gradle").toString());
  }

  @Test
  void resolverWithoutMetadataKeepsTheLegacyBehaviorForSkippedProjects() throws Exception {
    Project project = ProjectBuilder.builder().withName("module").withProjectDir(tempDir.toFile()).build();
    SonarResolverTask task = project.getTasks().create(SonarResolverTask.TASK_NAME, SonarResolverTask.class);
    task.getProjectName().set(":module");
    task.getSkipProject().set(true);
    task.setOutputDirectory(tempDir.resolve("legacy").toFile());

    task.run();

    assertThat(task.getOutputFile()).doesNotExist();
  }

  @Test
  void projectConfigurationReaderRejectsMalformedOrIncompleteFiles() throws Exception {
    Path invalid = tempDir.resolve("invalid.json");
    Files.writeString(invalid, "{");
    assertThatThrownBy(() -> ResolutionSerializer.readProjectConfiguration(invalid.toFile()))
      .isInstanceOf(java.io.IOException.class).hasMessageContaining("Invalid Sonar project configuration");

    Files.writeString(invalid, "{\"projectName\":\":\",\"compileClasspath\":[]}");
    assertThatThrownBy(() -> ResolutionSerializer.readProjectConfiguration(invalid.toFile()))
      .as("legacy resolver file without metadata")
      .isInstanceOf(java.io.IOException.class).hasMessageContaining("Invalid Sonar project configuration");

    Files.writeString(invalid, "{\"metadata\":{\"version\":" + SonarProjectMetadata.FORMAT_VERSION + ",\"projectPath\":\":\"}}");
    assertThatThrownBy(() -> ResolutionSerializer.readProjectConfiguration(invalid.toFile()))
      .as("current version with missing required fields")
      .isInstanceOf(java.io.IOException.class).hasMessageContaining("Invalid Sonar project configuration");

    ResolutionSerializer.write(invalid.toFile(), configuration(builder(":", tempDir).build()));
    Files.writeString(invalid, Files.readString(invalid).replace("\"version\": " + SonarProjectMetadata.FORMAT_VERSION, "\"version\": 3"));
    assertThatThrownBy(() -> ResolutionSerializer.readProjectConfiguration(invalid.toFile()))
      .as("complete metadata with an unsupported version")
      .isInstanceOf(java.io.IOException.class).hasMessageContaining("Invalid Sonar project configuration");
  }

  @Test
  void scanAllHonorsExplicitSourcesEvenWhenValueMatchesTheDefault() throws Exception {
    Path projectDir = directoryWithExtraFile("scan-all");
    SonarProjectMetadata root = rootWith(projectDir, Map.of("sonar.projectKey", "root", "sonar.sources", "src", "sonar.gradle.scanAll", "true"))
      .scanAllSourcesOverridden(true).build();

    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(List.of(root));

    assertThat(result.properties.get("sonar.sources").toString()).doesNotContain("extra.txt");
  }

  @Test
  void globalOverridesControlScanAllBeforeCollection() throws Exception {
    Path projectDir = directoryWithExtraFile("global-scan-all");
    SonarProjectMetadata root = rootWith(projectDir, Map.of("sonar.projectKey", "root", "sonar.sources", "src")).build();

    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(List.of(root),
      Map.of("sonar.gradle.scanAll", "true", "sonar.sources", "configured"));

    assertThat(result.properties).containsEntry("sonar.sources", "configured")
      .containsEntry("sonar.gradle.scanAll", "true");
    assertThat(result.userDefinedKeys).contains("sonar.sources", "sonar.gradle.scanAll");
  }

  @Test
  void scanAllCollectsUnconfiguredSourcesButIgnoresSkippedProjectDirectories() throws Exception {
    Path rootDir = directoryWithExtraFile("scan-all-with-skipped-module");
    Path skippedDir = rootDir.resolve("skipped");
    Files.createDirectories(skippedDir);
    Files.writeString(skippedDir.resolve("ignored.txt"), "skip");
    SonarProjectMetadata root = rootWith(rootDir, Map.of("sonar.projectKey", "root", "sonar.projectBaseDir", rootDir.toString(),
      "sonar.sources", "", "sonar.gradle.scanAll", "true")).build();
    SonarProjectMetadata skipped = builder(":skipped", skippedDir).skipped(true).build();

    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(List.of(root, skipped));

    assertThat(result.properties.get("sonar.sources").toString()).contains("extra.txt").doesNotContain("ignored.txt");
    assertThat(result.properties).doesNotContainKey("sonar.modules");
  }

  @Test
  void globalProjectKeyOverrideAlsoControlsModuleKeys() {
    SonarProjectMetadata root = metadata(":", false, Map.of("sonar.projectKey", "configured"), List.of());
    SonarProjectMetadata child = metadata(":child", false, Map.of("sonar.projectName", "child"), List.of());

    ComputedProperties result = SonarPropertyComputer.aggregateIsolatedProperties(
      List.of(root, child), Map.of("sonar.projectKey", "overridden"));

    assertThat(result.properties).containsEntry("sonar.projectKey", "overridden")
      .containsEntry(":child.sonar.moduleKey", "overridden:child");
  }

  @Test
  void missingDuplicateAndSkippedRootMetadataAreHandledExplicitly() {
    SonarProjectMetadata child = metadata(":child", false, Map.of(), List.of());
    SonarProjectMetadata root = metadata(":", false, Map.of("sonar.projectKey", "main"), List.of());
    List<SonarProjectMetadata> withoutRoot = List.of(child);
    List<SonarProjectMetadata> duplicated = List.of(root, child, child);

    assertThatThrownBy(() -> SonarPropertyComputer.aggregateIsolatedProperties(withoutRoot))
      .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Missing Sonar metadata for the root project");
    assertThatThrownBy(() -> SonarPropertyComputer.aggregateIsolatedProperties(duplicated))
      .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Duplicate Sonar metadata for project :child");
    assertThat(SonarPropertyComputer.aggregateIsolatedProperties(List.of(metadata(":", true, Map.of(), List.of()), child)).properties).isEmpty();
  }

  @Test
  void serializedMetadataOmitsSystemAndDslCredentials() throws Exception {
    String previous = System.getProperty("sonar.token");
    System.setProperty("sonar.token", "system-secret-value");
    try {
      Project project = ProjectBuilder.builder().withName("root").withProjectDir(tempDir.toFile()).build();
      ActionBroadcast<SonarProperties> actions = new ActionBroadcast<>();
      project.getExtensions().create("sonar", SonarExtension.class, actions);
      project.getExtensions().create("sonarqube", SonarExtension.class, actions);
      actions.add(properties -> {
        properties.property("sonar.login", "dsl-secret-value");
        properties.property("sonar.host.url", "https://example.test");
        properties.property("sonar.cpd.java.minimumTokens", "100");
      });
      SonarPropertyComputer computer = new SonarPropertyComputer(Map.of(":", actions), new HashMap<>(), project);
      ComputedProperties computed = computer.computeLocalSonarProperties(true);
      Map<String, String> values = computed.properties.entrySet().stream()
        .collect(Collectors.toMap(Map.Entry::getKey, entry -> (String) entry.getValue()));
      File file = tempDir.resolve("secrets-" + SonarResolverTask.OUTPUT_FILE_NAME).toFile();
      ResolutionSerializer.write(file, configuration(builder(":", tempDir)
        .properties(values, new ArrayList<>(computed.userDefinedKeys)).defaultProjectKey("root").build()));

      assertThat(Files.readString(file.toPath())).doesNotContain("system-secret-value", "dsl-secret-value", "sonar.token", "sonar.login")
        .contains("sonar.cpd.java.minimumTokens");
      assertThat(computer.computeLocalSensitiveProperties()).containsEntry("sonar.login", "dsl-secret-value")
        .doesNotContainKey("sonar.token");
      assertThat(values).containsEntry("sonar.host.url", "https://example.test")
        .containsEntry("sonar.cpd.java.minimumTokens", "100");
    } finally {
      if (previous == null) {
        System.clearProperty("sonar.token");
      } else {
        System.setProperty("sonar.token", previous);
      }
    }
  }

  @Test
  void filtersOnlyKnownCredentialProperties() {
    assertThat(SonarPropertyComputer.isSensitiveProperty("sonar.token")).isTrue();
    assertThat(SonarPropertyComputer.isSensitiveProperty("sonar.scanner.proxyPassword")).isTrue();
    assertThat(SonarPropertyComputer.isSensitiveProperty("sonar.scanner.truststorePassword")).isTrue();
    assertThat(SonarPropertyComputer.isSensitiveProperty("sonar.scanner.keystorePassword")).isTrue();
    assertThat(SonarPropertyComputer.isSensitiveProperty("sonar.cpd.java.minimumTokens")).isFalse();
  }

  private SonarProjectMetadata metadata(String path, boolean skipped, Map<String, String> properties, List<String> userDefinedKeys) {
    Path directory = tempDir.resolve(path.equals(":") ? "root" : path.substring(1).replace(':', '/'));
    return SonarProjectMetadata.builder(path, directory.toString(), directory.resolve("build.gradle.kts").toString())
      .skipped(skipped).properties(properties, userDefinedKeys)
      .defaultProjectKey(path.equals(":") ? properties.getOrDefault("sonar.projectKey", "root") : "").build();
  }

  private Path directoryWithExtraFile(String name) throws Exception {
    Path directory = tempDir.resolve(name);
    Files.createDirectories(directory);
    Files.writeString(directory.resolve("extra.txt"), "content");
    return directory;
  }

  private static SonarProjectMetadata.Builder rootWith(Path directory, Map<String, String> properties) {
    return builder(":", directory).properties(properties, List.of()).defaultProjectKey("root");
  }

  private static ProjectProperties configuration(SonarProjectMetadata metadata) {
    return new ProjectProperties.Builder(metadata.projectPath, metadata.projectPath.equals(":")).metadata(metadata).build();
  }

  private static SonarProjectMetadata.Builder builder(String path, Path directory) {
    return SonarProjectMetadata.builder(path, directory.toString(), directory.resolve("build.gradle").toString());
  }
}
