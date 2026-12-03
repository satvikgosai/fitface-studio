plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "dev.fitface.studio.core.model"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    // ChangelogFormatTest reads the real file; declared as an input so editing it reruns the test.
    val changelog = rootProject.file("CHANGELOG.md")
    inputs.file(changelog).withPropertyName("changelog").withPathSensitivity(PathSensitivity.NONE)
    systemProperty("fit3.changelog", changelog.absolutePath)
}
