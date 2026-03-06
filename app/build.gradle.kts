// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.play.publisher)
}

/* ── Rust cross-compilation for wc-api ─────────────────────── */

val buildRustLib by tasks.registering(Exec::class) {
    description = "Cross-compile wc-api for all Android ABIs"
    group = "build"

    val ndkHome = System.getenv("ANDROID_NDK_HOME") ?: "/opt/android-sdk/ndk/27.0.12077973"
    val ndkToolchain = "$ndkHome/toolchains/llvm/prebuilt/linux-x86_64/bin"
    val wcApi = rootProject.projectDir.resolve("wc-api")
    val jniLibs = projectDir.resolve("src/main/jniLibs")

    inputs.dir(wcApi.resolve("src"))
    inputs.file(wcApi.resolve("Cargo.toml"))
    outputs.dir(jniLibs)
    outputs.file(wcApi.resolve("wc-api.h"))

    workingDir = wcApi
    executable = "bash"
    args("-c", """
        set -e
        NDK=$ndkToolchain
        JNILIBS=${jniLibs.absolutePath}
        rustup target add aarch64-linux-android x86_64-linux-android
        export RUSTFLAGS="--remap-path-prefix=${'$'}(pwd)=/build --remap-path-prefix=${'$'}{CARGO_HOME:-${'$'}HOME/.cargo}=/cargo --remap-path-prefix=${'$'}(rustc --print sysroot)=/rustc -C codegen-units=1"

        # aarch64
        CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=${'$'}NDK/aarch64-linux-android31-clang \
        CC_aarch64_linux_android=${'$'}NDK/aarch64-linux-android31-clang \
        AR_aarch64_linux_android=${'$'}NDK/llvm-ar \
        cargo build --release --target aarch64-linux-android

        mkdir -p ${'$'}JNILIBS/arm64-v8a
        cp target/aarch64-linux-android/release/libwc_api.a ${'$'}JNILIBS/arm64-v8a/

        # x86_64
        CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER=${'$'}NDK/x86_64-linux-android31-clang \
        CC_x86_64_linux_android=${'$'}NDK/x86_64-linux-android31-clang \
        AR_x86_64_linux_android=${'$'}NDK/llvm-ar \
        cargo build --release --target x86_64-linux-android

        mkdir -p ${'$'}JNILIBS/x86_64
        cp target/x86_64-linux-android/release/libwc_api.a ${'$'}JNILIBS/x86_64/
    """.trimIndent())
}

// Wire: cargo build runs before CMake and jniLib merging
tasks.matching {
    it.name.startsWith("configureCMake") ||
    (it.name.startsWith("merge") && it.name.contains("JniLib"))
}.configureEach {
    dependsOn(buildRustLib)
}

/* ── Version from git tag (e.g. "0.1.0" → versionCode 100) ── */

val ciTag = providers.environmentVariable("CI_COMMIT_TAG").orNull

val gitTag = if (!ciTag.isNullOrEmpty()) {
    ciTag
} else {
    val result = providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    result.ifEmpty { "0.0.1" }
}
val versionParts = gitTag.split(".")
val computedVersionCode = versionParts[0].toInt() * 10000 +
        versionParts[1].toInt() * 100 +
        versionParts[2].toInt()

android {
    namespace = "com.slanttech.warecache"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.slanttech.warecache"
        minSdk = 31
        targetSdk = 36
        versionCode = computedVersionCode
        versionName = gitTag
        setProperty("archivesBaseName", "warecache")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                cppFlags += ""
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        val ksFile = System.getenv("KEYSTORE_FILE")
        if (ksFile != null) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("KEY_ALIAS") ?: ""
                keyPassword = System.getenv("KEY_PASSWORD") ?: ""
            }
        }
    }

    flavorDimensions += "scanner"
    productFlavors {
        create("google") { dimension = "scanner" }
        create("fdroid") { dimension = "scanner" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (System.getenv("KEYSTORE_FILE") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            externalNativeBuild {
                cmake {
                    arguments += "-DCMAKE_BUILD_TYPE=Release"
                }
            }
        }
        debug {
            isMinifyEnabled = false
            externalNativeBuild {
                cmake {
                    arguments += "-DCMAKE_BUILD_TYPE=RelWithDebInfo"
                }
            }
        }
    }

    testOptions {
        managedDevices {
            localDevices {
                create("api31") {
                    device = "Pixel 2"
                    apiLevel = 31
                    systemImageSource = "aosp-atd"
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    /* Disable baseline-profile compilation for fdroid — the binary .prof/.profm
       output is non-deterministic and breaks F-Droid reproducible-build verification. */
    project.tasks.configureEach {
        if (name == "compileFdroidReleaseArtProfile" || name == "compileFdroidDebugArtProfile") {
            enabled = false
        }
    }

    applicationVariants.all {
        val suffix = if (buildType.name == "debug") "-debug" else ""
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                .outputFileName = "warecache-${flavorName}${suffix}.apk"
        }
    }
}

/* ── Copy fastlane changelog → GPP release-notes ─────────── */

val copyChangelogForPlay by tasks.registering {
    description = "Copy fastlane changelog to GPP release-notes for all tracks"
    group = "publishing"

    val changelogFile = rootProject.file(
        "fastlane/metadata/android/en-US/changelogs/$computedVersionCode.txt"
    )
    val outDir = layout.projectDirectory.dir("src/main/play/release-notes/en-US")

    doLast {
        if (!changelogFile.exists()) return@doLast
        val dest = outDir.asFile
        dest.mkdirs()
        listOf("default", "internal", "beta", "production").forEach { track ->
            changelogFile.copyTo(dest.resolve("$track.txt"), overwrite = true)
        }
    }
}

tasks.matching { it.name.startsWith("publish") || it.name.startsWith("promote") }.configureEach {
    dependsOn(copyChangelogForPlay)
}

play {
    serviceAccountCredentials.set(
        file(System.getenv("PLAY_SERVICE_ACCOUNT") ?: "/dev/null")
    )
    track.set(
        providers.gradleProperty("play.track").getOrElse("internal")
    )
    defaultToAppBundles.set(true)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    "googleImplementation"(libs.mlkit.barcode)
    "fdroidImplementation"(libs.zxing.cpp)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.security.crypto)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.junit)
}
