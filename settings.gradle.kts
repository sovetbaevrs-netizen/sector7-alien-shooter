pluginManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.firebase")
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.google.testing")
                includeGroup("com.google.mlkit")
                includeGroup("com.google.ar")
                includeGroupAndSubgroups("com.google.gms")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.firebase")
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.google.testing")
                includeGroup("com.google.mlkit")
                includeGroup("com.google.ar")
                includeGroupAndSubgroups("com.google.gms")
            }
        }
        maven("https://ads.maven.yandex.net/") {
            content {
                includeGroup("com.yandex.android")
                includeGroupAndSubgroups("com.yandex.ads")
            }
        }
        mavenCentral()
    }
}
rootProject.name = "ROY7"
include(":app", ":interhostAds")
