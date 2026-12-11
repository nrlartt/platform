import java.net.URI
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.nrlartt.platform"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nrlartt.platform"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseEndpoint = providers.environmentVariable("PLATFORM_PROXY_URL")
        .orElse("https://platform-api-production-cffd3f9a.up.railway.app").get().trimEnd('/')
    require(Regex("https://[A-Za-z0-9.-]+(?::[0-9]+)?(?:/[A-Za-z0-9_/-]*)?").matches(releaseEndpoint)) {
        "PLATFORM_PROXY_URL must be an HTTPS URL without credentials, query parameters, or a fragment."
    }
    signingConfigs {
        if (providers.environmentVariable("PLATFORM_SIGNING_KEYSTORE").isPresent) {
            create("release") {
                storeFile = file(providers.environmentVariable("PLATFORM_SIGNING_KEYSTORE").get())
                storePassword = providers.environmentVariable("PLATFORM_SIGNING_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("PLATFORM_SIGNING_ALIAS").get()
                keyPassword = providers.environmentVariable("PLATFORM_SIGNING_KEY_PASSWORD").get()
            }
        }
    }
    buildTypes {
        debug {
            buildConfigField("String", "PLATFORM_PROXY_URL", "\"http://10.0.2.2:8787\"")
            manifestPlaceholders["allowCleartext"] = "true"
        }
        release {
            buildConfigField("String", "PLATFORM_PROXY_URL", "\"$releaseEndpoint\"")
            manifestPlaceholders["allowCleartext"] = "false"
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Reuse the published articles so the in-app and website legal text ship from the same source.
@CacheableTask
abstract class BundleLegalDocuments : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val pages: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun bundle() {
        val output = outputDirectory.dir("legal").get().asFile
        output.mkdirs()
        val canonicalLink = Regex("<link rel=\"canonical\" href=\"(https://[^\"]+)\"")
        val legalArticle = Regex("""<article\b[^>]*>(.*?)</article>""", RegexOption.DOT_MATCHES_ALL)
        val href = Regex("href=\"([^\"]+)\"")

        pages.files.forEach { page ->
            val html = page.readText()
            val canonical = canonicalLink.find(html)?.groupValues?.get(1)
                ?: error("No canonical HTTPS URL in ${page.name}")
            val article = legalArticle.find(html)?.groupValues?.get(1)?.trim()
                ?: error("No legal article in ${page.name}")
            val uri = URI.create(canonical)
            val resolved = href.replace(article) { match ->
                val link = uri.resolve(match.groupValues[1])
                require(link.scheme == "https") { "Legal documents must link to HTTPS pages: ${page.name}" }
                "href=\"$link\""
            }
            output.resolve(page.name).writeText(resolved)
        }
    }
}

androidComponents {
    onVariants { variant ->
        val taskName = "bundle${variant.name.replaceFirstChar { it.uppercaseChar() }}LegalDocuments"
        val bundle = tasks.register<BundleLegalDocuments>(taskName) {
            pages.from(
                rootProject.layout.projectDirectory.file("site/privacy.html"),
                rootProject.layout.projectDirectory.file("site/terms.html"),
            )
        }
        variant.sources.assets?.addGeneratedSourceDirectory(bundle, BundleLegalDocuments::outputDirectory)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
