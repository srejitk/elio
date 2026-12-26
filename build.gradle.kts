plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.spotless)
}

// ./gradlew spotlessApply formats, spotlessCheck (CI) fails on drift. The ktlint rules are set here so every run
// sees the same ones; .editorconfig holds the basics for editors.
val ktlintRules = mapOf(
    "ktlint_code_style" to "intellij_idea",
    "max_line_length" to "off",
    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
) + listOf(
    // house style: wildcard imports, several declarations per file, lower-case constants
    "no-wildcard-imports", "filename", "property-naming", "backing-property-naming", "no-empty-file",
    // house style: short arguments, parameters and one-line try/if bodies share a line, so no wrapping rules
    "argument-list-wrapping", "parameter-list-wrapping", "parameter-wrapping", "property-wrapping", "wrapping",
    "statement-wrapping", "try-catch-finally-spacing", "function-signature", "class-signature",
    "multiline-expression-wrapping", "multiline-if-else", "if-else-wrapping", "if-else-bracing",
    "chain-method-continuation", "chain-wrapping", "binary-expression-wrapping", "condition-wrapping",
    "function-literal", "string-template-indent", "trailing-comma-on-call-site", "trailing-comma-on-declaration-site",
    "blank-line-before-declaration", "annotation", "comment-wrapping", "function-expression-body",
).associate { "ktlint_standard_$it" to "disabled" }

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
    }
}
