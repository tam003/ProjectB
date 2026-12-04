import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "vn.projectb.data"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    // MigrationTestHelper đọc schema đã xuất (schemas/<lớp CSDL>/<phiên bản>.json) như asset của test.
    sourceSets {
        getByName("test").assets.srcDir("$projectDir/schemas")
    }
}

// KSP xuất schema vào schemas/ không qua output mặc định của task asset nên phải nối phụ thuộc rõ để lần chạy đầu đã đóng gói 2.json.
tasks.matching { it.name == "mergeDebugUnitTestAssets" }.configureEach { dependsOn("kspDebugKotlin") }
tasks.matching { it.name == "mergeReleaseUnitTestAssets" }.configureEach { dependsOn("kspReleaseKotlin") }

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Xuất schema Room để kiểm thử migration v1→v2 sau này; file JSON được commit.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":core:vietnamese"))
    api(project(":core:suggest"))
    api(project(":core:network"))
    api(libs.kotlinx.coroutines.core)
    api(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.ktor.client.mock)
}
