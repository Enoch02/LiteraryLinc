plugins {
    id("literarylinc.android.library")
    id("literarylinc.android.compose")
    id("literarylinc.android.hilt")
    id("dagger.hilt.android.plugin")
}

android {
    namespace = "com.enoch02.resources"

    testOptions {
        unitTests.all {
            // slf4j-android logs through android.util.Log, which is unavailable in local JVM tests.
            it.systemProperty(
                "slf4j.provider",
                "org.slf4j.helpers.NOP_FallbackServiceProvider"
            )
        }
    }
}

dependencies {
    api(libs.mupdf.fitz)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.commons.compress)
    implementation(libs.junrar)
    implementation(libs.slf4j.android)
    implementation(project(":core:database"))
    implementation(project(":core:series"))
    implementation(project(":core:coverfile"))
    implementation(project(":core:settings"))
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
