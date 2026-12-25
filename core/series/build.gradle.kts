plugins {
    id("literarylinc.android.library")
}

android {
    namespace = "com.enoch02.series"
}

dependencies {
    api(project(":core:database"))
    testImplementation(libs.junit)
}
