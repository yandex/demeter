package com.yandex.demeter.compose.plugin

import com.android.build.api.dsl.KotlinMultiplatformAndroidCompilation
import com.android.build.api.variant.DslExtension
import com.yandex.demeter.compose.plugin.DemeterComposeExtension.Companion.NAME
import com.yandex.demeter.plugin.androidComponentsCommon
import com.yandex.demeter.plugin.isKotlinMultiplatformAndroidLibrary
import com.yandex.demeter.plugin.requireAndroidModule
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption

class DemeterComposePlugin : KotlinCompilerPluginSupportPlugin {

    /**
     * Resolved `enabled` per Android variant name. Kotlin compilations of Android variants
     * are named after the variant (`freeDebug`), not after the build type (`debug`),
     * so the build type DSL can't be looked up by compilation name directly.
     */
    private val enabledByVariant = mutableMapOf<String, Boolean>()

    override fun apply(target: Project) {
        target.requireAndroidModule("Demeter Compose")

        target.extensions.create(NAME, DemeterComposeProjectDslExtension::class.java)

        // A KMP Android library has a single variant without build types: AGP neither adds
        // the build type DSL nor returns variant extensions, so only the project setting applies.
        if (target.isKotlinMultiplatformAndroidLibrary) return

        target.androidComponentsCommon {
            registerExtension(
                DslExtension.Builder(NAME)
                    .extendBuildTypeWith(DemeterComposeBuildTypeDslExtension::class.java)
                    .build()
            ) { config ->
                target.objects.newInstance(
                    DemeterComposeExtension::class.java,
                    config,
                    target
                )
            }

            onVariants { variant ->
                val extension = variant.getExtension(DemeterComposeExtension::class.java)
                    ?: return@onVariants
                enabledByVariant[variant.name] = extension.enabled.get()
            }
        }
    }

    override fun isApplicable(kotlinCompilation: KotlinCompilation<*>): Boolean {
        if (kotlinCompilation.project.isKotlinMultiplatformAndroidLibrary) {
            // Instrument only the Android main compilation. Other targets (e.g. jvm()) don't see
            // the compile-only Demeter runtime from androidMain, and the compiler plugin fails
            // on unresolved hooks there. Tests don't need instrumentation.
            return kotlinCompilation is KotlinMultiplatformAndroidCompilation &&
                kotlinCompilation.compilationName == KotlinCompilation.MAIN_COMPILATION_NAME
        }
        return kotlinCompilation.platformType in setOf(
            KotlinPlatformType.jvm,
            KotlinPlatformType.androidJvm
        )
    }

    override fun getCompilerPluginId(): String =
        "demeter-compose-compiler-plugin"

    override fun getPluginArtifact(): SubpluginArtifact = SubpluginArtifact(
        groupId = "com.yandex.demeter",
        artifactId = "compose-compiler-plugin",
        version = "1.10.0",
    )

    override fun applyToCompilation(
        kotlinCompilation: KotlinCompilation<*>,
    ): Provider<List<SubpluginOption>> {
        return kotlinCompilation.target.project.provider {
            val variantEnabled = enabledByVariant[kotlinCompilation.compilationName]
            // Compilations without own variant (e.g. unit tests) keep using the project setting.
            val projectEnabled = kotlinCompilation.project.extensions
                .findByType(DemeterComposeProjectDslExtension::class.java)
                ?.enabled

            val enabled = variantEnabled ?: projectEnabled ?: false

            listOf(
                SubpluginOption(
                    "enabled",
                    enabled.toString()
                )
            )
        }
    }
}
