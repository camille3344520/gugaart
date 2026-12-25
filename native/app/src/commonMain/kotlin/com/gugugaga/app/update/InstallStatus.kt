package com.gugugaga.app.update











object InstallStatus {

    const val PENDING_USER_ACTION = -1


    const val SUCCESS = 0


    const val FAILURE = 1


    const val FAILURE_BLOCKED = 2


    const val FAILURE_ABORTED = 3


    const val FAILURE_INVALID = 4


    const val FAILURE_CONFLICT = 5


    const val FAILURE_STORAGE = 6


    const val FAILURE_INCOMPATIBLE = 7


    const val FAILURE_TIMEOUT = 8
}








sealed interface InstallStep {

    data object ShowConfirmation : InstallStep


    data object KeepWaiting : InstallStep







    data class Done(val outcome: InstallOutcome?) : InstallStep
}









fun installStatusStep(status: Int, message: String?): InstallStep = when (status) {
    InstallStatus.PENDING_USER_ACTION -> InstallStep.ShowConfirmation
    InstallStatus.SUCCESS -> InstallStep.Done(null)
    InstallStatus.FAILURE_CONFLICT ->
        InstallStep.Done(InstallOutcome.Failed("安装失败：签名与已安装的应用不一致，请先卸载旧版"))
    InstallStatus.FAILURE_STORAGE -> InstallStep.Done(InstallOutcome.Failed("安装失败：存储空间不足"))
    InstallStatus.FAILURE_BLOCKED ->
        InstallStep.Done(InstallOutcome.Failed("安装被系统阻止：请在系统设置里允许本应用安装应用"))
    InstallStatus.FAILURE_INCOMPATIBLE -> InstallStep.Done(InstallOutcome.Failed("安装失败：这个安装包与设备不兼容"))
    InstallStatus.FAILURE_ABORTED -> InstallStep.Done(InstallOutcome.Failed("安装被取消"))
    InstallStatus.FAILURE_INVALID -> InstallStep.Done(InstallOutcome.Failed("安装失败：安装包无效（可能下载不完整）"))

    InstallStatus.FAILURE, InstallStatus.FAILURE_TIMEOUT ->
        InstallStep.Done(InstallOutcome.Failed(installFailureText(message)))
    else -> InstallStep.KeepWaiting
}


private fun installFailureText(message: String?): String =
    "安装失败" + (message?.takeIf { it.isNotBlank() }?.let { "：$it" } ?: "")