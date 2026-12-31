import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

fun loadOptionalProperties(fileName: String): Properties = Properties().apply {
    val content = providers.fileContents(
        rootProject.layout.projectDirectory.file(fileName)
    ).asText.orNull
    if (content != null) {
        content.reader().use { load(it) }
    }
}

val localProps = loadOptionalProperties("local.properties")
val keystoreProps = loadOptionalProperties("keystore.properties")

fun resolveConfigProperty(
    gradleProperty: String,
    envVar: String = gradleProperty,
    fallbackProps: Properties? = null,
    fallbackKey: String? = null
): String? =
    providers.gradleProperty(gradleProperty).orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: providers.environmentVariable(envVar).orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: fallbackKey?.let { key ->
            fallbackProps?.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
        }

val explicitApiBaseUrl: String? = resolveConfigProperty(
    gradleProperty = "TRAVELGO_API_BASE_URL",
    envVar = "TRAVELGO_API_BASE_URL"
)
val localPropsApiBaseUrl: String? = localProps.getProperty("api.base.url")
    ?.trim()
    ?.takeIf { it.isNotEmpty() }

val debugApiBaseUrl: String = explicitApiBaseUrl
    ?: localPropsApiBaseUrl
    ?: "http://10.0.2.2:3001"

// Never leak cleartext local.properties (e.g. http://192.168.x.x:3001) into Release builds.
// Only pass local.properties api.base.url to Release when it uses HTTPS.
val releaseApiBaseUrl: String = explicitApiBaseUrl
    ?: localPropsApiBaseUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    ?: "https://api.travelgo.app"

val configuredVersionCode: Int = resolveConfigProperty(
    gradleProperty = "TRAVELGO_VERSION_CODE",
    envVar = "TRAVELGO_VERSION_CODE"
)?.let { raw ->
    raw.toIntOrNull()?.takeIf { it > 0 }
        ?: throw GradleException("TRAVELGO_VERSION_CODE must be a positive integer, got '$raw'")
} ?: 1

val configuredVersionName: String = resolveConfigProperty(
    gradleProperty = "TRAVELGO_VERSION_NAME",
    envVar = "TRAVELGO_VERSION_NAME"
) ?: "1.0.0"

val releaseKeystoreFilePath: String? = resolveConfigProperty(
    gradleProperty = "TRAVELGO_KEYSTORE_FILE",
    envVar = "TRAVELGO_KEYSTORE_FILE",
    fallbackProps = keystoreProps,
    fallbackKey = "storeFile"
)
val releaseKeystorePassword: String? = resolveConfigProperty(
    gradleProperty = "TRAVELGO_KEYSTORE_PASSWORD",
    envVar = "TRAVELGO_KEYSTORE_PASSWORD",
    fallbackProps = keystoreProps,
    fallbackKey = "storePassword"
)
val releaseKeyAlias: String? = resolveConfigProperty(
    gradleProperty = "TRAVELGO_KEY_ALIAS",
    envVar = "TRAVELGO_KEY_ALIAS",
    fallbackProps = keystoreProps,
    fallbackKey = "keyAlias"
)
val releaseKeyPassword: String? = resolveConfigProperty(
    gradleProperty = "TRAVELGO_KEY_PASSWORD",
    envVar = "TRAVELGO_KEY_PASSWORD",
    fallbackProps = keystoreProps,
    fallbackKey = "keyPassword"
)

fun expandUserHome(rawPath: String): String = when {
    rawPath == "~" -> System.getProperty("user.home")
    rawPath.startsWith("~/") -> "${System.getProperty("user.home")}/${rawPath.removePrefix("~/")}"
    else -> rawPath
}

