// Imported explicitly: in a Kotlin DSL script, `java.net.URL` does not
// resolve (the `java` accessor shadows the package) and breaks the build.
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.example.furyai"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fury.agent"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("KEYSTORE_FILE") ?: "fury-release.keystore")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("KEY_ALIAS") ?: ""
            keyPassword = System.getenv("KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    // Encrypted storage for API keys at rest
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // On-device wake word (openWakeWord, Apache-2.0): ONNX Runtime runs the
    // mel-spectrogram, speech-embedding and wake-word models fully offline.
    // No account or licence key — Picovoice/Porcupine is enterprise-only now.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")

    // Scheduled tasks (issue #18): WorkManager fires the normal command path
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Planner networking & JSON
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM tests (the Android stub throws); app code uses the platform copy.
    testImplementation("org.json:json:20240303")
}

// openWakeWord's shared feature models and the stand-in wake model are
// downloaded from the project's pinned release instead of being committed
// (about 1 MB each, versioned upstream). The owner's trained fury.onnx is
// committed separately and never overwritten by this task.
val wakeModelDir = file("src/main/assets/oww")
val downloadWakeModels = tasks.register("downloadWakeModels") {
    val base = "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1"
    val models = listOf("melspectrogram.onnx", "embedding_model.onnx", "hey_jarvis_v0.1.onnx")
    outputs.files(models.map { wakeModelDir.resolve(it) })
    doLast {
        wakeModelDir.mkdirs()
        models.forEach { name ->
            val target = wakeModelDir.resolve(name)
            if (!target.exists()) {
                target.writeBytes(URL("$base/$name").readBytes())
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadWakeModels) }

// Publish the signed release App Bundle (.aab) to GitHub Packages so it
// shows under the repository's Packages section. The APK stays in
// Releases. The package version carries the CI run number because GitHub
// Packages refuses to overwrite an existing version. Credentials come
// from the CI environment (USERNAME / TOKEN). GitHub Packages requires
// the repository owner in the registry URL (and the login name) to be
// lowercase — with the uppercase form the uploads are accepted but the
// package never appears under the account.
// The publishing setup is CI-only and must not be evaluated anywhere
// else: it does not compile under every Gradle version (AI Studio's
// Gradle 9 rejects it) and no local build needs it. It activates only
// in GitHub Actions (GITHUB_ACTIONS=true) or with -PpackagesPublish.
val packagesPublishEnabled = System.getenv("GITHUB_ACTIONS") == "true" ||
    providers.gradleProperty("packagesPublish").isPresent
if (packagesPublishEnabled) {
    apply(plugin = "maven-publish")
}
afterEvaluate {
    if (packagesPublishEnabled) {
    publishing {
        publications {
            create<MavenPublication>("releaseAab") {
                groupId = "com.fury.agent"
                artifactId = "furyai"
                version = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "1")
                artifact(layout.buildDirectory.file("outputs/bundle/release/app-release.aab").get().asFile) {
                    builtBy(tasks.named("bundleRelease"))
                }
                // Pin this package to the furyAi repository in the POM itself:
                // GitHub Packages associates a Maven package with a repo via
                // the POM's distributionManagement repository URL — without
                // it, accepted uploads never surface as a listed package.
                pom.withXml {
                    val distMgmt = asNode().appendNode("distributionManagement")
                    val repoNode = distMgmt.appendNode("repository")
                    repoNode.appendNode("id", "GitHubPackages")
                    repoNode.appendNode("url", "https://maven.pkg.github.com/sujithchalla12/furyAi")
                }
            }
        }
        repositories {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/sujithchalla12/furyAi")
                credentials {
                    username = (System.getenv("USERNAME") ?: "").lowercase()
                    password = System.getenv("TOKEN") ?: ""
                }
            }
        }
    }
    }
}
