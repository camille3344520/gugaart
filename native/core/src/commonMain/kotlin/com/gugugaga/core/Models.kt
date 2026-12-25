package com.gugugaga.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject











typealias EmbyId = String
typealias Ticks = Long


object ItemKind {
    const val Movie = "Movie"
    const val Series = "Series"
    const val Season = "Season"
    const val Episode = "Episode"
    const val BoxSet = "BoxSet"
    const val Playlist = "Playlist"
    const val Folder = "Folder"
    const val CollectionFolder = "CollectionFolder"
    const val UserView = "UserView"
    const val Video = "Video"
    const val MusicVideo = "MusicVideo"
    const val Trailer = "Trailer"
    const val Person = "Person"
    const val Genre = "Genre"
    const val Studio = "Studio"
    const val Tag = "Tag"
    const val Audio = "Audio"
}

@Serializable
enum class ImageType {
    Primary, Art, Backdrop, Banner, Logo, Thumb, Disc, Box, Screenshot, Menu, Chapter, BoxRear, Thumbnail,
}

object VideoTypeName {
    const val VideoFile = "VideoFile"
    const val BluRay = "BluRay"
    const val Dvd = "Dvd"
    const val Iso = "Iso"
    const val HdDvd = "HdDvd"
}

@Serializable
enum class PlayMethod { Transcode, DirectStream, DirectPlay }

@Serializable
data class QueryResult<T>(
    @SerialName("Items") val items: List<T> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
    @SerialName("StartIndex") val startIndex: Int? = null,
)

@Serializable
data class NameIdPair(
    @SerialName("Name") val name: String = "",
    @SerialName("Id") val id: EmbyId = "",
)


@Serializable
data class NameLongIdPair(
    @SerialName("Name") val name: String = "",
    @SerialName("Id") val id: String = "",
)

@Serializable
data class UserItemDataDto(
    @SerialName("Rating") val rating: Double? = null,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
    @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null,
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Ticks? = null,
    @SerialName("PlayCount") val playCount: Int? = null,
    @SerialName("IsFavorite") val isFavorite: Boolean? = null,

    @SerialName("Likes") val likes: Boolean? = null,
    @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
    @SerialName("Played") val played: Boolean? = null,
    @SerialName("Key") val key: String? = null,
    @SerialName("ItemId") val itemId: EmbyId? = null,
)


object MarkerType {
    const val Chapter = "Chapter"
    const val IntroStart = "IntroStart"
    const val IntroEnd = "IntroEnd"
    const val CreditsStart = "CreditsStart"
}

@Serializable
data class ChapterInfo(
    @SerialName("StartPositionTicks") val startPositionTicks: Ticks = 0,
    @SerialName("Name") val name: String? = null,
    @SerialName("ImageTag") val imageTag: String? = null,

    @SerialName("MarkerType") val markerType: String? = null,
    @SerialName("ChapterIndex") val chapterIndex: Int? = null,
)

@Serializable
data class BaseItemPerson(
    @SerialName("Name") val name: String = "",
    @SerialName("Id") val id: EmbyId = "",
    @SerialName("Role") val role: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
)

@Serializable
data class MediaUrl(
    @SerialName("Url") val url: String = "",
    @SerialName("Name") val name: String? = null,
)

@Serializable
data class ExternalUrl(
    @SerialName("Name") val name: String = "",
    @SerialName("Url") val url: String = "",
)

