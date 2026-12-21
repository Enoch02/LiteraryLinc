plugins {
    id("literarylinc.android.library")
    id("literarylinc.android.hilt")
}

android {
    namespace = "com.enoch02.coverfiles"
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    implementation(libs.compressor)
}