val signingInputs = linkedMapOf(
    "TRAVELGO_KEYSTORE_FILE (storeFile)" to releaseKeystoreFilePath,
    "TRAVELGO_KEYSTORE_PASSWORD (storePassword)" to releaseKeystorePassword,
    "TRAVELGO_KEY_ALIAS (keyAlias)" to releaseKeyAlias,
    "TRAVELGO_KEY_PASSWORD (keyPassword)" to releaseKeyPassword
)
val configuredSigningCount = signingInputs.values.count { it != null }
if (configuredSigningCount in 1..3) {
    val missing = signingInputs.filterValues { it == null }.keys.joinToString(", ")
    throw GradleException(
        "Incomplete Android release signing configuration ($configuredSigningCount/4 set). " +
            "Missing: $missing. Configure all 4 signing properties or omit all 4 for an unsigned build."
    )
}

val resolvedReleaseKeystoreFile = releaseKeystoreFilePath?.let { rawPath ->
    val expandedPath = expandUserHome(rawPath)
    val file = rootProject.file(expandedPath)
    if (!file.isFile) {
        throw GradleException(
            "Configured Android release keystore file does not exist: ${file.absolutePath} (from '$rawPath')"
        )
    }
    file
}
val hasReleaseSigningConfig: Boolean = configuredSigningCount == 4 && resolvedReleaseKeystoreFile != null

fun String.toBuildConfigStringLiteral(): String {
    val normalized = trim().trimEnd('/')
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
    return "\"$normalized\""
}

android {
    namespace = "com.travelgo.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.travelgo.app"
        minSdk = 26
        targetSdk = 37
        versionCode = configuredVersionCode
        versionName = configuredVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (hasReleaseSigningConfig) {
        signingConfigs {
            create("release") {
                storeFile = resolvedReleaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", debugApiBaseUrl.toBuildConfigStringLiteral())
        }
        release {
            buildConfigField("String", "API_BASE_URL", releaseApiBaseUrl.toBuildConfigStringLiteral())
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                listOf("TRAVELGO_LIVE_BACKEND_URL", "TRAVELGO_LIVE_ADMIN_TOKEN").forEach { key ->
                    providers.systemProperty(key).orNull?.let { value ->
                        test.systemProperty(key, value)
                    }
                }
            }
        }
    }
}

