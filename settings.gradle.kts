pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Guardian"
// :app is the unified Guardian app (Parent + Child modes in one APK).
// :app-parent / :app-child are legacy folders kept for reference only —
// deliberately NOT included, so Gradle/CI never configures or builds
// them (CI builds :core + :app only). This also keeps builds faster.
include(":core", ":app")
