package com.gugaart.desktop

import com.gugaart.ui.download.DownloadHost
import com.gugaart.ui.download.DownloadStorage
import com.gugaart.ui.download.NetState
import com.gugaart.ui.download.RelayedDownloadStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File





internal class DesktopDownloadHost(dataDir: File) : DownloadHost {
    override val storage: DownloadStorage = RelayedDownloadStorage(File(dataDir, "downloads"))
    override val network: StateFlow<NetState> = MutableStateFlow(NetState.UNKNOWN_ONLINE)
    override fun keepAlive(on: Boolean) = Unit
}
