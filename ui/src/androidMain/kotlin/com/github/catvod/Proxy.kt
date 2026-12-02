package com.github.catvod

/**
 * 爬虫拿本地代理端口的地方（签名照 FongMi 的 catvod；实现自己写）。端口由 :spider 进程里的
 * [com.gugaart.tvbox.spider.SpiderProxyServer] 起好后填进来；代理听所有网卡，`getUrl(false)` 给这台设备的局域网 IPv4（找不到就回环）。
 */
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

        /**
         * 这台设备的局域网 IPv4：走默认路由的那块网卡（UDP「连」一下公网地址取本端地址，不发包）；
         * 取不到再按网卡挑，跳过 Wi-Fi 直连 / 热点 / 共享 / 隧道（p2p*、ap*、swlan*、rndis*、tun*，电视上 p2p0 也有一个 192.168 地址）；都没有给 127.0.0.1。
         */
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
