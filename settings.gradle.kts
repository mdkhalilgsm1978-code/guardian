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
// :app-parent / :app-child are legacy modules kept for reference; CI builds :app only.
include(":core", ":app", ":app-parent", ":app-child")
