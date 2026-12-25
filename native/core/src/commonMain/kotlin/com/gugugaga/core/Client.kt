package com.gugugaga.core

import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive






object ItemFields {

    val card: List<String> = listOf("PrimaryImageAspectRatio")


    val list: List<String> = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "Studios", "SortName", "DateCreated")


    val detail: List<String> = listOf(
        "PrimaryImageAspectRatio", "Overview", "Genres", "Studios", "People", "Taglines", "ProviderIds", "Path", "DateCreated", "SortName",
        "OriginalTitle", "ParentId", "Tags", "ExternalUrls", "RemoteTrailers", "MediaSources", "MediaStreams", "Chapters",
    )
}

private val DEFAULT_IMAGE_TYPES = listOf(ImageType.Primary, ImageType.Backdrop, ImageType.Thumb, ImageType.Logo, ImageType.Banner)


data class ItemsRequestOptions(

    val fields: List<String>? = null,
    val enableImages: Boolean? = null,
    val imageTypeLimit: Int? = null,
    val enableImageTypes: List<ImageType>? = null,
    val enableUserData: Boolean? = null,
    val timeoutMs: Long? = null,
)

private fun itemOptionParams(o: ItemsRequestOptions?, defaultFields: List<String> = ItemFields.card): LinkedHashMap<String, Any?> = linkedMapOf(
    "Fields" to (o?.fields ?: defaultFields),
    "EnableImages" to (o?.enableImages ?: true),
    "ImageTypeLimit" to (o?.imageTypeLimit ?: 1),
    "EnableImageTypes" to (o?.enableImageTypes ?: DEFAULT_IMAGE_TYPES).map { it.name },
    "EnableUserData" to (o?.enableUserData ?: true),
)

private fun reqOpts(query: QueryParams?, o: ItemsRequestOptions?) = RequestOptions(query = query, timeoutMs = o?.timeoutMs)





enum class NamedListKind { Genres, Studios, Persons, Years, Tags, OfficialRatings }

data class NamedListOptions(
    val parentId: String? = null,
    val includeItemTypes: List<String>? = null,
    val searchTerm: String? = null,
    val personTypes: List<String>? = null,
    val startIndex: Int? = null,
    val limit: Int? = null,
    val sortBy: String? = null,
    val sortOrder: String? = null,
    val request: ItemsRequestOptions? = null,
)

data class PreparedPlayback(
    val resolved: ResolvedPlayback,
    val playbackInfo: PlaybackInfoResponse,
    val deviceProfile: DeviceProfile,
)








