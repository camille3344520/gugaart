package com.github.catvod

/** 签名按 FongMi TV 的 catvod 模块（GPL-3.0）的公开签名写；实现是本项目自己的。 */



class Proxy {
    companion object {
        @Volatile
        private var port: Int = -1

        @JvmStatic
        fun set(port: Int) {
            this.port = port
        }

        @JvmStatic
        fun getPort(): Int = port

        @JvmStatic
        fun getUrl(local: Boolean): String = "http://${if (local) "127.0.0.1" else lanAddress()}:$port/proxy"





        private fun lanAddress(): String {
            runCatching {
                java.net.DatagramSocket().use { s ->
                    s.connect(java.net.InetAddress.getByName("223.5.5.5"), 53)
                    (s.localAddress as? java.net.Inet4Address)?.takeIf { !it.isAnyLocalAddress && !it.isLoopbackAddress }?.hostAddress
                }
            }.getOrNull()?.let { return it }
            val skip = listOf("p2p", "ap", "swlan", "rndis", "tun", "dummy")
            return runCatching {
                java.net.NetworkInterface.getNetworkInterfaces().toList()
                    .filter { i -> i.isUp && !i.isLoopback && skip.none { i.name.startsWith(it) } }
                    .sortedBy { i -> if (i.name.startsWith("wlan") || i.name.startsWith("eth")) 0 else 1 }
                    .flatMap { it.inetAddresses.toList() }
                    .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull() ?: "127.0.0.1"
        }

        @JvmStatic
        fun getUrl(): String = getUrl(true)
    }
}