@Serializable
data class MediaStream(
    @SerialName("Index") val index: Int = 0,

    @SerialName("Type") val type: String = "",
    @SerialName("Codec") val codec: String? = null,
    @SerialName("CodecTag") val codecTag: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("DisplayTitle") val displayTitle: String? = null,
    @SerialName("DisplayLanguage") val displayLanguage: String? = null,
    @SerialName("Comment") val comment: String? = null,
    @SerialName("Profile") val profile: String? = null,
    @SerialName("Level") val level: Double? = null,
    @SerialName("BitRate") val bitRate: Long? = null,
    @SerialName("BitDepth") val bitDepth: Int? = null,
    @SerialName("RefFrames") val refFrames: Int? = null,
    @SerialName("Channels") val channels: Int? = null,
    @SerialName("ChannelLayout") val channelLayout: String? = null,
    @SerialName("SampleRate") val sampleRate: Int? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("AspectRatio") val aspectRatio: String? = null,
    @SerialName("AverageFrameRate") val averageFrameRate: Double? = null,
    @SerialName("RealFrameRate") val realFrameRate: Double? = null,
    @SerialName("PixelFormat") val pixelFormat: String? = null,
    @SerialName("IsInterlaced") val isInterlaced: Boolean? = null,
    @SerialName("IsAnamorphic") val isAnamorphic: Boolean? = null,
    @SerialName("IsAVC") val isAvc: Boolean? = null,
    @SerialName("IsDefault") val isDefault: Boolean? = null,
    @SerialName("IsForced") val isForced: Boolean? = null,
    @SerialName("IsHearingImpaired") val isHearingImpaired: Boolean? = null,
    @SerialName("IsExternal") val isExternal: Boolean? = null,
    @SerialName("IsExternalUrl") val isExternalUrl: Boolean? = null,
    @SerialName("IsTextSubtitleStream") val isTextSubtitleStream: Boolean? = null,
    @SerialName("SupportsExternalStream") val supportsExternalStream: Boolean? = null,
    @SerialName("Path") val path: String? = null,

    @SerialName("DeliveryMethod") val deliveryMethod: String? = null,
    @SerialName("DeliveryUrl") val deliveryUrl: String? = null,
    @SerialName("DeliveryFormat") val deliveryFormat: String? = null,

    @SerialName("ColorTransfer") val colorTransfer: String? = null,
    @SerialName("ColorPrimaries") val colorPrimaries: String? = null,
    @SerialName("ColorSpace") val colorSpace: String? = null,

    @SerialName("VideoRange") val videoRange: String? = null,

    @SerialName("ExtendedVideoType") val extendedVideoType: String? = null,

    @SerialName("ExtendedVideoSubType") val extendedVideoSubType: String? = null,
    @SerialName("ExtendedVideoSubTypeDescription") val extendedVideoSubTypeDescription: String? = null,
    @SerialName("Rotation") val rotation: Int? = null,
    @SerialName("NalLengthSize") val nalLengthSize: String? = null,
    @SerialName("TimeBase") val timeBase: String? = null,
    @SerialName("Score") val score: Int? = null,
)

@Serializable
data class MediaSourceInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("ItemId") val itemId: EmbyId? = null,

    @SerialName("Protocol") val protocol: String? = null,

    @SerialName("Path") val path: String? = null,
    @SerialName("EncoderPath") val encoderPath: String? = null,
    @SerialName("EncoderProtocol") val encoderProtocol: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Size") val size: Long? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("IsRemote") val isRemote: Boolean? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Ticks? = null,
    @SerialName("SupportsDirectPlay") val supportsDirectPlay: Boolean? = null,
    @SerialName("SupportsDirectStream") val supportsDirectStream: Boolean? = null,
    @SerialName("SupportsTranscoding") val supportsTranscoding: Boolean? = null,
    @SerialName("IsInfiniteStream") val isInfiniteStream: Boolean? = null,
    @SerialName("RequiresOpening") val requiresOpening: Boolean? = null,
    @SerialName("OpenToken") val openToken: String? = null,
    @SerialName("RequiresClosing") val requiresClosing: Boolean? = null,
    @SerialName("LiveStreamId") val liveStreamId: String? = null,
    @SerialName("RequiresLooping") val requiresLooping: Boolean? = null,
    @SerialName("Video3DFormat") val video3DFormat: String? = null,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList(),
    @SerialName("Formats") val formats: List<String> = emptyList(),
    @SerialName("Bitrate") val bitrate: Long? = null,

    @SerialName("RequiredHttpHeaders") val requiredHttpHeaders: Map<String, String> = emptyMap(),

    @SerialName("TranscodingUrl") val transcodingUrl: String? = null,
    @SerialName("TranscodingSubProtocol") val transcodingSubProtocol: String? = null,
    @SerialName("TranscodingContainer") val transcodingContainer: String? = null,

    @SerialName("DirectStreamUrl") val directStreamUrl: String? = null,

    @SerialName("AddApiKeyToDirectStreamUrl") val addApiKeyToDirectStreamUrl: Boolean? = null,

    @SerialName("TranscodeReasons") val transcodeReasons: List<String>? = null,
    @SerialName("HasMixedProtocols") val hasMixedProtocols: Boolean? = null,
    @SerialName("DefaultAudioStreamIndex") val defaultAudioStreamIndex: Int? = null,
    @SerialName("DefaultSubtitleStreamIndex") val defaultSubtitleStreamIndex: Int? = null,
    @SerialName("ETag") val eTag: String? = null,
    @SerialName("Chapters") val chapters: List<ChapterInfo> = emptyList(),
    @SerialName("Timestamp") val timestamp: String? = null,
    @SerialName("VideoType") val videoType: String? = null,
    @SerialName("IsoType") val isoType: String? = null,
) {

    override fun toString(): String = "MediaSourceInfo(id=$id, container=$container, protocol=$protocol, remote=$isRemote)"
}

