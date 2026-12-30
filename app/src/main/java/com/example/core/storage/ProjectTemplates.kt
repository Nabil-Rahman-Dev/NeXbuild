package com.example.core.storage

import com.example.core.security.PathSecurity

/**
 * Generates real, valid Android Studio Gradle projects for instant creation.
 */
object ProjectTemplates {

    private fun composeDependencies(): String = """
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    """.trim('\n')

    fun generateComposeProject(
        appName: String,
        packageName: String,
        useKotlin: Boolean = true,
        useCompose: Boolean = true,
        minSdk: Int = 24,
        targetSdk: Int = 35
    ): Map<String, String> {
        val safePkg = if (PathSecurity.isValidPackageName(packageName)) packageName else "com.example.generatedapp"
        val pkgPath = safePkg.replace('.', '/')
        // Characters that would break strings.xml or a Kotlin/Java string literal are removed.
        val safeAppName = appName.replace(Regex("[\"'\\\\<>&$@?\r\n]"), "").trim().ifBlank { "MyAndroidApp" }
        // Compose needs Kotlin.
        @Suppress("NAME_SHADOWING")
        val useCompose = useCompose && useKotlin
        val appTheme = if (useCompose) "@android:style/Theme.Material.NoActionBar"
        else "@android:style/Theme.Material.NoActionBar"
        val cleanRootName = safeAppName.replace(Regex("[^A-Za-z0-9_ -]"), "").ifBlank { "MyAndroidApp" }

        val files = linkedMapOf<String, String>()

        files["settings.gradle.kts"] = """
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "$cleanRootName"
include(":app")
""".trimIndent() + "\n"

        files["build.gradle.kts"] = """
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
${if (useCompose) """    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false""" else ""}
}
""".trimIndent() + "\n"

        files["gradle.properties"] = """
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
""".trimIndent() + "\n"

        files["gradle/wrapper/gradle-wrapper.properties"] = """
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.10.2-bin.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
""".trimIndent() + "\n"

        files["app/build.gradle.kts"] = """
plugins {
    id("com.android.application")
${if (useKotlin) """    id("org.jetbrains.kotlin.android")""" else ""}
${if (useCompose && useKotlin) """    id("org.jetbrains.kotlin.plugin.compose")""" else ""}
}

android {
    namespace = "$safePkg"
    compileSdk = $targetSdk

    defaultConfig {
        applicationId = "$safePkg"
        minSdk = $minSdk
        targetSdk = $targetSdk
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
${if (useKotlin) """    kotlinOptions {
        jvmTarget = "17"
    }""" else ""}
${if (useCompose) """    buildFeatures {
        compose = true
    }""" else ""}
}

dependencies {
${if (useCompose) composeDependencies() else ""}
    testImplementation("junit:junit:4.13.2")
}
""".trimIndent() + "\n"

        files["app/proguard-rules.pro"] = "# Add project-specific ProGuard / R8 rules here.\n"

        files["app/src/main/AndroidManifest.xml"] = """
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:allowBackup="true"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="$appTheme">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""".trimIndent() + "\n"

        files["app/src/main/res/values/strings.xml"] = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">$safeAppName</string>
</resources>
""".trimIndent() + "\n"

        if (useKotlin && useCompose) {
            files["app/src/main/java/$pkgPath/MainActivity.kt"] = """
package $safePkg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                HomeScreen()
            }
        }
    }
}

@Composable
fun HomeScreen() {
    var count by remember { mutableIntStateOf(0) }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$safeAppName",
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = "Built with NexBuild Studio",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )
            Button(onClick = { count++ }) {
                Text("Counter: ${'$'}count")
            }
        }
    }
}
""".trimIndent() + "\n"
        } else if (useKotlin) {
            files["app/src/main/java/$pkgPath/MainActivity.kt"] = """
package $safePkg

import android.os.Bundle
import android.widget.TextView
import android.app.Activity

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this).apply {
            text = "$safeAppName"
            textSize = 24f
            setPadding(48, 48, 48, 48)
        }
        setContentView(tv)
    }
}
""".trimIndent() + "\n"
        } else {
            files["app/src/main/java/$pkgPath/MainActivity.java"] = """
package $safePkg;

import android.os.Bundle;
import android.widget.TextView;
import android.app.Activity;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("$safeAppName");
        tv.setTextSize(24f);
        tv.setPadding(48, 48, 48, 48);
        setContentView(tv);
    }
}
""".trimIndent() + "\n"
        }

        files["README.md"] = """
# $safeAppName

Android project generated by **NexBuild** (Powered by NexBrand).

- Package: `$safePkg`
- Language: `${if (useKotlin) "Kotlin" else "Java"}`
- UI: `${if (useCompose) "Jetpack Compose" else "Android Views"}`
- Min SDK: `$minSdk` / Target SDK: `$targetSdk`
""".trimIndent() + "\n"

        return files
    }
}
