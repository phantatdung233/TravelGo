plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.travelgo"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.travelgo"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

val verifyDomainPurity = tasks.register("verifyDomainPurity") {
    group = "verification"
    description = "Fails if any Kotlin source in com.example.travelgo.domain references android.*"

    val domainDir = layout.projectDirectory.dir("src/main/java/com/example/travelgo/domain")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(domainDir).optional(true)

    doLast {
        val dirFile = domainDir.asFile
        if (!dirFile.exists()) {
            throw GradleException("Missing domain package directory: ${dirFile.path}")
        }
        val forbiddenAndroidRef = Regex("""^\s*import\s+android\.|\bandroid\.[A-Za-z_]\w*\.""")
        val violations = mutableListOf<String>()

        dirFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    val codePart = line.substringBefore("//")
                    if (forbiddenAndroidRef.containsMatchIn(codePart)) {
                        val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                        violations += "$rel:${index + 1}: ${line.trim()}"
                    }
                }
            }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Domain layer must remain pure Kotlin (no android.* references):\n" +
                    violations.joinToString("\n") { "  - $it" }
            )
        }
    }
}

tasks.named("check") {
    dependsOn(verifyDomainPurity)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.storage)
    implementation(libs.firebase.firestore)

    // Khai báo cả hai thư viện bản đồ để spike ở TASK-03 và chốt trong ADR-0008
    implementation(libs.maplibre.android.sdk)
    implementation(libs.osmdroid.android)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
