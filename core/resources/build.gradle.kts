plugins {
    id("literarylinc.android.library")
    id("literarylinc.android.compose")
    id("literarylinc.android.hilt")
    id("dagger.hilt.android.plugin")
}

android {
    namespace = "com.enoch02.resources"
}

dependencies {
    api("com.artifex.mupdf:fitz:1.26.2")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(project(":core:database"))
    implementation(project(":core:coverfile"))
    implementation(libs.androidx.documentfile)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    implementation(libs.androidx.ui.text.google.fonts)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.material.icons.extended)

    implementation("nl.siegmann.epublib:epublib-core:3.1") {
        exclude(group = "org.slf4j")
        exclude(group = "xmlpull")
    }
}
