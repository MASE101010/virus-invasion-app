import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---------- קבצי הגדרות ----------
val admob = Properties().apply {
    rootProject.file("admob.properties").inputStream().use { load(it) }
}
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun str(v: String) = "\"$v\""

// מזהי בדיקה רשמיים של גוגל
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val testInterstitial = "ca-app-pub-3940256099942544/1033173712"
val testRewarded = "ca-app-pub-3940256099942544/5224354917"
val testRewardedInterstitial = "ca-app-pub-3940256099942544/5354046379"

val releaseAdsEnabled = admob.getProperty("ADS_ENABLED", "false").trim().toBoolean()
val releaseAppId = admob.getProperty("ADMOB_APP_ID", testAppId).trim()
val releaseBanner = admob.getProperty("ADMOB_BANNER_ID", testBanner).trim()
val releaseInterstitial = admob.getProperty("ADMOB_INTERSTITIAL_ID", testInterstitial).trim()
val releaseRewarded = admob.getProperty("ADMOB_REWARDED_ID", testRewarded).trim()
// סוג יחידת הפרס: rewarded_interstitial או rewarded
val rewardedFormat = admob.getProperty("REWARDED_FORMAT", "rewarded_interstitial").trim()
val rewardedIsInterstitial = rewardedFormat == "rewarded_interstitial"

android {
    namespace = "com.sapirproductions.virusinvasion"
    compileSdk = 36

    defaultConfig {
        // שימו לב: אחרי ההעלאה הראשונה לחנות אי אפשר לשנות את המזהה הזה
        applicationId = "com.sapirproductions.virusinvasion"
        minSdk = 24
        targetSdk = 36
        // בכל עדכון לחנות: להעלות versionCode ב-1 ולעדכן versionName.
        // בבנייה בענן (GitHub Actions) הערכים מגיעים ממשתני סביבה, כדי שלא צריך לערוך כאן ידנית.
        versionCode = (System.getenv("VI_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VI_VERSION_NAME") ?: "1.0.0"

        buildConfigField("String", "MAX_AD_RATING", str(admob.getProperty("MAX_AD_RATING", "PG").trim()))
        buildConfigField("boolean", "CHILD_DIRECTED", admob.getProperty("CHILD_DIRECTED", "false").trim())
        buildConfigField("boolean", "REWARDED_IS_INTERSTITIAL", rewardedIsInterstitial.toString())
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("boolean", "ADS_ENABLED", "true")
            buildConfigField("String", "ADMOB_BANNER_ID", str(testBanner))
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", str(testInterstitial))
            buildConfigField("String", "ADMOB_REWARDED_ID", str(if (rewardedIsInterstitial) testRewardedInterstitial else testRewarded))
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            manifestPlaceholders["admobAppId"] = releaseAppId
            buildConfigField("boolean", "ADS_ENABLED", releaseAdsEnabled.toString())
            buildConfigField("String", "ADMOB_BANNER_ID", str(releaseBanner))
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", str(releaseInterstitial))
            buildConfigField("String", "ADMOB_REWARDED_ID", str(releaseRewarded))
        }
    }

    // קבצי המשחק נטענים ישירות מתיקיית web שליד הפרויקט (מקור אחד לכל הפלטפורמות)
    sourceSets {
        getByName("main") {
            assets.srcDir(rootProject.file("../web"))
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val webIndexFile = rootProject.file("../web/index.html")

// הגנה: לא לשחרר לחנות עם פרסומות פעילות ומזהי בדיקה
tasks.matching { it.name.startsWith("pre") && it.name.contains("Release") && it.name.endsWith("Build") }.configureEach {
    doFirst {
        if (releaseAdsEnabled) {
            if (rewardedFormat != "rewarded_interstitial" && rewardedFormat != "rewarded") {
                throw GradleException("admob.properties: REWARDED_FORMAT חייב להיות rewarded_interstitial או rewarded")
            }
            val appOk = Regex("ca-app-pub-\\d+~\\d+").matches(releaseAppId)
            val unitsOk = listOf(releaseBanner, releaseInterstitial, releaseRewarded)
                .all { Regex("ca-app-pub-\\d+/\\d+").matches(it) }
            if (!appOk || !unitsOk) {
                throw GradleException(
                    "admob.properties: מזהה לא תקין. ADMOB_APP_ID צריך להיראות כמו ca-app-pub-123~456 " +
                    "(עם ~), ומזהי היחידות כמו ca-app-pub-123/456 (עם /)."
                )
            }
            val usesTestIds = listOf(releaseAppId, releaseBanner, releaseInterstitial, releaseRewarded)
                .any { it.startsWith("ca-app-pub-3940256099942544") }
            if (usesTestIds) {
                throw GradleException(
                    "admob.properties: ADS_ENABLED=true אבל עדיין יש מזהי בדיקה. " +
                    "החליפו את 4 המזהים במזהים מחשבון AdMob, או שנו ל-ADS_ENABLED=false."
                )
            }
        }
        if (!webIndexFile.exists()) {
            throw GradleException("לא נמצאה תיקיית web ליד תיקיית android. שמרו את שתי התיקיות יחד.")
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")
    implementation("com.android.billingclient:billing-ktx:8.0.0")
}