@Serializable
data class BaseItemDto(
    @SerialName("Id") val id: EmbyId = "",
    @SerialName("Name") val name: String = "",
    @SerialName("ServerId") val serverId: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("MediaType") val mediaType: String? = null,
    @SerialName("OriginalTitle") val originalTitle: String? = null,
    @SerialName("SortName") val sortName: String? = null,
    @SerialName("ForcedSortName") val forcedSortName: String? = null,
    @SerialName("Etag") val etag: String? = null,
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("PremiereDate") val premiereDate: String? = null,
    @SerialName("EndDate") val endDate: String? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("Overview") val overview: String? = null,
    @SerialName("Taglines") val taglines: List<String> = emptyList(),
    @SerialName("Genres") val genres: List<String> = emptyList(),
    @SerialName("GenreItems") val genreItems: List<NameLongIdPair> = emptyList(),
    @SerialName("Tags") val tags: List<String> = emptyList(),
    @SerialName("TagItems") val tagItems: List<NameLongIdPair> = emptyList(),
    @SerialName("Studios") val studios: List<NameLongIdPair> = emptyList(),
    @SerialName("People") val people: List<BaseItemPerson> = emptyList(),
    @SerialName("ProductionLocations") val productionLocations: List<String> = emptyList(),
    @SerialName("OfficialRating") val officialRating: String? = null,
    @SerialName("CustomRating") val customRating: String? = null,
    @SerialName("CommunityRating") val communityRating: Double? = null,
    @SerialName("CriticRating") val criticRating: Double? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Ticks? = null,
    @SerialName("ProviderIds") val providerIds: Map<String, String?> = emptyMap(),
    @SerialName("ExternalUrls") val externalUrls: List<ExternalUrl> = emptyList(),
    @SerialName("RemoteTrailers") val remoteTrailers: List<MediaUrl> = emptyList(),
    @SerialName("Path") val path: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Width") val width: Int? = null,
    @SerialName("Height") val height: Int? = null,
    @SerialName("IsFolder") val isFolder: Boolean? = null,
    @SerialName("ParentId") val parentId: EmbyId? = null,

    @SerialName("CollectionType") val collectionType: String? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("RecursiveItemCount") val recursiveItemCount: Int? = null,
    @SerialName("LocalTrailerCount") val localTrailerCount: Int? = null,
    @SerialName("SpecialFeatureCount") val specialFeatureCount: Int? = null,
    @SerialName("PartCount") val partCount: Int? = null,
    @SerialName("HasSubtitles") val hasSubtitles: Boolean? = null,
    @SerialName("CanDelete") val canDelete: Boolean? = null,
    @SerialName("CanDownload") val canDownload: Boolean? = null,
    @SerialName("SupportsResume") val supportsResume: Boolean? = null,

    @SerialName("PlayAccess") val playAccess: String? = null,

    @SerialName("LocationType") val locationType: String? = null,
    @SerialName("ExtraType") val extraType: String? = null,
    @SerialName("Video3DFormat") val video3DFormat: String? = null,

    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesId") val seriesId: EmbyId? = null,
    @SerialName("SeasonName") val seasonName: String? = null,
    @SerialName("SeasonId") val seasonId: EmbyId? = null,
    @SerialName("SeriesPrimaryImageTag") val seriesPrimaryImageTag: String? = null,
    @SerialName("SeriesStudio") val seriesStudio: String? = null,
    @SerialName("SeriesThumbImageTag") val seriesThumbImageTag: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("IndexNumberEnd") val indexNumberEnd: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("AirsBeforeSeasonNumber") val airsBeforeSeasonNumber: Int? = null,
    @SerialName("AirsAfterSeasonNumber") val airsAfterSeasonNumber: Int? = null,
    @SerialName("AirsBeforeEpisodeNumber") val airsBeforeEpisodeNumber: Int? = null,

    @SerialName("Status") val status: String? = null,
    @SerialName("AirDays") val airDays: List<String> = emptyList(),
    @SerialName("AirTime") val airTime: String? = null,

    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: EmbyId? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("ArtistItems") val artistItems: List<NameIdPair> = emptyList(),

    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),

    @SerialName("ImageBlurHashes") val imageBlurHashes: Map<String, Map<String, String>> = emptyMap(),
    @SerialName("PrimaryImageAspectRatio") val primaryImageAspectRatio: Double? = null,
    @SerialName("ParentLogoItemId") val parentLogoItemId: EmbyId? = null,
    @SerialName("ParentLogoImageTag") val parentLogoImageTag: String? = null,
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: EmbyId? = null,
    @SerialName("ParentBackdropImageTags") val parentBackdropImageTags: List<String> = emptyList(),
    @SerialName("ParentThumbItemId") val parentThumbItemId: EmbyId? = null,
    @SerialName("ParentThumbImageTag") val parentThumbImageTag: String? = null,
    @SerialName("ParentPrimaryImageItemId") val parentPrimaryImageItemId: EmbyId? = null,
    @SerialName("ParentPrimaryImageTag") val parentPrimaryImageTag: String? = null,
    @SerialName("ParentArtItemId") val parentArtItemId: EmbyId? = null,
    @SerialName("ParentArtImageTag") val parentArtImageTag: String? = null,
    @SerialName("AlbumPrimaryImageTag") val albumPrimaryImageTag: String? = null,
    @SerialName("PrimaryImageItemId") val primaryImageItemId: EmbyId? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,

    @SerialName("UserData") val userData: UserItemDataDto? = null,
    @SerialName("MediaSources") val mediaSources: List<MediaSourceInfo> = emptyList(),
    @SerialName("MediaStreams") val mediaStreams: List<MediaStream> = emptyList(),
    @SerialName("Chapters") val chapters: List<ChapterInfo> = emptyList(),
    @SerialName("PlaylistItemId") val playlistItemId: String? = null,

    @SerialName("IsMovie") val isMovie: Boolean? = null,
    @SerialName("IsSeries") val isSeries: Boolean? = null,
    @SerialName("IsKids") val isKids: Boolean? = null,
    @SerialName("IsNews") val isNews: Boolean? = null,
    @SerialName("IsSports") val isSports: Boolean? = null,
    @SerialName("IsLive") val isLive: Boolean? = null,
) {

    fun providerId(key: String): String? = providerIds[key]


    override fun toString(): String = "BaseItemDto(id=$id, name=$name, type=$type)"
}


