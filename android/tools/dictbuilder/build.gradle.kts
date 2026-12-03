import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("vn.projectb.dictbuilder.MainKt")
    // Bảng bigram của 300 nghìn câu tiếng Việt cần vài trăm MB.
    applicationDefaultJvmArgs = listOf("-Xmx3g")
}

dependencies {
    implementation(project(":core:suggest"))
    implementation(project(":core:vietnamese"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}