class EmbyClient(
    val transport: Transport,
    val address: ServerAddress,
    val identity: ClientInfo,
    session: EmbySession? = null,
    timeoutMs: Long = EmbyHttp.DEFAULT_TIMEOUT_MS,
    retry: RetryPolicy = DEFAULT_RETRY,
    private val sleep: Sleep = defaultSleep,

    onUnauthorized: ((EmbyException) -> Unit)? = null,
    private val logger: EmbyLogger? = null,
) {

    constructor(http: HttpClient, address: ServerAddress, clientInfo: ClientInfo) : this(KtorTransport(http), address, clientInfo)

    private val timeoutMs = timeoutMs
    @kotlin.concurrent.Volatile
    private var currentSession: EmbySession? = session

    val http: EmbyHttp = EmbyHttp(
        transport = transport,
        apiBase = apiBaseOf(address),
        headers = { buildEmbyHeaders(identity, AuthState(currentSession?.userId, currentSession?.accessToken)) },
        timeoutMs = timeoutMs,
        retry = retry,
        sleep = sleep,
        onUnauthorized = onUnauthorized,
        logger = logger,
    )



    val session: EmbySession? get() = currentSession

    fun setSession(session: EmbySession?) {
        currentSession = session
    }

    val isAuthenticated: Boolean get() = !currentSession?.accessToken.isNullOrEmpty()


    val userId: String? get() = currentSession?.userId


    val accessToken: String? get() = currentSession?.accessToken


    fun requireUserId(): String = currentSession?.userId?.takeIf { it.isNotEmpty() }
        ?: throw EmbyException(EmbyException.Kind.Config, "Not signed in")

    val apiBase: String get() = apiBaseOf(address)


    val urlContext: UrlContext get() = UrlContext(apiBase, currentSession?.accessToken, identity.deviceId)


    fun streamHeaders(): Map<String, String> {
        val h = LinkedHashMap<String, String>()
        currentSession?.accessToken?.takeIf { it.isNotEmpty() }?.let { h["X-Emby-Token"] = it }
        identity.userAgent?.takeIf { it.isNotEmpty() }?.let { h["User-Agent"] = it }
        h.putAll(identity.extraHeaders)
        return h
    }

    private fun uid(): String = seg(requireUserId())



    suspend fun getPublicInfo(): PublicSystemInfo = http.get("/System/Info/Public")

    suspend fun getCurrentUser(): UserDto = http.get("/Users/${uid()}")





    suspend fun authenticateByName(username: String, password: String): AuthResult {
        val login = com.gugugaga.core.authenticateByName(address, identity, username, password, transport, timeoutMs, logger)
        currentSession = login.session
        return login.raw
    }


    suspend fun logout() {
        val session = currentSession ?: return
        try {
            com.gugugaga.core.logout(address, identity, session, transport)
        } finally {
            currentSession = null
        }
    }




    suspend fun getViews(o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        http.get("/Users/${uid()}/Views", reqOpts(mapOf("IncludeExternalContent" to false), o))


    suspend fun getViewList(o: ItemsRequestOptions? = null): List<BaseItemDto> = getViews(o).items


    suspend fun getItems(query: LibraryQuery = LibraryQuery(), o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> {

        val q = if (query.recursive == null && !query.includeItemTypes.isNullOrEmpty()) query.copy(recursive = true) else query
        return http.get("/Users/${uid()}/Items", reqOpts(toQueryParams(q) + itemOptionParams(o), o))
    }


    suspend fun getItem(itemId: String, o: ItemsRequestOptions? = null): BaseItemDto =
        http.get("/Users/${uid()}/Items/${seg(itemId)}", reqOpts(itemOptionParams(o, ItemFields.detail), o))

    suspend fun getItemsByIds(ids: List<String>, o: ItemsRequestOptions? = null): List<BaseItemDto> {
        if (ids.isEmpty()) return emptyList()
        val res: QueryResult<BaseItemDto> = http.get("/Users/${uid()}/Items", reqOpts(linkedMapOf<String, Any?>("Ids" to ids) + itemOptionParams(o), o))
        return res.items
    }


    suspend fun getResume(
        parentId: String? = null,
        limit: Int = 12,
        startIndex: Int? = null,
        mediaTypes: List<String> = listOf("Video"),
        includeItemTypes: List<String>? = null,
        o: ItemsRequestOptions? = null,
    ): QueryResult<BaseItemDto> = http.get(
        "/Users/${uid()}/Items/Resume",
        reqOpts(
            linkedMapOf<String, Any?>(
                "ParentId" to parentId,
                "Limit" to limit,
                "StartIndex" to startIndex,
                "Recursive" to true,
                "MediaTypes" to mediaTypes,
                "IncludeItemTypes" to includeItemTypes,
            ) + itemOptionParams(o),
            o,
        ),
    )


    suspend fun getLatest(
        parentId: String? = null,
        limit: Int = 16,
        includeItemTypes: List<String>? = null,
        groupItems: Boolean = true,
        isPlayed: Boolean? = null,
        o: ItemsRequestOptions? = null,
    ): List<BaseItemDto> = http.get(
        "/Users/${uid()}/Items/Latest",
        reqOpts(
            linkedMapOf<String, Any?>(
                "ParentId" to parentId,
                "Limit" to limit,
                "IncludeItemTypes" to includeItemTypes,
                "GroupItems" to groupItems,
                "IsPlayed" to isPlayed,
            ) + itemOptionParams(o),
            o,
        ),
    )


    suspend fun getNextUp(
        seriesId: String? = null,
        parentId: String? = null,
        limit: Int = 12,
        startIndex: Int? = null,
        o: ItemsRequestOptions? = null,
    ): QueryResult<BaseItemDto> = http.get(
        "/Shows/NextUp",
        reqOpts(
            linkedMapOf<String, Any?>(
                "UserId" to requireUserId(),
                "SeriesId" to seriesId,
                "ParentId" to parentId,
                "Limit" to limit,
                "StartIndex" to startIndex,
            ) + itemOptionParams(o),
            o,
        ),
    )


    suspend fun getUpcoming(limit: Int = 60, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> = http.get(
        "/Shows/Upcoming",
        reqOpts(
            linkedMapOf<String, Any?>(
                "UserId" to requireUserId(),
                "Limit" to limit,
                "Fields" to ((o?.fields ?: ItemFields.card) + "PremiereDate"),
            ),
            o,
        ),
    )


    suspend fun getItemCounts(): ItemCounts = http.get("/Items/Counts", RequestOptions(query = mapOf("UserId" to requireUserId())))

    suspend fun getSeasons(seriesId: String, isSpecialSeason: Boolean? = null, isMissing: Boolean? = null, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        http.get(
            "/Shows/${seg(seriesId)}/Seasons",
            reqOpts(
                linkedMapOf<String, Any?>("UserId" to requireUserId(), "IsSpecialSeason" to isSpecialSeason, "IsMissing" to isMissing) + itemOptionParams(o),
                o,
            ),
        )

    suspend fun getEpisodes(
        seriesId: String,
        seasonId: String? = null,

        season: Int? = null,
        isMissing: Boolean? = null,
        startItemId: String? = null,
        startIndex: Int? = null,
        limit: Int? = null,
        sortBy: String? = null,
        sortOrder: String? = null,
        o: ItemsRequestOptions? = null,
    ): QueryResult<BaseItemDto> = http.get(
        "/Shows/${seg(seriesId)}/Episodes",
        reqOpts(
            linkedMapOf<String, Any?>(
                "UserId" to requireUserId(),
                "SeasonId" to seasonId,
                "Season" to season,
                "IsMissing" to isMissing,
                "StartItemId" to startItemId,
                "StartIndex" to startIndex,
                "Limit" to limit,
                "SortBy" to sortBy,
                "SortOrder" to sortOrder,
            ) + itemOptionParams(o, listOf("PrimaryImageAspectRatio", "Overview", "MediaStreams")),
            o,
        ),
    )

    suspend fun getSimilar(itemId: String, limit: Int = 12, includeItemTypes: List<String>? = null, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        http.get(
            "/Items/${seg(itemId)}/Similar",
            reqOpts(
                linkedMapOf<String, Any?>("UserId" to requireUserId(), "Limit" to limit, "IncludeItemTypes" to includeItemTypes) + itemOptionParams(o),
                o,
            ),
        )


    suspend fun getSpecialFeatures(itemId: String, o: ItemsRequestOptions? = null): List<BaseItemDto> = getItemExtras(itemId, "SpecialFeatures", o)

    suspend fun getLocalTrailers(itemId: String, o: ItemsRequestOptions? = null): List<BaseItemDto> = getItemExtras(itemId, "LocalTrailers", o)

    private fun unwrapItems(el: JsonElement): List<BaseItemDto> = when (el) {
        is JsonArray -> el.map { EmbyJson.decodeFromJsonElement(BaseItemDto.serializer(), it) }
        is JsonObject -> (el["Items"] as? JsonArray)?.map { EmbyJson.decodeFromJsonElement(BaseItemDto.serializer(), it) } ?: emptyList()
        else -> emptyList()
    }

    private suspend fun getItemExtras(itemId: String, kind: String, o: ItemsRequestOptions?): List<BaseItemDto> {
        val userId = requireUserId()
        return try {
            unwrapItems(http.get<JsonElement>("/Users/${seg(userId)}/Items/${seg(itemId)}/$kind", reqOpts(null, o)))
        } catch (e: EmbyException) {
            if (e.kind != EmbyException.Kind.NotFound) throw e
            unwrapItems(http.get<JsonElement>("/Items/${seg(itemId)}/$kind", reqOpts(mapOf("UserId" to userId), o)))
        }
    }


    suspend fun getAncestors(itemId: String, o: ItemsRequestOptions? = null): List<BaseItemDto> =
        http.get("/Items/${seg(itemId)}/Ancestors", reqOpts(mapOf("UserId" to requireUserId()), o))


    suspend fun getBoxSetItems(boxSetId: String, query: LibraryQuery = LibraryQuery(), o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        getItems(query.copy(parentId = boxSetId), o)


    suspend fun getPlaylistItems(playlistId: String, startIndex: Int? = null, limit: Int? = null, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        http.get(
            "/Playlists/${seg(playlistId)}/Items",
            reqOpts(linkedMapOf<String, Any?>("UserId" to requireUserId(), "StartIndex" to startIndex, "Limit" to limit) + itemOptionParams(o), o),
        )




    suspend fun getPlayedHistory(startIndex: Int = 0, limit: Int = 40, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        getItems(
            LibraryQuery(
                status = listOf("IsPlayed"),
                recursive = true,
                includeItemTypes = listOf("Movie", "Episode"),
                sortBy = listOf("DatePlayed"),
                sortOrder = DESCENDING,
                startIndex = startIndex,
                limit = limit,
            ),
            o ?: ItemsRequestOptions(fields = ItemFields.card + "MediaStreams"),
        )





    suspend fun getWatchHistory(resumeLimit: Int = 40, startIndex: Int = 0, limit: Int = 40): List<BaseItemDto> {
        val opts = ItemsRequestOptions(fields = ItemFields.card + "MediaStreams")
        val resume = getResume(limit = resumeLimit, o = opts).items
        val played = getPlayedHistory(startIndex, limit, opts).items
        return mergeHistory(resume, played)
    }


    suspend fun getFavorites(sortKey: String = "added", limit: Int = 300, o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> {
        val spec = FAVORITE_SORTS.firstOrNull { it.key == sortKey } ?: FAVORITE_SORTS[0]
        return getItems(
            LibraryQuery(
                status = listOf("IsFavorite"),
                recursive = true,
                includeItemTypes = listOf("Movie", "Series", "BoxSet", "Episode"),
                sortBy = spec.sortBy,
                sortOrder = spec.order,
                limit = limit,
            ),
            o ?: ItemsRequestOptions(fields = ItemFields.card + "MediaStreams"),
        )
    }




    suspend fun search(
        term: String,
        limit: Int = 24,
        startIndex: Int? = null,
        includeItemTypes: List<String>? = null,
        includePeople: Boolean = true,
        includeMedia: Boolean = true,
        includeGenres: Boolean = false,
        includeStudios: Boolean = false,
        timeoutMs: Long? = null,
    ): SearchHintResult = http.get(
        "/Search/Hints",
        RequestOptions(
            query = linkedMapOf(
                "SearchTerm" to jsTrim(term),
                "UserId" to requireUserId(),
                "Limit" to limit,
                "StartIndex" to startIndex,
                "IncludeItemTypes" to includeItemTypes,
                "IncludePeople" to includePeople,
                "IncludeMedia" to includeMedia,
                "IncludeGenres" to includeGenres,
                "IncludeStudios" to includeStudios,
                "IncludeArtists" to false,
            ),
            timeoutMs = timeoutMs,
        ),
    )


    suspend fun searchItems(term: String, query: LibraryQuery = LibraryQuery(), o: ItemsRequestOptions? = null): QueryResult<BaseItemDto> =
        getItems(LibraryQuery(recursive = true, limit = 50).mergedWith(query).copy(searchTerm = term), o)




    suspend fun getNamedList(kind: NamedListKind, o: NamedListOptions = NamedListOptions()): QueryResult<BaseItemDto> = http.get(
        "/${kind.name}",
        reqOpts(
            linkedMapOf<String, Any?>(
                "UserId" to requireUserId(),
                "ParentId" to o.parentId,
                "IncludeItemTypes" to o.includeItemTypes,
                "SearchTerm" to o.searchTerm,
                "PersonTypes" to o.personTypes,
                "Recursive" to true,
                "SortBy" to (o.sortBy ?: if (kind == NamedListKind.Years) null else "SortName"),
                "SortOrder" to (o.sortOrder ?: if (kind == NamedListKind.Years) DESCENDING else ASCENDING),
                "StartIndex" to o.startIndex,
                "Limit" to o.limit,
            ) + itemOptionParams(o.request, emptyList()),
            o.request,
        ),
    )

    suspend fun getGenres(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.Genres, o)
    suspend fun getStudios(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.Studios, o)
    suspend fun getPersons(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.Persons, o)
    suspend fun getYears(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.Years, o)
    suspend fun getTags(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.Tags, o)
    suspend fun getOfficialRatings(o: NamedListOptions = NamedListOptions()) = getNamedList(NamedListKind.OfficialRatings, o)


    suspend fun getFilterOptions(scope: FilterScope = FilterScope(), codecs: Boolean = false, probe4K: Boolean = false): FilterOptions =
        getFilterOptions(http, requireUserId(), scope, codecs, probe4K)


    suspend fun searchPeople(term: String, scope: FilterScope = FilterScope(), personTypes: List<String>? = null, limit: Int = 20): List<PersonResult> =
        searchPeople(http, requireUserId(), term, scope, personTypes, limit)


    suspend fun getNamePrefixes(scope: FilterScope = FilterScope()): Set<String>? = getNamePrefixes(http, requireUserId(), scope)



    suspend fun setFavorite(itemId: String, favorite: Boolean): UserItemDataDto {
        val path = "/Users/${uid()}/FavoriteItems/${seg(itemId)}"
        return if (favorite) http.post(path) else http.delete(path)
    }





    suspend fun hideFromResume(itemId: String, hide: Boolean = true): UserItemDataDto =
        http.post("/Users/${uid()}/Items/${seg(itemId)}/HideFromResume", RequestOptions(query = mapOf("Hide" to hide.toString())))


    suspend fun setPlayed(itemId: String, played: Boolean, datePlayedMs: Long? = null): UserItemDataDto {
        val path = "/Users/${uid()}/PlayedItems/${seg(itemId)}"
        if (!played) return http.delete(path)
        return http.post(path, RequestOptions(query = mapOf("DatePlayed" to datePlayedMs?.let { formatEmbyDate(it) })))
    }


    suspend fun setLike(itemId: String, likes: Boolean?): UserItemDataDto {
        val path = "/Users/${uid()}/Items/${seg(itemId)}/Rating"
        return if (likes == null) http.delete(path) else http.post(path, RequestOptions(query = mapOf("Likes" to likes)))
    }



    suspend fun refreshItem(
        itemId: String,
        metadataRefreshMode: String = "Default",
        imageRefreshMode: String = "Default",
        replaceAllMetadata: Boolean = false,
        replaceAllImages: Boolean = false,
    ) {
        http.send(
            "POST",
            "/Items/${seg(itemId)}/Refresh",
            RequestOptions(
                query = mapOf(
                    "MetadataRefreshMode" to metadataRefreshMode,
                    "ImageRefreshMode" to imageRefreshMode,
                    "ReplaceAllMetadata" to replaceAllMetadata,
                    "ReplaceAllImages" to replaceAllImages,
                ),
            ),
        )
    }

    suspend fun scanItem(itemId: String) {
        http.send(
            "POST",
            "/Items/${seg(itemId)}/Refresh",
            RequestOptions(query = mapOf("Recursive" to true)),
        )
    }

    suspend fun refreshLibrary() {
        http.send("POST", "/Library/Refresh")
    }

    suspend fun deleteItem(itemId: String) {
        http.send("DELETE", "/Items/${seg(itemId)}")
    }

    fun getDownloadUrl(itemId: String): String =
        appendQuery(joinUrl(apiBase, "/Items/${seg(itemId)}/Download"), mapOf("api_key" to accessToken))

    suspend fun searchRemote(itemId: String, searchInfo: JsonObject, itemType: String = "Movie"): JsonArray {
        val type = (searchInfo["Type"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: itemType
        return try {
            http.post("/Items/RemoteSearch/${seg(type)}", RequestOptions(jsonBody = searchInfo))
        } catch (_: Exception) {
            refreshItem(itemId, metadataRefreshMode = "FullRefresh", imageRefreshMode = "FullRefresh", replaceAllMetadata = true, replaceAllImages = true)
            JsonArray(emptyList())
        }
    }

    suspend fun applyRemoteSearch(itemId: String, searchResult: JsonObject, replaceAllImages: Boolean = true) {
        http.send(
            "POST",
            "/Items/RemoteSearch/Apply/${seg(itemId)}",
            RequestOptions(
                query = mapOf("ReplaceAllImages" to replaceAllImages),
                jsonBody = searchResult,
            ),
        )
    }


    fun imageUrl(itemId: String, type: ImageType, o: ImageUrlOptions = ImageUrlOptions()): String = buildImageUrl(urlContext, itemId, type, o)


    fun itemImage(item: BaseItemDto, kind: ImageKind, o: ImageUrlOptions = ImageUrlOptions()): String? = itemImageUrl(urlContext, item, kind, o)

    fun personImage(person: BaseItemPerson, o: ImageUrlOptions = ImageUrlOptions()): String? = personImageUrl(urlContext, person, o)

    fun personImage(personId: String, primaryImageTag: String?, o: ImageUrlOptions = ImageUrlOptions()): String? = personImageUrl(urlContext, personId, primaryImageTag, o)

    fun userImage(userId: String, tag: String? = null, o: ImageUrlOptions = ImageUrlOptions()): String = userImageUrl(urlContext, userId, tag, o)

    fun chapterImage(itemId: String, chapterSourceIndex: Int, tag: String? = null, o: ImageUrlOptions = ImageUrlOptions()): String =
        chapterImageUrl(urlContext, itemId, chapterSourceIndex, tag, o)

    fun subtitleUrl(itemId: String, mediaSourceId: String, streamIndex: Int, format: String): String =
        buildSubtitleUrl(urlContext, itemId, mediaSourceId, streamIndex, format)



    suspend fun getPlaybackInfo(itemId: String, o: PlaybackInfoOptions): PlaybackInfoResponse = fetchPlaybackInfo(http, requireUserId(), itemId, o)


    fun resolvePlayback(playbackInfo: PlaybackInfoResponse, prefs: PlaybackPrefs): ResolvedPlayback =
        resolvePlayback(playbackInfo, prefs, ResolveContext(urlContext, streamHeaders()))









    fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch? = null): ResolvedPlayback? {
        if (!isUnprobedStrmFastPath(item, prefs)) return null
        return directStrmFromRecord(item, prefs, caps)
    }








    fun resolveStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch? = null): ResolvedPlayback? {
        if (!isAnalysedStrmFromRecord(item, prefs)) return null
        return directStrmFromRecord(item, prefs, caps)
    }

    private fun directStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? {
        val source = pickMediaSource(item.mediaSources, prefs.mediaSourceId) ?: return null
        val profile = prefs.deviceProfile ?: buildDeviceProfile(prefs.engine, caps, null, prefs.maxBitrate, switchesAudioTracks = prefs.switchesAudioTracks)
        val r = resolvePlayback(PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = null), prefs.copy(deviceProfile = profile))
        return r.takeIf { it.mode == PlaybackMode.Direct && it.candidates.firstOrNull()?.kind == "strm-target" }
    }












    suspend fun preparePlayback(
        prefs: PlaybackPrefs,
        caps: PlaybackCapsPatch? = null,
        webHevc: Boolean? = null,
        retryRemoteTranscode: Boolean = true,
        remoteRetryDelayMs: Long = 600,
    ): PreparedPlayback {
        val itemId = prefs.itemId
        val profile = prefs.deviceProfile ?: buildDeviceProfile(prefs.engine, caps, webHevc, prefs.maxBitrate, switchesAudioTracks = prefs.switchesAudioTracks)
        val infoOpts = PlaybackInfoOptions(
            deviceProfile = profile,
            mediaSourceId = prefs.mediaSourceId,
            audioStreamIndex = prefs.audioStreamIndex,
            subtitleStreamIndex = prefs.subtitleStreamIndex,
            maxStreamingBitrate = prefs.maxBitrate,
            enableDirectPlay = if (prefs.forceTranscode) false else null,
            enableDirectStream = if (prefs.forceTranscode) false else null,
        )
        var playbackInfo = getPlaybackInfo(itemId, infoOpts)
        val withProfile = prefs.copy(deviceProfile = profile)
        var resolved = resolvePlayback(playbackInfo, withProfile)


        val canDecodeRemote = prefs.engine == EngineId.Mpv || prefs.engine == EngineId.Exoplayer || prefs.engine == EngineId.Vlc
        if (retryRemoteTranscode && canDecodeRemote && resolved.isRemote && resolved.mode == PlaybackMode.Transcode && !prefs.forceTranscode && !prefs.directOnly) {
            sleep(remoteRetryDelayMs)
            try {
                val retried = getPlaybackInfo(itemId, infoOpts)
                resolved = resolvePlayback(retried, withProfile)
                playbackInfo = retried
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                if (e.kind == EmbyException.Kind.Aborted || e.kind == EmbyException.Kind.Unauthorized) throw e

            }
        }
        var finalInfo = playbackInfo

        if (resolved.mode == PlaybackMode.Transcode && resolved.synthesizedUrl && !prefs.forceTranscode) {
            try {
                val subtitleIndex = resolved.subtitleStreamIndex ?: -1
                val second = getPlaybackInfo(
                    itemId,
                    infoOpts.copy(
                        mediaSourceId = resolved.mediaSource.id,
                        audioStreamIndex = resolved.audioStreamIndex,
                        subtitleStreamIndex = subtitleIndex,
                        enableDirectPlay = false,
                        enableDirectStream = false,
                    ),
                )
                val again = resolvePlayback(
                    second,
                    withProfile.copy(mediaSourceId = resolved.mediaSource.id, audioStreamIndex = resolved.audioStreamIndex, subtitleStreamIndex = subtitleIndex),
                )
                if (!again.synthesizedUrl) {
                    resolved = again
                    finalInfo = second
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                if (e.kind == EmbyException.Kind.Aborted || e.kind == EmbyException.Kind.Unauthorized) throw e

            }
        }
        return PreparedPlayback(resolved, finalInfo, profile)
    }



    suspend fun reportPlaybackStart(info: PlaybackProgressInfo) {
        http.send("POST", "/Sessions/Playing", RequestOptions(jsonBody = EmbyJson.encodeToJsonElement(PlaybackProgressInfo.serializer(), info), timeoutMs = 10_000, retry = RetryMode.Always))
    }

    suspend fun reportPlaybackProgress(info: PlaybackProgressInfo) {
        http.send("POST", "/Sessions/Playing/Progress", RequestOptions(jsonBody = EmbyJson.encodeToJsonElement(PlaybackProgressInfo.serializer(), info), timeoutMs = 8_000, retry = RetryMode.Never))
    }

    suspend fun reportPlaybackStopped(info: PlaybackStopInfo) {
        http.send("POST", "/Sessions/Playing/Stopped", RequestOptions(jsonBody = EmbyJson.encodeToJsonElement(PlaybackStopInfo.serializer(), info), timeoutMs = 10_000, retry = RetryMode.Always))
    }


    suspend fun pingPlaySession(playSessionId: String) {
        http.send("POST", "/Sessions/Playing/Ping", RequestOptions(query = mapOf("PlaySessionId" to playSessionId), timeoutMs = 8_000, retry = RetryMode.Never))
    }


    suspend fun stopTranscoding(playSessionId: String) {
        http.send(
            "DELETE",
            "/Videos/ActiveEncodings",
            RequestOptions(query = linkedMapOf("DeviceId" to identity.deviceId, "PlaySessionId" to playSessionId), timeoutMs = 8_000, retry = RetryMode.Never),
        )
    }





    fun createReporter(
        scope: CoroutineScope,
        resolved: ResolvedPlayback,
        getState: () -> PlaybackState,
        intervalMs: Long = 10_000,
        canSeek: Boolean = true,
        onError: ((Throwable, ReportPhase) -> Unit)? = null,
    ): PlaybackReporter = PlaybackReporter(
        scope = scope,
        transport = ReportTransport(
            reportStart = { reportPlaybackStart(it) },
            reportProgress = { reportPlaybackProgress(it) },
            reportStopped = { reportPlaybackStopped(it) },
            stopTranscoding = { stopTranscoding(it) },
        ),
        resolved = resolved,
        getState = getState,
        intervalMs = intervalMs,
        canSeek = canSeek,
        onError = onError,
    )







    suspend fun getDanmakuMatchInput(itemId: String): DanmakuMatchInput {
        val fields = listOf("ProviderIds", "Path", "OriginalTitle", "PremiereDate", "MediaSources")
        val item = getItem(itemId, ItemsRequestOptions(fields = fields, enableImages = false, enableUserData = false))
        var series: BaseItemDto? = null
        if ((item.type == "Episode" || item.type == "Season") && !item.seriesId.isNullOrEmpty()) {
            try {
                series = getItem(
                    item.seriesId,
                    ItemsRequestOptions(fields = listOf("ProviderIds", "OriginalTitle", "PremiereDate"), enableImages = false, enableUserData = false),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                if (e.kind == EmbyException.Kind.Aborted || e.kind == EmbyException.Kind.Unauthorized) throw e

            }
        }
        return toDanmakuMatchInput(item, series)
    }






    suspend fun getDanmakuMatchInputWithSeasons(itemId: String): DanmakuMatchInput {
        val input = getDanmakuMatchInput(itemId)
        val seriesId = input.seriesId?.takeIf { input.kind == "episode" || input.kind == "season" } ?: return input
        return seriesSeasonFacts(seriesId)?.let { input.withSeasonFacts(it) } ?: input
    }


    private val seasonFactsCache = LinkedHashMap<String, SeriesSeasonFacts>()
    private val seasonFactsLock = kotlinx.coroutines.sync.Mutex()






    suspend fun seriesSeasonFacts(seriesId: String): SeriesSeasonFacts? {
        seasonFactsLock.withLock { seasonFactsCache[seriesId] }?.let { return it }
        val facts = try {
            val genres = getItem(seriesId, ItemsRequestOptions(fields = listOf("Genres"), enableImages = false, enableUserData = false)).genres
            val list = getEpisodes(seriesId, o = ItemsRequestOptions(fields = listOf("PremiereDate"), enableImages = false, enableUserData = false)).items
            seriesSeasonFactsOf(list).copy(genres = genres)
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            if (e.kind == EmbyException.Kind.Aborted || e.kind == EmbyException.Kind.Unauthorized) throw e
            return null
        }
        seasonFactsLock.withLock {
            if (seasonFactsCache.size >= 16) seasonFactsCache.remove(seasonFactsCache.keys.first())
            seasonFactsCache[seriesId] = facts
        }
        return facts
    }


    suspend fun getJson(path: String, query: QueryParams? = null): JsonElement = http.get(path, RequestOptions(query = query))

}


private fun LibraryQuery.mergedWith(other: LibraryQuery): LibraryQuery = LibraryQuery(
    parentId = other.parentId ?: parentId,
    includeItemTypes = other.includeItemTypes ?: includeItemTypes,
    excludeItemTypes = other.excludeItemTypes ?: excludeItemTypes,
    mediaTypes = other.mediaTypes ?: mediaTypes,
    recursive = other.recursive ?: recursive,
    groupIntoCollections = other.groupIntoCollections ?: groupIntoCollections,
    searchTerm = other.searchTerm ?: searchTerm,
    status = other.status ?: status,
    features = other.features ?: features,
    quality = other.quality ?: quality,
    videoTypes = other.videoTypes ?: videoTypes,
    containers = other.containers ?: containers,
    videoCodecs = other.videoCodecs ?: videoCodecs,
    audioCodecs = other.audioCodecs ?: audioCodecs,
    subtitleCodecs = other.subtitleCodecs ?: subtitleCodecs,
    extendedVideoTypes = other.extendedVideoTypes ?: extendedVideoTypes,
    genres = other.genres ?: genres,
    tags = other.tags ?: tags,
    excludeTags = other.excludeTags ?: excludeTags,
    years = other.years ?: years,
    officialRatings = other.officialRatings ?: officialRatings,
    studioIds = other.studioIds ?: studioIds,
    personIds = other.personIds ?: personIds,
    personTypes = other.personTypes ?: personTypes,
    minCommunityRating = other.minCommunityRating ?: minCommunityRating,
    minCriticRating = other.minCriticRating ?: minCriticRating,
    seriesStatus = other.seriesStatus ?: seriesStatus,
    parentIndexNumber = other.parentIndexNumber ?: parentIndexNumber,
    minIndexNumber = other.minIndexNumber ?: minIndexNumber,
    sortBy = other.sortBy ?: sortBy,
    sortOrder = other.sortOrder ?: sortOrder,
    nameStartsWith = other.nameStartsWith ?: nameStartsWith,
    nameStartsWithOrGreater = other.nameStartsWithOrGreater ?: nameStartsWithOrGreater,
    nameLessThan = other.nameLessThan ?: nameLessThan,
    startIndex = other.startIndex ?: startIndex,
    limit = other.limit ?: limit,
)
