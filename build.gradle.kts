import com.gradle.publish.DownloadMavenArtifactsAndPublishToGradlePluginPortal
import com.hierynomus.gradle.license.tasks.LicenseCheck

buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }

    dependencies {
        classpath("com.gradle.publish:plugin-publish-plugin:2.2.1")
    }
}

plugins {
    id("java-gradle-plugin")
    java
    groovy
    jacoco
    `maven-publish`
    id("com.jfrog.artifactory") version "6.0.5"
    id("com.github.hierynomus.license") version "0.16.1"
    id("pl.droidsonroids.jacoco.testkit") version "1.0.12"
    id("org.cyclonedx.bom") version "3.6.1"
    signing
}

dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}

apply(plugin = "com.gradle.plugin-publish")

val projectTitle: String by project

val docUrl = "http://redirect.sonarsource.com/doc/gradle.html"
val githubUrl = "https://github.com/SonarSource/sonar-scanner-gradle"

// Only configure "signing" plugin if build's artifacts need to be published to artifactory or Gradle Plugin Portal
// and the branch is "master" or "branch-*" (we don't want to sign PRs)
val doArtifactsRequireSignature: () -> Boolean = {
    val branch = System.getenv()["GITHUB_REF_NAME"] ?: ""

    val isSafeBranchOrSimulation = (branch == "master")
        || branch.matches("branch-[\\d.]+".toRegex())
        || (System.getProperty("simulate-publish") == "true")
        || (System.getProperty("validate-publish") == "true")

    val isPublishTask = (gradle.taskGraph.hasTask(":artifactoryPublish") && !tasks.artifactoryPublish.get().skip)
        || gradle.startParameter.taskNames.contains("downloadMavenArtifactsAndPublishToGradlePluginPortal")

    project.hasProperty("signingKey") && isSafeBranchOrSimulation && isPublishTask
}

java {
    withJavadocJar()
    withSourcesJar()
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(11)
}

tasks.withType<Test> {
    useJUnitPlatform()
    // On CI, public repositories are only used through Repox (Maven Central rate-limits CI runners). TestKit builds
    // have their own Gradle user home, so they do not see the Repox init script installed by config-gradle: copy it
    // into a dedicated TestKit directory.
    val repoxInitScript = gradle.gradleUserHomeDir.resolve("init.d/repoxAuth.init.gradle.kts")
    if (providers.environmentVariable("CI").isPresent && repoxInitScript.isFile) {
        val testKitInitScript = layout.projectDirectory.file(".github/gradle/repox-testkit.init.gradle.kts")
        val testKitDirectory = layout.buildDirectory.dir("test-kit")
        // The config-gradle init script uses allprojects { }, which Gradle Isolated Projects rejects. Isolated
        // TestKit builds use their own directory, with an init script that routes repositories in an isolated way.
        val isolatedTestKitInitScript = layout.projectDirectory.file(".github/gradle/repox-isolated.init.gradle")
        val isolatedTestKitDirectory = layout.buildDirectory.dir("test-kit-isolated")
        inputs.files(repoxInitScript, testKitInitScript, isolatedTestKitInitScript)
        systemProperty("org.gradle.testkit.dir", testKitDirectory.get().asFile.absolutePath)
        systemProperty("sonar.testkit.isolatedDir", isolatedTestKitDirectory.get().asFile.absolutePath)
        doFirst {
            copy {
                from(repoxInitScript, testKitInitScript)
                into(testKitDirectory.map { it.dir("init.d") })
            }
            copy {
                from(isolatedTestKitInitScript)
                into(isolatedTestKitDirectory.map { it.dir("init.d") })
            }
        }
    }
}

tasks.withType<Javadoc> {
    options.encoding = "UTF-8"
}

dependencies {
    implementation(libs.sonar.scanner.library)
    compileOnly(libs.findbugs.jsr305)
    compileOnly(libs.android.gradle)
    testImplementation(libs.kotlin.gradle)
    testImplementation(libs.android.gradle)
    testImplementation(localGroovy())
    testImplementation(libs.assertj.core)
    testImplementation(libs.jupiter.engine)
    testImplementation(libs.jupiter.params)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(platform(libs.netty.bom))
    testImplementation(libs.hamcrest.all)
    testImplementation(libs.mockito.core)
    testImplementation(libs.spock.core) {
        exclude(module = "groovy-all")
    }
    testImplementation(libs.archunit.junit5)
}

gradlePlugin {
    plugins {
        create("sonarqubePlugin") {
            id = "org.sonarqube"
            group = project.group as String
            displayName = projectTitle
            description = project.description
            implementationClass = "org.sonarqube.gradle.SonarEntryPointPlugin"
            tags.set(listOf("sonarqube", "sonar", "quality", "qa"))
            website.set(docUrl)
            vcsUrl.set(githubUrl)
        }
    }
}

license {
    header = rootProject.file("HEADER")
    mapping("java", "SLASHSTAR_STYLE")
    strictCheck = true
    exclude("**/*-version.txt")
    exclude("**/projects/*")
}

tasks.withType<LicenseCheck>().configureEach {
    exclude("**/*-version.txt")
    exclude("**/projects/*")
    exclude("**/org/sonarqube/gradle/PropertySnapshotTest/**")
    exclude("**/org/sonarqube/gradle/sonarqube-gradle-plugin-version.txt")
}

