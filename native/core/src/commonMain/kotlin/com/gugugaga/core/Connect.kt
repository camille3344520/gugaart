package com.gugugaga.core

import io.ktor.client.HttpClient


fun identityForServer(identity: ClientInfo, userAgent: String?, headers: Map<String, String>?): ClientInfo {
    val ua = userAgent ?: identity.userAgent
    val merged = identity.extraHeaders + (headers ?: emptyMap())
    return identity.copy(userAgent = ua, extraHeaders = merged)
}

fun identityForServer(identity: ClientInfo, server: StoredServer): ClientInfo = identityForServer(identity, server.userAgent, server.headers)


class ConnectOptions(
    val identity: ClientInfo,
    val transport: Transport,
    val timeoutMs: Long = EmbyHttp.DEFAULT_TIMEOUT_MS,
    val retry: RetryPolicy = DEFAULT_RETRY,
    val sleep: Sleep = defaultSleep,
    val onUnauthorized: ((EmbyException) -> Unit)? = null,

    val probeTimeoutMs: Long = 6000,
    val logger: EmbyLogger? = null,
) {
    constructor(identity: ClientInfo, http: HttpClient) : this(identity, KtorTransport(http))
}

private fun ConnectOptions.newClient(address: ServerAddress, identity: ClientInfo, session: EmbySession?): EmbyClient =
    EmbyClient(transport, address, identity, session, timeoutMs, retry, sleep, onUnauthorized, logger)


suspend fun testServer(input: String, o: ConnectOptions, userAgent: String? = null, headers: Map<String, String>? = null): ServerProbeResult {
    val probeHeaders = LinkedHashMap<String, String>()
    if (!userAgent.isNullOrEmpty()) probeHeaders["User-Agent"] = userAgent
    probeHeaders.putAll(o.identity.extraHeaders)
    if (headers != null) probeHeaders.putAll(headers)
    return probeServer(input, o.transport, o.probeTimeoutMs, probeHeaders)
}

data class SignInResult(
    val client: EmbyClient,
    val server: StoredServer,
    val account: StoredAccount,
    val info: PublicSystemInfo,
) {
    override fun toString(): String = "SignInResult(server=${server.name}, user=${account.userName})"
}


suspend fun signIn(
    serverInput: String,
    username: String,
    password: String,
    o: ConnectOptions,
    store: ServerStore? = null,
    remark: String? = null,
    userAgent: String? = null,
    headers: Map<String, String>? = null,
): SignInResult = signInInternal(serverInput, null, username, password, o, store, remark, userAgent, headers)


suspend fun signIn(
    address: ServerAddress,
    username: String,
    password: String,
    o: ConnectOptions,
    store: ServerStore? = null,
    remark: String? = null,
    userAgent: String? = null,
    headers: Map<String, String>? = null,
): SignInResult = signInInternal(null, address, username, password, o, store, remark, userAgent, headers)






private suspend fun signInInternal(
    serverInput: String?,
    serverAddress: ServerAddress?,
    username: String,
    password: String,
    o: ConnectOptions,
    store: ServerStore?,
    remark: String?,
    userAgent: String?,
    headers: Map<String, String>?,
): SignInResult {
    val address: ServerAddress
    val info: PublicSystemInfo
    if (serverInput != null) {
        val probe = testServer(serverInput, o, userAgent, headers)
        address = probe.address
        info = probe.info
    } else {
        address = serverAddress ?: throw EmbyException(EmbyException.Kind.Config, "Server address is empty")
        info = o.newClient(address, o.identity, null).getPublicInfo()
    }

    val identity = identityForServer(o.identity, userAgent, headers)
    val login = authenticateByName(address, identity, username, password, o.transport, o.timeoutMs, o.logger)
    val account = accountFromSession(login.session)
    val serverId = login.session.serverId ?: info.id

    var server: StoredServer? = null
    if (store != null) {
        server = store.listServers().firstOrNull { it.serverId == serverId || it.id == serverId }
    }
    server = if (server != null) {
        server.copy(
            name = info.serverName.ifEmpty { server.name },
            address = address,
            remark = remark ?: server.remark,
            userAgent = userAgent ?: server.userAgent,
            headers = headers ?: server.headers,
        )
    } else {
        newStoredServer(
            address = address,
            name = info.serverName.ifEmpty { address.baseUrl },
            serverId = serverId,
            remark = remark,
            userAgent = userAgent,
            headers = headers,
        )
    }
    if (store != null) {
        store.saveServer(server)
        store.upsertAccount(server.id, account, makeActive = true)
        server = store.getServer(server.id) ?: server
    } else {
        server = server.copy(accounts = listOf(account), activeUserId = account.userId)
    }

    val client = o.newClient(address, identity, login.session)
    return SignInResult(client, server, account, info)
}


fun clientFromStored(server: StoredServer, account: StoredAccount, o: ConnectOptions): EmbyClient =
    o.newClient(
        server.address,
        identityForServer(o.identity, server),
        EmbySession(
            userId = account.userId,
            userName = account.userName,
            accessToken = account.accessToken,
            serverId = server.serverId,
            primaryImageTag = account.primaryImageTag,
        ),
    )





suspend fun restoreClient(store: ServerStore, o: ConnectOptions, serverId: String? = null, userId: String? = null): EmbyClient? {
    val active = store.getActive()
    val sid = serverId ?: active?.serverId ?: return null
    val server = store.getServer(sid) ?: return null
    val uid = userId ?: (if (serverId != null) null else active?.userId) ?: server.activeUserId ?: server.accounts.firstOrNull()?.userId
    val account = server.accounts.firstOrNull { it.userId == uid } ?: server.accounts.firstOrNull() ?: return null
    store.setActive(ActiveSelection(server.id, account.userId))
    return clientFromStored(server, account, o)
}


suspend fun signOut(client: EmbyClient, store: ServerStore? = null, serverLocalId: String? = null) {
    val userId = client.session?.userId
    client.logout()
    if (store != null && serverLocalId != null && userId != null) store.removeAccount(serverLocalId, userId)
}
