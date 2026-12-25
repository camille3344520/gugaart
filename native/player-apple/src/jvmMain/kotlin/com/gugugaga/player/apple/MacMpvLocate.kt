package com.gugugaga.player.apple

import java.io.File








object MacMpvLocate {

    interface Env {
        fun property(name: String): String?
        fun isFile(path: String): Boolean
        fun isDirectory(path: String): Boolean
    }

    object SystemEnv : Env {
        override fun property(name: String): String? = System.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
        override fun isFile(path: String): Boolean = File(path).isFile
        override fun isDirectory(path: String): Boolean = File(path).isDirectory
    }


    const val PROPERTY = "gugu.apple.libmpv"


    const val RESOURCES_PROPERTY = "compose.application.resources.dir"


    val FILE_NAMES = listOf("libmpv.dylib", "libmpv.2.dylib")

    val SYSTEM_DIRS = listOf("/opt/homebrew/lib", "/usr/local/lib")


    const val MPVKIT_DEV_DIR = "dev/gugu/third_party/mpvkit/1.0.0/macos"

    private fun arch(env: Env): String = when (env.property("os.arch")) {
        "aarch64", "arm64" -> "arm64"
        else -> "x86_64"
    }


    fun candidates(env: Env = SystemEnv): List<String> {
        val out = ArrayList<String>()
        fun dir(d: String) = FILE_NAMES.forEach { out += "${d.trimEnd('/')}/$it" }
        env.property(RESOURCES_PROPERTY)?.let { res ->
            dir("$res/libmpv")
            dir(res)

            dir("${res.trimEnd('/')}/../../Frameworks")
        }
        val given = env.property(PROPERTY)
        if (given != null) {
            if (env.isDirectory(given)) dir(given) else out += given
        } else {

            env.property("user.home")?.let { home -> out += "${home.trimEnd('/')}/$MPVKIT_DEV_DIR/${arch(env)}/libmpv.dylib" }
            SYSTEM_DIRS.forEach(::dir)
        }
        return out
    }

    fun locate(env: Env = SystemEnv): String? = candidates(env).firstOrNull(env::isFile)
}
