plugins {
    id("literarylinc.android.library")
    id("literarylinc.android.compose")
    id("literarylinc.android.hilt")
}

android {
    namespace = "com.enoch02.reader"
}

dependencies {
    api(project(":document-viewer"))
    implementation(project(":core:coverfile"))
    implementation(project(":core:database"))
    implementation(project(":core:series"))
    implementation(project(":core:resources"))
    implementation(project(":core:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material.android)
    implementation(libs.androidx.documentfile)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.coil.compose)
    implementation("nl.siegmann.epublib:epublib-core:3.1") {
        exclude(group = "org.slf4j")
        exclude(group = "xmlpull")
    }
    implementation(libs.slf4j.android)
    implementation(libs.core)
}