typealias BaseItem = BaseItemDto
typealias ItemsResult = QueryResult<BaseItemDto>





@Serializable
data class PublicSystemInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("ServerName") val serverName: String = "",
    @SerialName("Version") val version: String = "",
    @SerialName("LocalAddress") val localAddress: String? = null,
    @SerialName("WanAddress") val wanAddress: String? = null,
    @SerialName("OperatingSystem") val operatingSystem: String? = null,
    @SerialName("ProductName") val productName: String? = null,
    @SerialName("StartupWizardCompleted") val startupWizardCompleted: Boolean? = null,
)

@Serializable
data class UserPolicy(
    @SerialName("IsAdministrator") val isAdministrator: Boolean? = null,
    @SerialName("IsDisabled") val isDisabled: Boolean? = null,
    @SerialName("EnableMediaPlayback") val enableMediaPlayback: Boolean? = null,
    @SerialName("EnableVideoPlaybackTranscoding") val enableVideoPlaybackTranscoding: Boolean? = null,
    @SerialName("EnableAudioPlaybackTranscoding") val enableAudioPlaybackTranscoding: Boolean? = null,
    @SerialName("EnablePlaybackRemuxing") val enablePlaybackRemuxing: Boolean? = null,
    @SerialName("EnableContentDownloading") val enableContentDownloading: Boolean? = null,
)

@Serializable
data class UserDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("ServerId") val serverId: String? = null,
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("HasPassword") val hasPassword: Boolean? = null,
    @SerialName("HasConfiguredPassword") val hasConfiguredPassword: Boolean? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("LastLoginDate") val lastLoginDate: String? = null,
    @SerialName("LastActivityDate") val lastActivityDate: String? = null,
    @SerialName("Policy") val policy: UserPolicy? = null,
    @SerialName("Configuration") val configuration: JsonObject? = null,
)

