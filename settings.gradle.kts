pluginManagement {
  repositories {
    maven("https://repo.huaweicloud.com/repository/maven")
    maven("https://repo.huaweicloud.com/repository/maven")
    maven("https://plugins.gradle.org/m2")
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    maven("https://repo.huaweicloud.com/repository/maven")
    maven("https://repo.huaweicloud.com/repository/maven")
    google()
    mavenCentral()
    maven { url = uri("https://jitpack.io") } // پرداخت درون‌برنامه‌ای بازار (Poolakey)
  }
}

rootProject.name = "JadvalSharhDarMatn"
include(":app")
