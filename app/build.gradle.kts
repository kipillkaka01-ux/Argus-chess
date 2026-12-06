import java.io.File
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.argus"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.argus.chess"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        jniLibs {
            // Stockfish запускается как программа, поэтому файл должен лежать на телефоне распакованным
            useLegacyPackaging = true
            keepDebugSymbols += "**/libstockfish.so"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}

// ---------------------------------------------------------------------------
// Автоматическое скачивание движка Stockfish (официальная сборка для Android).
// Скачивается один раз при первой сборке и кладётся в src/main/jniLibs/arm64-v8a/libstockfish.so
// Если скачать не получилось — положи файл вручную (см. ИНСТРУКЦИЯ.md).
// ---------------------------------------------------------------------------
val stockfishFile = file("src/main/jniLibs/arm64-v8a/libstockfish.so")
val stockfishUrls = listOf(
    "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz",
    "https://github.com/official-stockfish/Stockfish/releases/latest/download/stockfish-android-arm64-universal.tar.gz",
    "https://github.com/official-stockfish/Stockfish/releases/download/sf_18/stockfish-android-armv8-dotprod.tar",
    "https://github.com/official-stockfish/Stockfish/releases/download/sf_17.1/stockfish-android-armv8-dotprod.tar"
)

val downloadStockfish by tasks.registering {
    description = "Скачивает движок Stockfish для Android"
    outputs.file(stockfishFile)
    onlyIf { !stockfishFile.exists() || stockfishFile.length() < 1_000_000 }
    doLast {
        val work = layout.buildDirectory.dir("stockfish").get().asFile
        work.deleteRecursively()
        work.mkdirs()
        var done = false
        for (url in stockfishUrls) {
            try {
                logger.lifecycle("Скачиваю Stockfish: $url")
                val archive = File(work, url.substringAfterLast('/'))
                val conn = URI(url).toURL().openConnection()
                conn.connectTimeout = 30_000
                conn.readTimeout = 120_000
                conn.getInputStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
                val unpacked = File(work, "unpacked-" + archive.name)
                val tree = if (archive.name.endsWith(".gz")) tarTree(resources.gzip(archive)) else tarTree(archive)
                copy {
                    from(tree)
                    into(unpacked)
                }
                // программа — самый большой файл без расширения (в неё встроена нейросеть)
                val files = unpacked.walkTopDown().filter { it.isFile }.toList()
                val bin = files.filter { !it.name.contains('.') }.maxByOrNull { it.length() }
                    ?: files.filter { !it.name.endsWith(".nnue") }.maxByOrNull { it.length() }
                if (bin != null && bin.length() > 1_000_000) {
                    stockfishFile.parentFile.mkdirs()
                    bin.copyTo(stockfishFile, overwrite = true)
                    logger.lifecycle("Stockfish готов: ${stockfishFile.length() / 1024 / 1024} МБ (${bin.name})")
                    done = true
                    break
                }
            } catch (e: Exception) {
                logger.warn("Не получилось: ${e.message}")
            }
        }
        if (!done) throw GradleException(
            "Не удалось скачать Stockfish. Скачай вручную «Android ARMv8» с https://stockfishchess.org/download/ , " +
                "распакуй и положи файл программы сюда: ${stockfishFile.absolutePath} (переименовав в libstockfish.so)"
        )
    }
}

// ---------------------------------------------------------------------------
// База дебютов lichess (github.com/lichess-org/chess-openings, лицензия CC0): ~3500 линий.
// Скачивается один раз в src/main/assets/openings. Если не скачалась — приложение работает
// со встроенной маленькой книгой.
// ---------------------------------------------------------------------------
val openingsDir = file("src/main/assets/openings")

val downloadOpenings by tasks.registering {
    description = "Скачивает базу дебютов lichess"
    outputs.dir(openingsDir)
    onlyIf { listOf("a", "b", "c", "d", "e").any { !File(openingsDir, "$it.tsv").exists() } }
    doLast {
        openingsDir.mkdirs()
        for (f in listOf("a", "b", "c", "d", "e")) {
            val target = File(openingsDir, "$f.tsv")
            if (target.exists() && target.length() > 1000) continue
            var ok = false
            for (branch in listOf("master", "main")) {
                try {
                    val url = "https://raw.githubusercontent.com/lichess-org/chess-openings/$branch/$f.tsv"
                    val conn = URI(url).toURL().openConnection()
                    conn.connectTimeout = 30_000
                    conn.readTimeout = 60_000
                    val text = conn.getInputStream().use { it.readBytes() }
                    if (text.size > 1000) { target.writeBytes(text); ok = true; break }
                } catch (e: Exception) {
                    logger.warn("Не получилось скачать $f.tsv ($branch): ${e.message}")
                }
            }
            if (ok) logger.lifecycle("База дебютов: $f.tsv готов")
            else logger.warn("База дебютов: $f.tsv не скачан — будет только встроенная книга")
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(downloadStockfish, downloadOpenings) }
