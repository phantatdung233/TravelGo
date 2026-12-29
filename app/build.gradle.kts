plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val googleServicesFile = layout.projectDirectory.file("google-services.json").asFile
if (googleServicesFile.isFile && googleServicesFile.readText().contains("\"project_info\"")) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.example.travelgo"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.travelgo"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        create("spikeBenchmark") {
            initWith(getByName("debug"))
            isDebuggable = false
            applicationIdSuffix = ".benchmark"
            matchingFallbacks += listOf("debug")
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    sourceSets.getByName("spikeBenchmark") {
        kotlin.directories += "src/debug/java"
        manifest.srcFile("src/debug/AndroidManifest.xml")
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
    description = "Checks that domain sources are independent of Android and the data and UI layers"

    val domainDir = layout.projectDirectory.dir("src/main/java/com/example/travelgo/domain")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(domainDir).optional(true)

    doLast {
        val dirFile = domainDir.asFile
        if (!dirFile.exists()) {
            throw GradleException("Missing domain package directory: ${dirFile.path}")
        }
        val blockComment = Regex("""/\*[\s\S]*?\*/""")
        val lineComment = Regex("""//.*$""", RegexOption.MULTILINE)
        val stringLiteral = Regex(""""(?:\\.|[^"\\])*"""")
        val forbiddenReference = Regex("""\b(?:androidx?|com\.example\.travelgo\.(?:data|ui))\.(?:[A-Za-z_]\w*|\*)""")
        val violations = mutableListOf<String>()

        dirFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot {
                it.relativeTo(moduleDir).invariantSeparatorsPath ==
                    "src/main/java/com/example/travelgo/ui/theme/Color.kt"
            }
            .sortedBy { it.path }
            .forEach { file ->
                val raw = file.readText()
                // Thay nội dung comment và chuỗi bằng khoảng trắng nhưng giữ nguyên dấu xuống dòng để báo đúng số dòng
                val stripped = raw
                    .replace(blockComment) { m -> m.value.map { if (it == '\n') '\n' else ' ' }.joinToString("") }
                    .replace(lineComment) { "" }
                    .replace(stringLiteral) { m -> "\"${" ".repeat((m.value.length - 2).coerceAtLeast(0))}\"" }

                val rawLines = raw.lines()
                stripped.lines().forEachIndexed { index, cleanLine ->
                    if (forbiddenReference.containsMatchIn(cleanLine)) {
                        val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                        violations += "$rel:${index + 1}: ${rawLines.getOrElse(index) { cleanLine }.trim()}"
                    }
                }
            }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Domain must not reference android, androidx, or TravelGo data/UI packages:\n" +
                    violations.joinToString("\n") { "  - $it" }
            )
        }
    }
}

val verifyUiAntiSlop = tasks.register("verifyUiAntiSlop") {
    group = "verification"
    description = "Fails if Compose UI code hardcodes hex colors or decorative gradients (DESIGN.md anti-slop)"

    val uiDir = layout.projectDirectory.dir("src/main/java/com/example/travelgo/ui")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(uiDir).optional(true)

    doLast {
        val dirFile = uiDir.asFile
        if (!dirFile.exists()) return@doLast

        val blockComment = Regex("""/\*[\s\S]*?\*/""")
        val lineComment = Regex("""//.*$""", RegexOption.MULTILINE)
        val forbiddenSlop = Regex(
            """\bColor\s*\(\s*0x|\bparseColor\s*\(|\bBrush\s*\.\s*(linear|radial|sweep|horizontal|vertical)Gradient\b""",
            RegexOption.MULTILINE
        )
        val violations = mutableListOf<String>()

        dirFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot {
                it.relativeTo(moduleDir).invariantSeparatorsPath ==
                    "src/main/java/com/example/travelgo/ui/theme/Color.kt"
            }
            .sortedBy { it.path }
            .forEach { file ->
                val raw = file.readText()
                val stripped = raw
                    .replace(blockComment) { m -> m.value.map { if (it == '\n') '\n' else ' ' }.joinToString("") }
                    .replace(lineComment) { "" }

                val rawLines = raw.lines()
                stripped.lines().forEachIndexed { index, cleanLine ->
                    if (forbiddenSlop.containsMatchIn(cleanLine)) {
                        val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                        violations += "$rel:${index + 1}: ${rawLines.getOrElse(index) { cleanLine }.trim()}"
                    }
                }
            }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "UI anti-slop check failed (see DESIGN.md — use MaterialTheme.colorScheme tokens, no hex colors or gradients):\n" +
                    violations.joinToString("\n") { "  - $it" }
            )
        }
    }
}

tasks.named("check") {
    dependsOn(verifyDomainPurity, verifyUiAntiSlop)
}

dependencies {
    implementation(libs.androidx.lifecycle.viewmodel.compose)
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

    implementation(libs.osmdroid.android)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
