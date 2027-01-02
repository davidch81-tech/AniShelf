import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "dev.davidhua.anishelf"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.davidhua.anishelf"
        minSdk = 26
        targetSdk = 35
        versionCode = 130
        versionName = "0.3.8.6"
    }

    signingConfigs {
        getByName("debug") {
            // Keep an existing installation updatable without distributing its signing key.
            providers.gradleProperty("aniShelfDebugKeystore").orNull?.let { path ->
                storeFile = rootProject.file(path)
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2") }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.5.0-alpha01")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

// Resolve POMs for shipped JARs and AARs only, excluding BOMs and test dependencies.
listOf("debug", "release").forEach { variant ->
    val capital = variant.replaceFirstChar { it.uppercase() }
    val assets = layout.buildDirectory.dir("generated/notices/$variant")
    val generate = tasks.register("generate${capital}Notices") {
        val runtime = configurations.named("${variant}RuntimeClasspath")
        val license = rootProject.file("../LICENSE")
        val notice = rootProject.file("NOTICE")
        inputs.files(license, notice)
        inputs.files(runtime)
        outputs.dir(assets)
        doLast {
            val dir = assets.get().asFile.apply { mkdirs() }
            license.copyTo(dir.resolve("LICENSE.txt"), overwrite = true)
            notice.copyTo(dir.resolve("NOTICE.txt"), overwrite = true)
            val ids = runtime.get().incoming.artifacts.artifacts.mapNotNull {
                it.id.componentIdentifier as? ModuleComponentIdentifier
            }.distinct().sortedBy { it.displayName }
            val poms = configurations.detachedConfiguration(
                *ids.map { dependencies.create("${it.displayName}@pom") }.toTypedArray()
            ).apply { isTransitive = false }.incoming.artifacts.artifacts
                .associate { it.id.componentIdentifier.displayName to it.file }
            val parser = DocumentBuilderFactory.newInstance().apply {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }.newDocumentBuilder()
            val rows = ids.map { id ->
                val projectXml = parser.parse(poms.getValue(id.displayName))
                var licenses = projectXml.getElementsByTagName("license")
                val parent = projectXml.getElementsByTagName("parent").item(0) as? Element
                if (licenses.length == 0 && parent != null) {
                    val coordinate = listOf("groupId", "artifactId", "version").joinToString(":") {
                        parent.getElementsByTagName(it).item(0).textContent.trim()
                    }
                    val inherited = configurations.detachedConfiguration(dependencies.create("$coordinate@pom"))
                    licenses = parser.parse(inherited.singleFile).getElementsByTagName("license")
                }
                val terms = (0 until licenses.length).map { index ->
                    val element = licenses.item(index) as Element
                    listOf("name", "url").mapNotNull {
                        element.getElementsByTagName(it).item(0)?.textContent?.trim()
                    }.joinToString("\n")
                }.joinToString("\n").ifBlank { "未从 Maven 元数据获取许可信息" }
                "${id.displayName}\n$terms"
            }
            dir.resolve("third-party.txt").writeText(rows.joinToString("\n\n"))
        }
    }
    android.sourceSets.getByName(variant).assets.srcDir(assets)
    tasks.matching { it.name == "pre${capital}Build" }.configureEach { dependsOn(generate) }
}
