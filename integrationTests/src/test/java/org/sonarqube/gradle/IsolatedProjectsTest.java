/*
 * Gradle Plugin :: Integration Tests
 * Copyright (C) 2015-2025 SonarSource SA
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
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package org.sonarqube.gradle;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.Test;
import org.sonarqube.gradle.run_configuration.RunConfigurationList;
import org.sonarqube.gradle.support.AbstractGradleIT;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Gradle 9.7 contract tests for project isolation, run by the matching QA job. The supported configuration applies
 * {@code org.sonarqube} in the settings script only.
 */
public class IsolatedProjectsTest extends AbstractGradleIT {
  private static final String ISOLATION = "--isolated-projects";

  @Test
  public void scannerAggregatesChildPropertiesUnderIsolation() throws Exception {
    ignoreThisTestIfGradleVersionIsLessThan("9.7.0");
    Map<String, String> env = Map.of("GRADLE_USER_HOME", temp.newFolder("isolated-gradle-home").getAbsolutePath());

    // Both runs use the same dump file, so that the configuration cache entry can be reused. The file is deleted
    // between the runs, so that the asserted properties can only come from the second run.
    File dumpFile = temp.newFile();
    String dumpArg = "-Dsonar.scanner.internal.dumpToFile=" + dumpFile.getAbsolutePath();
    RunResult first = runGradlewWithEnvQuietly("/isolated-java-projects", env, noExtraConfiguration(),
      ":child:classes", "sonar", ISOLATION, dumpArg);
    assertThat(first.getExitValue()).as(first.getLog()).isZero();
    assertThat(first.getLog()).contains("> Task :child:sonarResolver", "> Task :sonar")
      .doesNotContain("> Task :child:sonar\n");
    Files.delete(dumpFile.toPath());

    RunResult second = runGradlewWithEnvQuietly("/isolated-java-projects", env, noExtraConfiguration(),
      ":child:classes", "sonar", ISOLATION, dumpArg);
    assertThat(second.getExitValue()).as(second.getLog()).isZero();
    assertThat(second.getLog()).contains("Reusing configuration cache", "> Task :sonar");
    assertThat(dumpFile).exists();

    Properties properties = second.getDumpedProperties().orElseThrow();
    assertThat(properties).containsEntry("sonar.projectKey", "isolated-java-root")
      .containsEntry("sonar.modules", ":child")
      .containsEntry(":child.sonar.projectName", "Isolated child")
      .containsEntry(":child.sonar.moduleKey", "isolated-java-root:child");
    assertThat(properties.getProperty(":child.sonar.sources").replace('\\', '/')).contains("src/main/java");
    assertThat(properties.getProperty(":child.sonar.java.binaries")).contains("classes");
  }

  private static RunConfigurationList noExtraConfiguration() {
    return new RunConfigurationList(List.of());
  }
}
