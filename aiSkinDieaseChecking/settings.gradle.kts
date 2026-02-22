pluginManagement {
    repositories {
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
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // ✅ 阿里云镜像（优先下载，解决国内网络问题）
//        maven { url = uri("https://maven.aliyun.com/repository/maven-central") }
//        maven { url = uri("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/") }
//        maven { url = uri("https://maven.tuna.tsinghua.edu.cn/maven2/") }
        maven { url = uri("https://repo.huaweicloud.com/repository/maven/") }
        mavenCentral()
    }
}

rootProject.name = "skindiagnosis"
include(":app")
 