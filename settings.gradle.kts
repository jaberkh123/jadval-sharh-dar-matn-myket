pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    // v2.7: آینه‌های Maven Central (علی‌بابا / تنسنت / هوآوی) — Central گاهی 429 می‌دهد؛
    // این آینه‌ها همان محتوای Central را پایدارتر می‌دهند (در ایران هم سریع‌ترند)
    maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
    maven("https://repo.huaweicloud.com/repository/maven/")
    maven("https://maven.aliyun.com/repository/public")
    mavenCentral()
    gradlePluginPortal()
  }
}

// v2.7: پلاگین foojay حذف شد — فقط برای دانلود خودکار JDK است و به بیلدِ این اپ
// ربطی ندارد و در بعضی شبکه‌ها artifact آن در دسترس نیست و کل رزولوشن را متوقف می‌کرد.

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // آینه‌های Maven Central — قبل از خودِ Central تا خطای 429 موقتی رد شود
    maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
    maven("https://repo.huaweicloud.com/repository/maven/")
    maven("https://maven.aliyun.com/repository/public")
    mavenCentral()
    // v2.7: مخزن JitPack برای SDK رسمیِ پرداخت درون‌برنامه‌ای کافه‌بازار (Poolakey)
    maven("https://jitpack.io")
  }
}

rootProject.name = "JadvalSharhDarMatnMyket"
include(":app")