object KotlinSourceStripper {
    fun strip(raw: String, stripStrings: Boolean = true): String {
        val out = StringBuilder(raw.length)
        var i = 0
        val n = raw.length
        while (i < n) {
            val c = raw[i]
            val next = if (i + 1 < n) raw[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    i += 2
                    while (i < n && raw[i] != '\n') i++
                }
                c == '/' && next == '*' -> {
                    var depth = 1
                    out.append("  ")
                    i += 2
                    while (i < n && depth > 0) {
                        val ch = raw[i]
                        val nx = if (i + 1 < n) raw[i + 1] else '\u0000'
                        if (ch == '/' && nx == '*') {
                            depth++
                            out.append("  ")
                            i += 2
                        } else if (ch == '*' && nx == '/') {
                            depth--
                            out.append("  ")
                            i += 2
                        } else {
                            out.append(if (ch == '\n') '\n' else ' ')
                            i++
                        }
                    }
                }
                stripStrings && c == '"' && i + 2 < n && raw[i + 1] == '"' && raw[i + 2] == '"' -> {
                    out.append("\"\"\"")
                    i += 3
                    while (i < n) {
                        if (raw[i] == '"' && i + 2 < n && raw[i + 1] == '"' && raw[i + 2] == '"') {
                            out.append("\"\"\"")
                            i += 3
                            break
                        }
                        out.append(if (raw[i] == '\n') '\n' else ' ')
                        i++
                    }
                }
                stripStrings && c == '"' -> {
                    out.append('"')
                    i++
                    while (i < n) {
                        val ch = raw[i]
                        if (ch == '\\' && i + 1 < n) {
                            out.append(if (raw[i + 1] == '\n') " \n" else "  ")
                            i += 2
                        } else if (ch == '"') {
                            out.append('"')
                            i++
                            break
                        } else {
                            out.append(if (ch == '\n') '\n' else ' ')
                            i++
                        }
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }
}

val verifyDomainPurity = tasks.register("verifyDomainPurity") {
    group = "verification"
    description = "Checks that domain and core model sources are independent of Android, DI frameworks, and data/UI/navigation layers"

    val srcRoot = layout.projectDirectory.dir("src/main/java/com/travelgo/app")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(srcRoot)

    doLast {
        val rootFile = srcRoot.asFile
        if (!rootFile.exists()) {
            throw GradleException("Missing source root directory: ${rootFile.path}")
        }
        val forbiddenReference = Regex(
            """\b(?:androidx?|dagger|javax\.inject|jakarta\.inject|com\.travelgo\.app\.navigation|com\.travelgo\.app\.core\.(?:baseline|database|location|designsystem|di)|com\.travelgo\.app\.feature\.[a-z0-9_]+\.(?:data|ui|di))\.(?:[A-Za-z_]\w*|\*)"""
        )
        val forbiddenCoreFeatureRef = Regex("""\bcom\.travelgo\.app\.feature\.(?:[A-Za-z_]\w*|\*)""")
        val violations = mutableListOf<String>()

        val domainFiles = rootFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val rel = file.relativeTo(rootFile).invariantSeparatorsPath
                rel.startsWith("core/model/") || rel.startsWith("core/domain/") || rel.contains("/domain/")
            }
            .sortedBy { it.path }
            .toList()

        if (domainFiles.isEmpty()) {
            throw GradleException("No domain or core/model Kotlin files found under ${rootFile.path}")
        }

        domainFiles.forEach { file ->
            val relFromRoot = file.relativeTo(rootFile).invariantSeparatorsPath
            val isCorePackage = relFromRoot.startsWith("core/")
            val raw = file.readText()
            val stripped = KotlinSourceStripper.strip(raw, stripStrings = true)

            val rawLines = raw.lines()
            stripped.lines().forEachIndexed { index, cleanLine ->
                val hasViolation = forbiddenReference.containsMatchIn(cleanLine) ||
                    (isCorePackage && forbiddenCoreFeatureRef.containsMatchIn(cleanLine))
                if (hasViolation) {
                    val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                    violations += "$rel:${index + 1}: ${rawLines.getOrElse(index) { cleanLine }.trim()}"
                }
            }
        }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Domain/model sources must not reference android, androidx, DI frameworks, or data/UI/navigation layers:\n" +
                    violations.joinToString("\n") { "  - $it" }
            )
        }
    }
}

