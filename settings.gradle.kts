// 海外仓库直连不稳定时优先走国内镜像（阿里云），官方仓库作为兜底。
pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "v2ex-native"

// 纯 JVM 模块：数据模型，不依赖 Android Framework
include(":core:model")

// Android 库模块：V2EX 抓取/解析/登录态/存储
include(":core:data")

// Android 应用（壳层 + Compose UI）
include(":app")