@Serializable
data class SessionInfo(
    @SerialName("Id") val id: String = "",
    @SerialName("UserId") val userId: String? = null,
    @SerialName("UserName") val userName: String? = null,
    @SerialName("Client") val client: String? = null,
    @SerialName("DeviceName") val deviceName: String? = null,
    @SerialName("DeviceId") val deviceId: String? = null,
    @SerialName("ApplicationVersion") val applicationVersion: String? = null,
    @SerialName("ServerId") val serverId: String? = null,
)


@Serializable
data class AuthResult(
    @SerialName("User") val user: UserDto,
    @SerialName("AccessToken") val accessToken: String,
    @SerialName("ServerId") val serverId: String? = null,
    @SerialName("SessionInfo") val sessionInfo: SessionInfo? = null,
) {
    override fun toString(): String = "AuthResult(user=${user.name}, serverId=$serverId, accessToken=${Redact.MASK})"
}

typealias AuthenticationResult = AuthResult


@Serializable
data class ItemCounts(
    @SerialName("MovieCount") val movieCount: Int? = null,
    @SerialName("SeriesCount") val seriesCount: Int? = null,
    @SerialName("EpisodeCount") val episodeCount: Int? = null,
    @SerialName("BoxSetCount") val boxSetCount: Int? = null,
    @SerialName("ItemCount") val itemCount: Int? = null,
    @SerialName("TrailerCount") val trailerCount: Int? = null,
    @SerialName("MusicVideoCount") val musicVideoCount: Int? = null,
)





@Serializable
data class SearchHint(
    @SerialName("ItemId") val itemId: EmbyId = "",
    @SerialName("Id") val id: EmbyId? = null,
    @SerialName("Name") val name: String = "",
    @SerialName("MatchedTerm") val matchedTerm: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
    @SerialName("ThumbImageTag") val thumbImageTag: String? = null,
    @SerialName("ThumbImageItemId") val thumbImageItemId: EmbyId? = null,
    @SerialName("BackdropImageTag") val backdropImageTag: String? = null,
    @SerialName("BackdropImageItemId") val backdropImageItemId: EmbyId? = null,
    @SerialName("Type") val type: String = "",
    @SerialName("IsFolder") val isFolder: Boolean? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Ticks? = null,
    @SerialName("MediaType") val mediaType: String? = null,
    @SerialName("StartDate") val startDate: String? = null,
    @SerialName("EndDate") val endDate: String? = null,
    @SerialName("Series") val series: String? = null,
    @SerialName("Status") val status: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: EmbyId? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("SongCount") val songCount: Int? = null,
    @SerialName("EpisodeCount") val episodeCount: Int? = null,
    @SerialName("ChannelName") val channelName: String? = null,
    @SerialName("PrimaryImageAspectRatio") val primaryImageAspectRatio: Double? = null,
)

@Serializable
data class SearchHintResult(
    @SerialName("SearchHints") val searchHints: List<SearchHint> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
)





@Serializable
data class PlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<MediaSourceInfo> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null,

    @SerialName("ErrorCode") val errorCode: String? = null,
)


object ProfileConditionType {
    const val Equals = "Equals"
    const val NotEquals = "NotEquals"
    const val LessThanEqual = "LessThanEqual"
    const val GreaterThanEqual = "GreaterThanEqual"
    const val EqualsAny = "EqualsAny"
}

@Serializable
data class ProfileCondition(
    @SerialName("Condition") val condition: String,
    @SerialName("Property") val property: String,
    @SerialName("Value") val value: String,
    @SerialName("IsRequired") val isRequired: Boolean = false,
)

@Serializable
data class DirectPlayProfile(
    @SerialName("Container") val container: String? = null,
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("VideoCodec") val videoCodec: String? = null,

    @SerialName("Type") val type: String,
)

