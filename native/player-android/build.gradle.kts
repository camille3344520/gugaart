





import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.gugugaga.nativeapp.player"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {

        minSdk = libs.versions.androidMinSdkTv.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}


kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}








val nextlibAar: Configuration = configurations.create("nextlibAar") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

abstract class NextlibVendorTask : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val aar: ConfigurableFileCollection
    @get:OutputFile abstract val classesJar: RegularFileProperty
    @get:OutputDirectory abstract val jniDir: DirectoryProperty
    @get:OutputDirectory abstract val assetsDir: DirectoryProperty

    @TaskAction
    fun vendor() {

        val renames = linkedMapOf(
            "libavcodec.so" to "libnlcodec.so",
            "libavutil.so" to "libnlutil.so",
            "libswresample.so" to "libnlresample.so",
            "libswscale.so" to "libnlscale.so",
        )
        renames.forEach { (a, b) -> check(a.length == b.length) { "$a -> $b must keep the length" } }
        val jni = jniDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val assets = assetsDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        var patchedMedia3ext = 0
        ZipFile(aar.singleFile).use { zip ->
            for (e in zip.entries()) {
                if (e.isDirectory) continue
                val name = e.name
                val bytes = zip.getInputStream(e).use { it.readBytes() }
                when {
                    name == "classes.jar" -> classesJar.get().asFile.apply { parentFile.mkdirs() }.writeBytes(bytes)
                    name.startsWith("jni/") && name.endsWith(".so") -> {
                        val abi = name.split('/')[1]
                        val base = name.substringAfterLast('/')
                        var out = bytes
                        var hits = 0
                        for ((from, to) in renames) {

                            val needle = ("\u0000" + from + "\u0000").toByteArray(Charsets.ISO_8859_1)
                            val repl = ("\u0000" + to + "\u0000").toByteArray(Charsets.ISO_8859_1)
                            var i = 0
                            while (true) {
                                i = indexOf(out, needle, i)
                                if (i < 0) break
                                if (out === bytes) out = bytes.copyOf()
                                System.arraycopy(repl, 0, out, i, repl.size)
                                hits++
                                i += needle.size - 1
                            }
                        }
                        if (base == "libmedia3ext.so" && hits > 0) patchedMedia3ext++
                        File(jni, "$abi/" + (renames[base] ?: base)).apply { parentFile.mkdirs() }.writeBytes(out)
                    }
                    name.startsWith("assets/") -> File(assets, "nextlib/" + name.removePrefix("assets/")).apply { parentFile.mkdirs() }.writeBytes(bytes)
                }
            }
        }
        if (patchedMedia3ext == 0) throw GradleException("NextLib: libmedia3ext.so no longer names libavcodec.so - check the AAR layout before upgrading")
    }

    private fun indexOf(hay: ByteArray, needle: ByteArray, from: Int): Int {
        outer@ for (i in from..hay.size - needle.size) {
            for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }
}

val nextlibVendor = tasks.register<NextlibVendorTask>("nextlibVendor") {
    aar.from(nextlibAar)
    classesJar.set(layout.buildDirectory.file("nextlib/classes.jar"))
    jniDir.set(layout.buildDirectory.dir("nextlib/jni"))
    assetsDir.set(layout.buildDirectory.dir("nextlib/assets"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(nextlibVendor, NextlibVendorTask::jniDir)
        variant.sources.assets?.addGeneratedSourceDirectory(nextlibVendor, NextlibVendorTask::assetsDir)
    }
}

dependencies {
    api(project(":app"))
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)



    add(nextlibAar.name, "io.github.anilbeesetti:nextlib-media3ext:${libs.versions.nextlib.get()}@aar")
    implementation(files(nextlibVendor.flatMap { it.classesJar }))



    implementation(libs.libmpv.android)

    implementation(libs.libvlc.android)
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
}
