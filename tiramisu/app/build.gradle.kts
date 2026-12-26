plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}



val engineBinary = rootDir.resolve("engine/tiramisu")
val stageBinary = rootDir.resolve("tiramisu-rs/tiramisu-root")

tasks.register<Copy>("bundleRunner") {
    from(engineBinary) { rename { "libtiramisu.so" } }
    from(stageBinary) { rename { "libtiramisu-root.so" } }
    into(layout.buildDirectory.dir("generated/jniLibs/arm64-v8a"))
}

// ---- q2 engine + frida-inject: produced by the build, never committed ----
// The Quest 2/Pro engine is compiled from the vendored kugel source
// (engine/q2/, see its README) and frida-inject is fetched from the official
// release matching the bundled frida-server. Outputs land in the same
// generated jniLibs dir as bundleRunner, so `assembleRelease` alone produces
// a complete, standalone APK.

val q2Source = rootDir.resolve("engine/q2/kugel_q2_safe.c")
val q2Out = layout.buildDirectory.file("generated/jniLibs/arm64-v8a/libtiramisu-q2.so")
val injectOut = layout.buildDirectory.file("generated/jniLibs/arm64-v8a/libfrida-inject.so")

val q2Clang: File? = run {
    val roots = mutableListOf<File>()
    System.getenv("ANDROID_NDK_HOME")?.let { roots.add(File(it)) }
    roots.add(File("C:/Program Files/Android"))
    System.getenv("LOCALAPPDATA")?.let { roots.add(File("$it/Android/Sdk/ndk")) }
    roots.add(rootDir.resolve("tools/android-sdk/ndk"))
    for (root in roots) {
        if (!root.isDirectory) continue
        val ndks = root.listFiles { f ->
            f.isDirectory && (f.name.startsWith("android-ndk") || f.name.first().isDigit())
        } ?: continue
        for (ndk in ndks.sortedByDescending { it.name }) {
            val win = ndk.resolve("toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android30-clang.cmd")
            if (win.isFile) return@run win
            val nix = ndk.resolve("toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang")
            if (nix.isFile) return@run nix
        }
    }
    null
}

tasks.register<Exec>("buildQ2Engine") {
    group = "build"
    description = "compiles the Quest 2/Pro engine from engine/q2"
    val clang = q2Clang
        ?: throw GradleException(
            "tiramisu-q2: no NDK found (looked in ANDROID_NDK_HOME, " +
                "C:/Program Files/Android, %LOCALAPPDATA%/Android/Sdk/ndk, tools/android-sdk/ndk) " +
                "- the q2 engine cannot be built without it",
        )
    inputs.file(q2Source)
    outputs.file(q2Out)
    doFirst { q2Out.get().asFile.parentFile.mkdirs() }
    val launcher = if (clang.name.endsWith(".cmd")) {
        listOf("cmd", "/c", clang.absolutePath)
    } else {
        listOf(clang.absolutePath)
    }
    commandLine(
        launcher + listOf(
            "-O2", "-Wall", "-s",
            "-o", q2Out.get().asFile.absolutePath,
            q2Source.absolutePath,
        ),
    )
}

tasks.register<Exec>("fetchFridaInject") {
    group = "build"
    description = "fetches frida-inject matching the bundled frida-server"
    outputs.file(injectOut)
    commandLine(
        "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
        "-File", rootDir.resolve("tools/fetch-frida-inject.ps1").absolutePath,
        "-Out", injectOut.get().asFile.absolutePath,
    )
}

android {
    namespace = "tir.am"
    compileSdk = 34

    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("generated/jniLibs"))

    defaultConfig {
        applicationId = "tir.am.isu"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {


            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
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

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")



        jniLibs.useLegacyPackaging = true
    }
}

tasks.named("preBuild") {
    if (engineBinary.exists()) dependsOn("bundleRunner")
    dependsOn("buildQ2Engine", "fetchFridaInject")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
}
