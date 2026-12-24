plugins {
    id("literarylinc.android.application")
    id("literarylinc.android.compose")
    id("literarylinc.android.hilt")
    id("dagger.hilt.android.plugin")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutLibraries)
}

base {
    archivesName.set("Literarylinc")
}

android {
    namespace = "com.enoch02.literarylinc"

    defaultConfig {
        applicationId = "com.enoch02.literarylinc"
        versionCode = 14
        versionName = "0.0.14"

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "LiteraryLinc Debug")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
}

dependencies {
    api(project(":document-viewer"))

    implementation(project(":features:booklist"))
    implementation(project(":features:modifybook"))
    implementation(project(":features:bookdetail"))
    implementation(project(":features:more"))
    implementation(project(":features:stats"))
    implementation(project(":features:reader"))
    implementation(project(":core:database"))
    implementation(project(":core:settings"))
    implementation(project(":core:resources"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)

    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.ui.text.google.fonts)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.core.splashscreen)
}
