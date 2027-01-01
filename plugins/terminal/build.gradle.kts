plugins {
    id("rikkahub.android.library")
}

android {
    namespace = "heizige.kk.khatkit.plugins.terminal"
    defaultConfig { minSdk = 26 }
}

dependencies {
    implementation(project(":common"))
    implementation(libs.termux.terminal.view)
}

tasks.register("printReleaseRuntimeClasspath") {
    // Use AGP's Kotlin-compatible D8; the SDK build-tools copy can lag behind Kotlin.
    val d8 = File(Class.forName("com.android.tools.r8.D8").protectionDomain.codeSource.location.toURI())
    inputs.file(d8).withPropertyName("d8")
    val pluginClasspath = configurations.getByName("releaseRuntimeClasspath")
        .incoming.artifactView { lenient(true) }.files
    inputs.files(pluginClasspath).withPropertyName("pluginClasspath")
    doLast {
        println("D8=${d8.absolutePath}")
        inputs.files.files.map { it.absolutePath }.sorted().forEach(::println)
    }
}
