// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.google.services) apply false
}

// TASK-01: Verify domain layer purity
tasks.register("verifyDomainPurity") {
    group = "verification"
    description = "Checks that the domain layer has no forbidden dependencies."

    val domainDir = layout.projectDirectory.dir(
        "app/src/main/java/com/example/travelgo/domain"
    )

    inputs.dir(domainDir)

    doLast {
        val forbiddenPrefixes = listOf(
            "android.",
            "androidx.",
            "com.example.travelgo.data.",
            "com.example.travelgo.ui."
        )

        val violations = mutableListOf<String>()

        domainDir.asFile.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    val trimmed = line.trim()

                    if (forbiddenPrefixes.any {
                            trimmed.startsWith("import $it")
                        }) {
                        violations.add(
                            "${file.name}:${index + 1}: $trimmed"
                        )
                    }
                }
            }

        if (violations.isNotEmpty()) {
            throw GradleException(
                "Domain purity check failed:\n" +
                        violations.joinToString("\n")
            )
        }

        println("Domain purity check passed.")
    }
}
tasks.register("check") {
    group = "verification"
    description = "Runs project verification tasks."
    dependsOn("verifyDomainPurity")
    dependsOn(":app:check")
}
