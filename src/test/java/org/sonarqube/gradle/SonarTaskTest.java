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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SonarTaskTest {

  private final ProjectProperties projectProperties = new ProjectProperties.Builder("", true).build();

  @Test
  void resolveSonarJavaLibraries_skips_resolution_when_no_configuration_provided() {
    Map<String, String> emptyMap = new HashMap<>();
    SonarTask.resolveSonarJavaLibraries(projectProperties, null, emptyMap);
    assertThat(emptyMap).isEmpty();
  }

  @Test
  void resolveSonarJavaLibraries_adds_sonar_java_libraries_and_sonar_binaries_to_map_for_top_level_project(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();
    File emptyJar = new File(tempDir, "empty.jar");
    emptyJar.createNewFile();
    List<File> fileCollection = List.of(emptyJar);
    SonarTask.resolveSonarJavaLibraries(projectProperties, fileCollection, properties);
    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of(
        "sonar.java.libraries", emptyJar.getAbsolutePath(),
        "sonar.libraries", emptyJar.getAbsolutePath()
      )
    );
  }

  @Test
  void resolveSonarJavaLibraries_adds_sonar_java_libraries_and_sonar_binaries_to_map_for_subproject(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();
    File emptyJar = new File(tempDir, "empty.jar");
    emptyJar.createNewFile();
    List<File> fileCollection = List.of(emptyJar);
    ProjectProperties subprojectProperties = new ProjectProperties.Builder(":subproject", false).build();
    SonarTask.resolveSonarJavaLibraries(subprojectProperties, fileCollection, properties);
    assertThat(properties)
      .hasSize(2)
      .containsEntry(":subproject.sonar.java.libraries", emptyJar.getAbsolutePath())
      .containsEntry(":subproject.sonar.libraries", emptyJar.getAbsolutePath());
  }

  @Test
  void resolveSonarJavaLibraries_combines_with_existing_property(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();
    File known = new File(tempDir, "known.jar");
    properties.put("sonar.java.libraries", known.getAbsolutePath());

    File toBeResolved = new File(tempDir, "resolved.jar");
    toBeResolved.createNewFile();
    List<File> fileCollection = List.of(toBeResolved);
    SonarTask.resolveSonarJavaLibraries(projectProperties, fileCollection, properties);
    String expectedValue = String.format("%s,%s", known.getAbsolutePath(), toBeResolved.getAbsolutePath());
    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of(
        "sonar.java.libraries", expectedValue,
        "sonar.libraries", expectedValue
      )
    );
  }

  @Test
  void resolveSonarJavaTestLibraries_skips_resolution_when_no_configuration_provided() {
    Map<String, String> emptyMap = new HashMap<>();
    SonarTask.resolveSonarJavaTestLibraries(projectProperties, null, emptyMap);
    assertThat(emptyMap).isEmpty();
  }

  @Test
  void resolveSonarJavaTestLibraries_adds_sonar_java_libraries_and_sonar_binaries_to_map_for_top_level_project(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();
    File emptyJar = new File(tempDir, "empty.jar");
    emptyJar.createNewFile();
    List<File> fileCollection = List.of(emptyJar);
    SonarTask.resolveSonarJavaTestLibraries(projectProperties, fileCollection, properties);
    assertThat(properties)
      .hasSize(1)
      .containsEntry("sonar.java.test.libraries", emptyJar.getAbsolutePath());
  }

  @Test
  void resolveSonarJavaTestLibraries_adds_sonar_java_libraries_and_sonar_binaries_to_map_for_subproject(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();
    File emptyJar = new File(tempDir, "empty.jar");
    emptyJar.createNewFile();
    List<File> fileCollection = List.of(emptyJar);
    ProjectProperties subprojectProperties = new ProjectProperties.Builder(":subproject", false).build();
    SonarTask.resolveSonarJavaTestLibraries(subprojectProperties, fileCollection, properties);
    assertThat(properties)
      .hasSize(1)
      .containsEntry(":subproject.sonar.java.test.libraries", emptyJar.getAbsolutePath());
  }

  @Test
  void resolveSonarJavaTestLibraries_combines_with_existing_property_to_add_sonar_java_test_libraries(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();

    File known = new File(tempDir, "known.jar");
    known.createNewFile();
    properties.put("sonar.java.test.libraries", known.getAbsolutePath());

    File toBeResolved = new File(tempDir, "resolved.jar");
    toBeResolved.createNewFile();
    List<File> fileCollection = List.of(toBeResolved);
    SonarTask.resolveSonarJavaTestLibraries(projectProperties, fileCollection, properties);

    String expectedValue = String.format(
      "%s,%s",
      known.getAbsolutePath(),
      toBeResolved.getAbsolutePath()
    );

    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of(
        "sonar.java.test.libraries", expectedValue
      )
    );
  }

  @Test
  void resolveSonarJavaTestLibraries_combines_with_sonar_java_binaries_and_existing_property_to_add_sonar_java_test_libraries(@TempDir File tempDir) throws IOException {
    Map<String, String> properties = new HashMap<>();

    File buildFolder = new File(tempDir, "build-folder");
    buildFolder.mkdirs();
    properties.put("sonar.java.binaries", buildFolder.getAbsolutePath());

    File known = new File(tempDir, "known.jar");
    known.createNewFile();
    properties.put("sonar.java.test.libraries", known.getAbsolutePath());

    File toBeResolved = new File(tempDir, "resolved.jar");
    toBeResolved.createNewFile();
    List<File> fileCollection = List.of(toBeResolved);
    SonarTask.resolveSonarJavaTestLibraries(projectProperties, fileCollection, properties);

    String expectedValue = String.format(
      "%s,%s,%s",
      buildFolder.getAbsolutePath(),
      known.getAbsolutePath(),
      toBeResolved.getAbsolutePath()
    );

    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of(
        "sonar.java.binaries", buildFolder.getAbsolutePath(),
        "sonar.java.test.libraries", expectedValue
      )
    );
  }

  @Test
  void resolveAndroidSources_addsSourcesToProperties(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();
    File sourceDirectory = new File(tempDir, "src/main/java");
    sourceDirectory.mkdirs();
    List<File> fileCollection = List.of(sourceDirectory);
    SonarTask.resolveAndroidSources(projectProperties, fileCollection, properties, false);
    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of("sonar.sources", sourceDirectory.getAbsolutePath())
    );
  }

  @Test
  void resolveAndroidSources_addsTestSourcesToProperties(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();
    File testDirectory = new File(tempDir, "src/test/java");
    testDirectory.mkdirs();
    List<File> fileCollection = List.of(testDirectory);
    SonarTask.resolveAndroidSources(projectProperties, fileCollection, properties, true);
    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of("sonar.tests", testDirectory.getAbsolutePath())
    );
  }

  @Test
  void resolveAndroidSources_addsSourcesToMapForSubproject(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();
    File sourceDirectory = new File(tempDir, "src/main/java");
    sourceDirectory.mkdirs();
    List<File> fileCollection = List.of(sourceDirectory);
    ProjectProperties subprojectProperties = new ProjectProperties.Builder(":subproject", false).build();
    SonarTask.resolveAndroidSources(subprojectProperties, fileCollection, properties, false);
    assertThat(properties)
      .hasSize(1)
      .containsEntry(":subproject.sonar.sources", sourceDirectory.getAbsolutePath());
  }

  @Test
  void resolveAndroidSources_combinesWithExistingPropertyToAddSources(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();

    File known = new File(tempDir, "src/main/java");
    known.mkdirs();
    properties.put("sonar.sources", known.getAbsolutePath());

    File toBeResolved = new File(tempDir, "src/main/kotlin");
    toBeResolved.mkdirs();
    List<File> fileCollection = List.of(toBeResolved);
    SonarTask.resolveAndroidSources(projectProperties, fileCollection, properties, false);

    String expectedValue = String.format(
      "%s,%s",
      known.getAbsolutePath(),
      toBeResolved.getAbsolutePath()
    );

    assertThat(properties).containsExactlyInAnyOrderEntriesOf(
      Map.of(
        "sonar.sources", expectedValue
      )
    );
  }

  @ParameterizedTest
  @MethodSource("deduplicatedAndroidSourcePaths")
  void resolveAndroidSources_deduplicatesExistingPathsAcrossProjectScopesAndPropertyTypes(String projectName, boolean isRootProject,
    boolean isTest, String propertyKey, String existingPath, String resolvedPath, @TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();
    ProjectProperties scopedProjectProperties = new ProjectProperties.Builder(projectName, isRootProject).build();

    File sourceDirectory = new File(tempDir, existingPath);
    sourceDirectory.mkdirs();
    properties.put(propertyKey, sourceDirectory.getAbsolutePath());

    File sameDirectory = new File(tempDir, resolvedPath);
    SonarTask.resolveAndroidSources(scopedProjectProperties, List.of(sameDirectory), properties, isTest);

    assertThat(SonarUtils.splitAsCsv(properties.get(propertyKey)))
      .containsExactly(sourceDirectory.getAbsolutePath());
  }

  static Stream<Arguments> deduplicatedAndroidSourcePaths() {
    return Stream.of(
      Arguments.of("", true, false, "sonar.sources", "src/main/java", "src/main/java"),
      Arguments.of("", true, false, "sonar.sources", "src/main/java", "src/main/../main/java"),
      Arguments.of("", true, true, "sonar.tests", "src/test/java", "src/test/java"),
      Arguments.of("", true, true, "sonar.tests", "src/test/java", "src/test/../test/java"),
      Arguments.of(":subproject", false, false, ":subproject.sonar.sources", "src/main/java", "src/main/java"),
      Arguments.of(":subproject", false, false, ":subproject.sonar.sources", "src/main/java", "src/main/../main/java"),
      Arguments.of(":subproject", false, true, ":subproject.sonar.tests", "src/test/java", "src/test/java"),
      Arguments.of(":subproject", false, true, ":subproject.sonar.tests", "src/test/java", "src/test/../test/java")
    );
  }

  @Test
  void resolveAndroidSources_keepsEarlierExistingEntryWhenEquivalentResolvedPathIsAdded(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();

    File normalizedSourceDirectory = new File(tempDir, "src/main/java");
    normalizedSourceDirectory.mkdirs();
    String existingPath = new File(tempDir, "src/main/../main/java").getAbsolutePath();
    properties.put("sonar.sources", existingPath);

    SonarTask.resolveAndroidSources(projectProperties, List.of(normalizedSourceDirectory), properties, false);

    assertThat(SonarUtils.splitAsCsv(properties.get("sonar.sources")))
      .containsExactly(existingPath);
  }

  @Test
  void resolveAndroidSources_discardsBlankEntriesWhenMerging(@TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();

    File existingSourceDirectory = new File(tempDir, "src/main/java");
    existingSourceDirectory.mkdirs();
    properties.put("sonar.sources", "," + existingSourceDirectory.getAbsolutePath() + ",,   ,");

    File resolvedSourceDirectory = new File(tempDir, "src/main/kotlin");
    resolvedSourceDirectory.mkdirs();

    SonarTask.resolveAndroidSources(projectProperties, List.of(resolvedSourceDirectory), properties, false);

    assertThat(SonarUtils.splitAsCsv(properties.get("sonar.sources")))
      .containsExactly(existingSourceDirectory.getAbsolutePath(), resolvedSourceDirectory.getAbsolutePath());
  }

  @ParameterizedTest
  @MethodSource("nonNormalizablePaths")
  void resolveAndroidSources_preservesExistingPathWhenItCannotBeNormalized(String existingPath, @TempDir File tempDir) {
    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", existingPath);

    File sourceDirectory = new File(tempDir, "src/main/java");
    sourceDirectory.mkdirs();

    SonarTask.resolveAndroidSources(projectProperties, List.of(sourceDirectory), properties, false);

    assertThat(SonarUtils.splitAsCsv(properties.get("sonar.sources")))
      .containsExactly(existingPath, sourceDirectory.getAbsolutePath());
  }

  static Stream<Arguments> nonNormalizablePaths() {
    return Stream.of(
      Arguments.of("**/*"),
      Arguments.of("invalid\0path")
    );
  }

  @Test
  void processResolverFile_skips_when_file_does_not_exist() {
    Map<String, String> result = new HashMap<>();
    File nonExistentFile = new File("non-existent-file.json");
    SonarTask.processResolverFile(nonExistentFile, result);
    assertThat(result).isEmpty();
  }

  @Test
  void readIsolatedMetadataMergesSerializedPropertiesAndExecutionOverrides(@TempDir File tempDir) throws IOException {
    File metadataFile = new File(tempDir, SonarResolverTask.OUTPUT_FILE_NAME);
    SonarProjectMetadata metadata = new SonarProjectMetadata(":", false,
      Map.of("sonar.projectKey", "root", "sonar.sources", "src"), List.of(),
      tempDir.toString(), new File(tempDir, "build.gradle").toString());
    ResolutionSerializer.write(metadataFile, new ProjectProperties.Builder(":", true).metadata(metadata).build());

    ComputedProperties properties = SonarTask.readIsolatedMetadata(List.of(metadataFile),
      Map.of("sonar.projectKey", "overridden", "sonar.token", "runtime-secret"));

    assertThat(properties.properties).containsEntry("sonar.projectKey", "overridden")
      .containsEntry("sonar.token", "runtime-secret");
    assertThat(properties.userDefinedKeys).contains("sonar.projectKey", "sonar.token");
  }

  @Test
  void readIsolatedMetadataReportsUnreadableFile(@TempDir File tempDir) {
    File missingFile = new File(tempDir, "missing.json");
    List<File> metadataFiles = List.of(missingFile);
    Map<String, String> overrides = Map.of();

    assertThatThrownBy(() -> SonarTask.readIsolatedMetadata(metadataFiles, overrides))
      .isInstanceOf(AnalysisException.class)
      .hasMessageContaining(missingFile.toString());
  }

  @Test
  void checkEveryProjectProvidesMetadata_accepts_complete_metadata() {
    List<SonarProjectMetadata> metadata = List.of(metadata(":"), metadata(":app"), metadata(":lib"));

    SonarTask.checkEveryProjectProvidesMetadata(metadata, List.of(":app", ":lib"));

    assertThat(metadata).hasSize(3);
  }

  @Test
  void checkEveryProjectProvidesMetadata_names_projects_without_the_plugin() {
    List<SonarProjectMetadata> metadata = List.of(metadata(":"), metadata(":app"));
    List<String> expectedPaths = List.of(":app", ":lib", ":lib:core");

    assertThatThrownBy(() -> SonarTask.checkEveryProjectProvidesMetadata(metadata, expectedPaths))
      .isInstanceOf(org.gradle.api.InvalidUserDataException.class)
      .hasMessageContaining("the 'org.sonarqube' plugin is not applied to 2 project(s) of the build: :lib, :lib:core.")
      .hasMessageContaining("// settings.gradle.kts");
  }

  private static SonarProjectMetadata metadata(String path) {
    return SonarProjectMetadata.builder(path, "/work" + path.replace(':', '/'), "/work/build.gradle").build();
  }

  @Test
  void processResolverFile_processes_when_file_exists_with_valid_data(@TempDir File tempDir) throws IOException {
    Map<String, String> result = new HashMap<>();
    File resolverFile = new File(tempDir, "resolver.json");


    Path lib1 = Files.createFile(tempDir.toPath().resolve("lib1.jar"));
    Path lib2 = Files.createFile(tempDir.toPath().resolve("lib2.jar"));
    Path testLib1 = Files.createFile(tempDir.toPath().resolve("testlib1.jar"));

    ProjectProperties props = new ProjectProperties.Builder("", true)
      .compileClasspath(List.of(lib1.toAbsolutePath().toString(), lib2.toAbsolutePath().toString()))
      .testCompileClasspath(List.of(testLib1.toAbsolutePath().toString()))
      .build();
    ResolutionSerializer.write(resolverFile, props);
    SonarTask.processResolverFile(resolverFile, result);
    assertThat(result)
      .containsEntry("sonar.java.libraries", lib1.toAbsolutePath() + "," + lib2.toAbsolutePath())
      .containsEntry("sonar.java.test.libraries", testLib1.toAbsolutePath().toString());
  }

  @Test
  void filterPathProperties_removes_non_existing_source_paths(@TempDir File tempDir) {
    File existingSources = new File(tempDir, "src/main/java");
    existingSources.mkdirs();
    File nonExistingSources = new File(tempDir, "src/main/kotlin");

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", existingSources.getAbsolutePath() + "," + nonExistingSources.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties).containsEntry("sonar.sources", existingSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_preserves_user_defined_non_existing_paths(@TempDir File tempDir) {
    File nonExistingSources = new File(tempDir, "custom/source");

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", nonExistingSources.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of("sonar.sources"));

    assertThat(properties).containsEntry("sonar.sources", nonExistingSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_preserves_wildcards_in_properties() {
    String reportPaths = "**/*.xml,reports/*.xml,${projectDir}/*.xml";

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.coverage.jacoco.xmlReportPaths", reportPaths);

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties).containsEntry("sonar.coverage.jacoco.xmlReportPaths", reportPaths);
  }

  @Test
  void filterPathProperties_filters_github_from_sources_even_if_user_defined(@TempDir File tempDir) {
    File nonExistingGithubFolder = new File(tempDir, ".github");
    File normalSources = new File(tempDir, "src");
    normalSources.mkdir();

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", normalSources.getAbsolutePath() + "," + nonExistingGithubFolder.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of("sonar.sources"));

    assertThat(properties).containsEntry("sonar.sources", normalSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_filters_settings_gradle_kts_even_if_user_defined(@TempDir File tempDir) {
    File nonExistingSettingsFile = new File(tempDir, "settings.gradle.kts");
    File normalSources = new File(tempDir, "src");
    normalSources.mkdir();

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", normalSources.getAbsolutePath() + "," + nonExistingSettingsFile.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of("sonar.sources"));

    assertThat(properties).containsEntry("sonar.sources", normalSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_preserves_jacoco_xml_report_paths_when_files_exist(@TempDir File tempDir) throws IOException {
    File reportFile = new File(tempDir, "jacoco.xml");
    reportFile.createNewFile();

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.coverage.jacoco.xmlReportPaths", reportFile.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties).containsEntry("sonar.coverage.jacoco.xmlReportPaths", reportFile.getAbsolutePath());
  }

  @Test
  void filterPathProperties_removes_jacoco_xml_report_paths_when_files_dont_exist(@TempDir File tempDir) {
    File nonExistingReport = new File(tempDir, "jacoco.xml");

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.coverage.jacoco.xmlReportPaths", nonExistingReport.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties).doesNotContainKey("sonar.coverage.jacoco.xmlReportPaths");
  }

  @Test
  void filterPathProperties_handles_submodule_properties(@TempDir File tempDir) {
    File existingSources = new File(tempDir, "module/src");
    existingSources.mkdirs();
    File nonExistingSources = new File(tempDir, "module/other");

    Map<String, String> properties = new HashMap<>();
    properties.put(":module.sonar.sources", existingSources.getAbsolutePath() + "," + nonExistingSources.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties).containsEntry(":module.sonar.sources", existingSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_keeps_user_defined_submodule_properties(@TempDir File tempDir) {
    File nonExistingSources = new File(tempDir, "module/other");

    Map<String, String> properties = new HashMap<>();
    properties.put(":module.sonar.sources", nonExistingSources.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of(":module.sonar.sources"));

    assertThat(properties).containsEntry(":module.sonar.sources", nonExistingSources.getAbsolutePath());
  }

  @Test
  void filterPathProperties_filters_multiple_property_types(@TempDir File tempDir) {
    File existingSources = new File(tempDir, "src/main/java");
    existingSources.mkdirs();
    File nonExistingSources = new File(tempDir, "src/main/kotlin");

    File existingBinaries = new File(tempDir, "build/classes");
    existingBinaries.mkdirs();
    File nonExistingBinaries = new File(tempDir, "build/other");

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", existingSources.getAbsolutePath() + "," + nonExistingSources.getAbsolutePath());
    properties.put("sonar.java.binaries", existingBinaries.getAbsolutePath() + "," + nonExistingBinaries.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of());

    assertThat(properties)
      .containsEntry("sonar.sources", existingSources.getAbsolutePath())
      .containsEntry("sonar.java.binaries", existingBinaries.getAbsolutePath());
  }

  @Test
  void filterPathProperties_handles_mixed_user_defined_and_automatic_properties(@TempDir File tempDir) {
    File existingAutoSources = new File(tempDir, "src/main/java");
    existingAutoSources.mkdirs();
    File nonExistingAutoSources = new File(tempDir, "src/main/groovy");
    File nonExistingUserDefinedTestSources = new File(tempDir, "custom/source");

    Map<String, String> properties = new HashMap<>();
    properties.put("sonar.sources", existingAutoSources.getAbsolutePath() + "," + nonExistingAutoSources.getAbsolutePath());
    properties.put("sonar.tests", nonExistingUserDefinedTestSources.getAbsolutePath());

    SonarTask.filterPathProperties(properties, Set.of("sonar.tests"));

    assertThat(properties)
      .containsEntry("sonar.sources", existingAutoSources.getAbsolutePath())
      .containsEntry("sonar.tests", nonExistingUserDefinedTestSources.getAbsolutePath());
  }
}
