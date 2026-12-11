import org.gradle.api.tasks.testing.Test
import java.io.File
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("rikkahub.android.library")
    alias(libs.plugins.kotlin.serialization)
}

val verifyBaseRuntime by tasks.registering(Exec::class) {
    commandLine("python3", rootProject.file(".github/scripts/verify-no-bundled-lua.py"))
    inputs.dir(layout.projectDirectory.dir("src/main/jniLibs"))
    inputs.file(rootProject.file(".github/scripts/verify-no-bundled-lua.py"))
}
tasks.named("preBuild").configure { dependsOn(verifyBaseRuntime) }

android {
    namespace = "heizige.kk.khatkit"

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    testOptions {
        // JVM 单测跑的是 android.jar 桩：UiBridgeHost / HostBridgeImpl 的 ui 交互路径会
        // Log.i（仅调试追踪，无业务分支），未 mock 时桩会抛 RuntimeException 打断协程。
        // 让桩返回默认值，测试仍按真实断言校验行为；真机日志不受影响。
        unitTests.isReturnDefaultValues = true
    }



    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions.optIn.add("kotlin.uuid.ExperimentalUuidApi")
        compilerOptions.optIn.add("kotlin.time.ExperimentalTime")
        compilerOptions.optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
    }
}

tasks.withType<Test>().configureEach {
    System.getenv("KHATKIT_NATIVE_LIB")?.let {
        systemProperty("khatkit.native.path", it)
        // EngineFactory checks loadLibrary too, not only the test's explicit System.load.
        systemProperty("java.library.path",
            file(it).absoluteFile.parent + File.pathSeparator + System.getProperty("java.library.path", ""))
    }
    System.getenv("KHATKIT_LUA_NATIVE_LIB")?.let {
        systemProperty("khatkit.lua.native.path", it)
    }
    listOf("KHATKIT_NATIVE_LIB", "KHATKIT_LUA_NATIVE_LIB").forEach { variable ->
        System.getenv(variable)?.let { inputs.file(it).withPropertyName(variable) }
    }
    // BridgeApiDocTest 校验 docs/script-api-reference.md，把 docs 目录登记为输入：
    // 文档或接口代码变了就重跑，防止接口清单悄悄漂移。
    inputs.dir(layout.projectDirectory.dir("../docs"))
        .withPropertyName("docsDir")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    // 卡片 manifest / 校验 / 词表：纯 JVM，独立成模块供卡片仓库 CI 复用
    api(project(":card-validator"))

    implementation(project(":common"))

    // Compose 已迁至 :khatkit-ui（多风格 UI 组件库）
    implementation(libs.androidx.core.ktx)

    // Bridge implementations: Shizuku (L1)
    //
    // PDF 能力已剥离到 imageToolbox 依赖包（见 docs/dependency-system.md）：卡片声明
    // requires.dependencies 后由宿主下载 dex 包加载，APK 不再内置 pdfbox。
    // 代价是 PDF 编辑改为 PdfRenderer 光栅化重建（文字不可选中），且无法合并加密 PDF。
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // OCR: ML Kit 中文文字识别（模型随包，无需 GMS）
    // OCR1：ML Kit 已迁到 plugins/ocr-mlkit 插件模块，基础包不再依赖

    // store.sql：卡片自己的 SQLite 库（androidx.sqlite，Room 底层同一引擎）。
    // 刻意不引 Room：卡片要运行期 CREATE TABLE，注解处理器帮不上忙（决策见 docs/bridge-expansion-spec.md T2.1）。
    implementation(libs.androidx.sqlite)

    // Networking: Ktor client only, deliberately not OkHttp
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.bundles.ktor.client.json)

    // kotlinx
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