@Serializable
data class TranscodingProfile(
    @SerialName("Container") val container: String,
    @SerialName("Type") val type: String,
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("Protocol") val protocol: String? = null,
    @SerialName("EstimateContentLength") val estimateContentLength: Boolean? = null,
    @SerialName("EnableMpegtsM2TsMode") val enableMpegtsM2TsMode: Boolean? = null,
    @SerialName("TranscodeSeekInfo") val transcodeSeekInfo: String? = null,
    @SerialName("CopyTimestamps") val copyTimestamps: Boolean? = null,
    @SerialName("Context") val context: String? = null,
    @SerialName("MaxAudioChannels") val maxAudioChannels: String? = null,
    @SerialName("MinSegments") val minSegments: Int? = null,
    @SerialName("SegmentLength") val segmentLength: Int? = null,
    @SerialName("BreakOnNonKeyFrames") val breakOnNonKeyFrames: Boolean? = null,
    @SerialName("ManifestSubtitles") val manifestSubtitles: String? = null,
)

@Serializable
data class ContainerProfile(
    @SerialName("Type") val type: String,
    @SerialName("Container") val container: String? = null,
    @SerialName("Conditions") val conditions: List<ProfileCondition>? = null,
)

@Serializable
data class CodecProfile(

    @SerialName("Type") val type: String,
    @SerialName("Codec") val codec: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Conditions") val conditions: List<ProfileCondition>? = null,
    @SerialName("ApplyConditions") val applyConditions: List<ProfileCondition>? = null,
)

@Serializable
data class ResponseProfile(
    @SerialName("Type") val type: String,
    @SerialName("Container") val container: String? = null,
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("VideoCodec") val videoCodec: String? = null,
    @SerialName("MimeType") val mimeType: String? = null,
    @SerialName("OrgPn") val orgPn: String? = null,
    @SerialName("Conditions") val conditions: List<ProfileCondition>? = null,
)


object SubtitleDeliveryMethodName {
    const val Encode = "Encode"
    const val Embed = "Embed"
    const val External = "External"
    const val Hls = "Hls"
}

@Serializable
data class SubtitleProfile(
    @SerialName("Format") val format: String,

    @SerialName("Method") val method: String,
    @SerialName("Container") val container: String? = null,
    @SerialName("Language") val language: String? = null,
    @SerialName("DidlMode") val didlMode: String? = null,
)

@Serializable
data class DeviceProfile(
    @SerialName("Name") val name: String? = null,
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Long? = null,
    @SerialName("MaxStaticBitrate") val maxStaticBitrate: Long? = null,
    @SerialName("MusicStreamingTranscodingBitrate") val musicStreamingTranscodingBitrate: Long? = null,
    @SerialName("MaxStaticMusicBitrate") val maxStaticMusicBitrate: Long? = null,
    @SerialName("DirectPlayProfiles") val directPlayProfiles: List<DirectPlayProfile> = emptyList(),
    @SerialName("TranscodingProfiles") val transcodingProfiles: List<TranscodingProfile> = emptyList(),
    @SerialName("ContainerProfiles") val containerProfiles: List<ContainerProfile> = emptyList(),
    @SerialName("CodecProfiles") val codecProfiles: List<CodecProfile> = emptyList(),
    @SerialName("ResponseProfiles") val responseProfiles: List<ResponseProfile> = emptyList(),
    @SerialName("SubtitleProfiles") val subtitleProfiles: List<SubtitleProfile> = emptyList(),
)





@Serializable
data class PlaybackProgressInfo(
    @SerialName("ItemId") val itemId: EmbyId,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("PositionTicks") val positionTicks: Ticks? = null,
    @SerialName("IsPaused") val isPaused: Boolean? = null,
    @SerialName("IsMuted") val isMuted: Boolean? = null,
    @SerialName("CanSeek") val canSeek: Boolean? = null,
    @SerialName("PlayMethod") val playMethod: PlayMethod? = null,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("LiveStreamId") val liveStreamId: String? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Ticks? = null,
    @SerialName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerialName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerialName("VolumeLevel") val volumeLevel: Int? = null,
    @SerialName("PlaybackStartTimeTicks") val playbackStartTimeTicks: Ticks? = null,
    @SerialName("RepeatMode") val repeatMode: String? = null,
    @SerialName("PlaybackRate") val playbackRate: Double? = null,

    @SerialName("EventName") val eventName: String? = null,
)

@Serializable
data class PlaybackStopInfo(
    @SerialName("ItemId") val itemId: EmbyId,
    @SerialName("MediaSourceId") val mediaSourceId: String? = null,
    @SerialName("PositionTicks") val positionTicks: Ticks? = null,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("LiveStreamId") val liveStreamId: String? = null,
    @SerialName("Failed") val failed: Boolean? = null,
    @SerialName("NextMediaType") val nextMediaType: String? = null,
)
