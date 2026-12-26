plugins {
    id("literarylinc.android.library")
    id("literarylinc.android.hilt")
}

android {
    namespace = "com.enoch02.series"
}

dependencies {
    api(project(":core:database"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