val verifyUiAntiSlop = tasks.register("verifyUiAntiSlop") {
    group = "verification"
    description = "Fails if Compose UI code hardcodes hex colors or decorative gradients (DESIGN.md anti-slop)"

    val srcRoot = layout.projectDirectory.dir("src/main/java/com/travelgo/app")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(srcRoot)

    doLast {
        val rootFile = srcRoot.asFile
        if (!rootFile.exists()) {
            throw GradleException("Missing source root directory: ${rootFile.path}")
        }

        val forbiddenSlop = Regex(
            """\bColor\s*\(\s*0x|\bparseColor\s*\(|\bBrush\s*\.\s*(linear|radial|sweep|horizontal|vertical)Gradient\b""",
            RegexOption.MULTILINE
        )
        val violations = mutableListOf<String>()

        val uiFiles = rootFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val rel = file.relativeTo(rootFile).invariantSeparatorsPath
                rel.startsWith("navigation/") || rel.startsWith("core/designsystem/") || rel.contains("/ui/")
            }
            .filterNot {
                it.relativeTo(moduleDir).invariantSeparatorsPath ==
                    "src/main/java/com/travelgo/app/core/designsystem/theme/Color.kt"
            }
            .sortedBy { it.path }
            .toList()

        if (uiFiles.isEmpty()) {
            throw GradleException("No UI Kotlin files found under ${rootFile.path}")
        }

        uiFiles.forEach { file ->
            val raw = file.readText()
            val stripped = KotlinSourceStripper.strip(raw, stripStrings = false)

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

val verifyFeatureIsolation = tasks.register("verifyFeatureIsolation") {
    group = "verification"
    description = "Ensures no feature references sibling features and no core package references feature or navigation packages"

    val srcRoot = layout.projectDirectory.dir("src/main/java/com/travelgo/app")
    val moduleDir = layout.projectDirectory.asFile
    inputs.dir(srcRoot)

    doLast {
        val rootFile = srcRoot.asFile
        val featureDir = rootFile.resolve("feature")
        val coreDir = rootFile.resolve("core")
        if (!featureDir.exists()) {
            throw GradleException("Missing feature package directory: ${featureDir.path}")
        }
        if (!coreDir.exists()) {
            throw GradleException("Missing core package directory: ${coreDir.path}")
        }

        val featureReference = Regex("""\bcom\.travelgo\.app\.feature\.([a-z0-9_]+)\b""")
        val forbiddenCoreReference = Regex("""\bcom\.travelgo\.app\.(?:feature|navigation)\.(?:[A-Za-z_]\w*|\*)""")
        val violations = mutableListOf<String>()

        val featureFiles = featureDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        if (featureFiles.isEmpty()) {
            throw GradleException("No feature Kotlin files found under ${featureDir.path}")
        }

        featureFiles.forEach { file ->
            val relFromFeature = file.relativeTo(featureDir).invariantSeparatorsPath
            val ownFeature = relFromFeature.substringBefore('/')
            val raw = file.readText()
            val stripped = KotlinSourceStripper.strip(raw, stripStrings = true)

            val rawLines = raw.lines()
            stripped.lines().forEachIndexed { index, cleanLine ->
                val crossFeatureHit = featureReference.findAll(cleanLine)
                    .any { it.groupValues[1] != ownFeature }
                if (crossFeatureHit) {
                    val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                    violations += "$rel:${index + 1} (feature '$ownFeature'): ${rawLines.getOrElse(index) { cleanLine }.trim()}"
                }
            }
        }

        val coreFiles = coreDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        if (coreFiles.isEmpty()) {
            throw GradleException("No core Kotlin files found under ${coreDir.path}")
        }

        coreFiles.forEach { file ->
            val raw = file.readText()
            val stripped = KotlinSourceStripper.strip(raw, stripStrings = true)

            val rawLines = raw.lines()
            stripped.lines().forEachIndexed { index, cleanLine ->
                if (forbiddenCoreReference.containsMatchIn(cleanLine)) {
                    val rel = file.relativeTo(moduleDir).invariantSeparatorsPath
                    violations += "$rel:${index + 1} (core): ${rawLines.getOrElse(index) { cleanLine }.trim()}"
                }
            }
        }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Feature/core isolation check failed — features must not reference sibling features and core must not reference feature/navigation:\n" +
                    violations.joinToString("\n") { "  - $it" }
            )
        }
    }
}

val verifyReleaseApiBaseUrl = tasks.register("verifyReleaseApiBaseUrl") {
    group = "verification"
    description = "Fails Release builds if BuildConfig.API_BASE_URL does not start with https://"

    val resolvedReleaseUrl = releaseApiBaseUrl
    inputs.property("releaseApiBaseUrl", resolvedReleaseUrl)

    doLast {
        if (!resolvedReleaseUrl.startsWith("https://", ignoreCase = true)) {
            throw GradleException(
                "Release builds require an HTTPS API base URL (got '$resolvedReleaseUrl'). " +
                    "Pass -PTRAVELGO_API_BASE_URL=https://... or omit non-HTTPS overrides when building release tasks."
            )
        }
    }
}

tasks.matching {
    it.name == "preReleaseBuild" || it.name == "generateReleaseBuildConfig"
}.configureEach {
    dependsOn(verifyReleaseApiBaseUrl)
}

tasks.named("check") {
    dependsOn(verifyDomainPurity, verifyUiAntiSlop, verifyFeatureIsolation)
}

tasks.matching {
    it.name.startsWith("lintAnalyze") || it.name.startsWith("lintVitalAnalyze")
}.configureEach {
    mustRunAfter(tasks.matching { it.name.startsWith("ksp") })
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
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(libs.osmdroid.android)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.room.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