jacoco {
    toolVersion = "0.8.16"
}

tasks.jacocoTestReport {
    reports {
        xml.required.set(true)
    }
}

apply(from = "sonarqube-build.gradle.kts")

tasks.getByName("sonar").dependsOn(tasks.jacocoTestReport)

val bomFile = layout.buildDirectory.file("reports/bom.json")
tasks.cyclonedxDirectBom {
    includeConfigs.set(listOf("runtimeClasspath"))
}
tasks.cyclonedxBom {
    jsonOutput.set(bomFile)
    outputs.upToDateWhen { false }
}

val bomArtifact = artifacts.add("archives", bomFile.get().asFile) {
    type = "json"
    classifier = "cyclonedx"
    builtBy("cyclonedxBom")
}

publishing {
    publications {
        create<MavenPublication>("pluginMaven") {
            pom {
                name.set(projectTitle)
                description.set(project.description)
                url.set(docUrl)
                organization {
                    name.set("SonarSource")
                    url.set("http://www.sonarqube.org/")
                }
                licenses {
                    license {
                        name.set("GNU LPGL 3")
                        url.set("http://www.gnu.org/licenses/lgpl.txt")
                        distribution.set("repo")
                    }
                }
                scm {
                    url.set(githubUrl)
                }
                developers {
                    developer {
                        id.set("sonarsource-team")
                        name.set("SonarSource Team")
                    }
                }
            }
            artifact(bomArtifact)
        }
    }
}

tasks.register<DownloadMavenArtifactsAndPublishToGradlePluginPortal>("downloadMavenArtifactsAndPublishToGradlePluginPortal") {
    group = "publishing"
    description = "Publish the plugin (without building it) from a repox to the Gradle Plugin Portal"
    pluginConfigurationName = "sonarqubePlugin"
    // Do not publish to the Gradle Plugin Portal but to a ephemeral localhost server
    simulatePublication = "true".equals(System.getProperty("simulate-publish"))
    // Do not send a publish request to the Gradle Plugin Portal but only a validate the request
    validationOnly = "true".equals(System.getProperty("validate-publish"))
    // If it is not a simulation or a validation, only download artifacts that have been successfully released in repox
    mavenSourceRepositoryUrl = if (simulatePublication || validationOnly)
        "https://repox.jfrog.io/repox/sonarsource"
    else "https://repox.jfrog.io/artifactory/sonarsource-public-releases"
    mavenAuthorizationToken = System.getenv("ARTIFACTORY_PRIVATE_PASSWORD") ?: providers.gradleProperty("artifactoryPassword").getOrElse("")
    groupId = project.group as String
    artifactId = project.name as String
    version = project.version as String
}

artifactory {
    clientConfig.isIncludeEnvVars = true
    clientConfig.envVarsExcludePatterns =
        "*password*,*PASSWORD*,*secret*,*MAVEN_CMD_LINE_ARGS*,sun.java.command,*token*,*TOKEN*,*LOGIN*,*login*,*KEY*,*signing*"
    setContextUrl(System.getenv("ARTIFACTORY_URL"))
    publish {
        repository {
            setRepoKey(System.getenv("ARTIFACTORY_DEPLOY_REPO"))
            setUsername(System.getenv("ARTIFACTORY_DEPLOY_USERNAME"))
            setPassword(System.getenv("ARTIFACTORY_DEPLOY_PASSWORD"))
        }
        defaults {
            setProperty(
                "properties",
                mapOf(
                    "build.name" to "sonar-scanner-gradle",
                    "build.number" to System.getenv("BUILD_NUMBER"),
                    "pr.branch.target" to System.getenv("PULL_REQUEST_BRANCH_TARGET"),
                    "pr.number" to System.getenv("PULL_REQUEST_NUMBER"),
                    "vcs.branch" to System.getenv("GIT_BRANCH"),
                    "vcs.revision" to System.getenv("GIT_COMMIT"),
                    "version" to project.version as String,
                )
            )
            publications("pluginMaven")
            setPublishPom(true)
            setPublishIvy(false)
        }
    }
    clientConfig.info.buildName = "sonar-scanner-gradle"
    clientConfig.info.buildNumber = System.getenv("BUILD_NUMBER")
    // The name of this variable is important because it's used by the delivery process when extracting version from Artifactory build info.
    clientConfig.info.addEnvironmentProperty("PROJECT_VERSION", version.toString())
}

tasks.processResources {
    filesMatching("org/sonarqube/gradle/sonarqube-gradle-plugin-version.txt") {
        expand(mapOf("version" to project.version))
    }
}

signing {
    val signingKeyId: String? by project
    val signingKey: String? by project
    val signingPassword: String? by project
    useInMemoryPgpKeys(signingKeyId, signingKey, signingPassword)
    setRequired {
        doArtifactsRequireSignature()
    }
    sign(publishing.publications)
}

tasks.withType<Sign> {
    onlyIf {
        doArtifactsRequireSignature()
    }
}

tasks.named("artifactoryPublish") {
    dependsOn(tasks.withType<Sign>())
}

tasks.withType<Test>().configureEach {
    if (org.gradle.internal.os.OperatingSystem.current().isWindows) {
        doNotTrackState("JaCoCo TestKit locks test.exec on Windows: https://github.com/gradle/gradle/issues/16603")
    }
}
