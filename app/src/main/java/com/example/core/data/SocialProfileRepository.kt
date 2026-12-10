package com.example.core.data

import android.content.Context
import android.content.SharedPreferences
import com.example.core.network.FollowUserDto
import com.example.core.network.JapXCloudApiClient
import com.example.core.network.JapXCloudSessionStore
import com.example.core.network.UpdateProfileRequest
import com.example.core.network.UserProfileDto
import com.example.services.video.VideoModel
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.Locale

import com.example.core.network.BlockchainNetwork
import com.example.features.wallet.data.TurnkeyWalletManager

data class CreatorWalletAddresses(
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
) {
    fun addressFor(network: BlockchainNetwork): String? = when (network) {
        BlockchainNetwork.SOLANA -> solanaAddress
        BlockchainNetwork.ETHEREUM -> ethereumAddress
        BlockchainNetwork.POLYGON -> polygonAddress
        BlockchainNetwork.BITCOIN -> bitcoinAddress
    }?.takeIf { it.isNotBlank() }
}

data class UserProfileState(
    val handle: String = "@japcoinx",
    val displayName: String = "Japcoin X",
    val bio: String = "Digital creator & AI enthusiast\nBuilding the future of short-form video",
    val profilePicture: String = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80",
    val accountType: String = "Creator",
    val isVerified: Boolean = true,
    val isJapIdConnected: Boolean = false,
    val japIdDomain: String = "",
    val japIdVerificationLevel: String = "Anonymous",
    val japIdBoundWallet: String? = null,
    val japIdIdentityProof: String? = null,
    val japIdReputationScore: Int = 842,
    val bioLinks: List<String> = emptyList(),
    val cloudFollowersCount: Int? = null,
    val cloudFollowingCount: Int? = null,
    val lastSavedAt: Long = 0L
)

data class SocialConnectionUser(
    val handle: String,
    val displayName: String,
    val avatarUrl: String = "",
    val bio: String = "",
    val isVerified: Boolean = true,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val websiteUrl: String? = null,
    val followedAt: Long = System.currentTimeMillis(),
    val isFollowingBack: Boolean = false,
    val solanaAddress: String? = null,
    val ethereumAddress: String? = null,
    val polygonAddress: String? = null,
    val bitcoinAddress: String? = null
)

data class ResolvedCreatorProfile(
    val handle: String,
    val displayName: String,
    val avatarUrl: String,
    val bio: String,
    val links: List<String>,
    val isVerified: Boolean,
    val followersCount: Int,
    val followingCount: Int,
    val wallets: CreatorWalletAddresses = CreatorWalletAddresses()
)

/**
 * Shared reactive source of truth for:
 * 1) Persisting edited user profile fields & bio links across restarts + syncing to AWS.
 * 2) Real-time follow/unfollow state synchronized across Feed, UserProfile, Profile, Room, and AWS.
 * 3) Live Followers ("who follows you") & Following ("which users you are following") streams.
 */
object SocialProfileRepository {

    private const val PREFS_NAME = "japx_social_profile_prefs_v1"
    private const val KEY_PROFILE_JSON = "profile_state_json"
    private const val KEY_FOLLOWING_JSON = "following_users_json"
    private const val KEY_FOLLOWERS_JSON = "followers_users_json"
    private const val KEY_FOLLOWING_INITIALIZED = "following_seeded_v1"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _profileState = MutableStateFlow(UserProfileState())
    val profileState: StateFlow<UserProfileState> = _profileState.asStateFlow()

    private val _followers = MutableStateFlow<List<SocialConnectionUser>>(emptyList())
    val followers: StateFlow<List<SocialConnectionUser>> = _followers.asStateFlow()

    private val _following = MutableStateFlow<List<SocialConnectionUser>>(emptyList())
    val following: StateFlow<List<SocialConnectionUser>> = _following.asStateFlow()

    private val _followingHandles = MutableStateFlow<Set<String>>(emptySet())
    val followingHandles: StateFlow<Set<String>> = _followingHandles.asStateFlow()

    private val _knownCreators = MutableStateFlow<Map<String, SocialConnectionUser>>(emptyMap())
    val knownCreators: StateFlow<Map<String, SocialConnectionUser>> = _knownCreators.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(0L)
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatusLabel = MutableStateFlow("Live sync ready")
    val syncStatusLabel: StateFlow<String> = _syncStatusLabel.asStateFlow()

    private val profileAdapter: JsonAdapter<UserProfileState> by lazy {
        JapXCloudApiClient.moshi.adapter(UserProfileState::class.java)
    }

    private val connectionListAdapter: JsonAdapter<List<SocialConnectionUser>> by lazy {
        val type = Types.newParameterizedType(List::class.java, SocialConnectionUser::class.java)
        JapXCloudApiClient.moshi.adapter(type)
    }

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp

            sp.getString(KEY_PROFILE_JSON, null)?.let { json ->
                runCatching { profileAdapter.fromJson(json) }.getOrNull()?.let { restored ->
                    val normalizedDomain = restored.japIdDomain.trim().lowercase(Locale.US)
                    _profileState.value = restored.copy(
                        isJapIdConnected = restored.isJapIdConnected && normalizedDomain.isNotBlank(),
                        japIdDomain = normalizedDomain,
                        bioLinks = sanitizeLinks(restored.bioLinks)
                    )
                }
            }

            sp.getString(KEY_FOLLOWERS_JSON, null)?.let { json ->
                runCatching { connectionListAdapter.fromJson(json) }.getOrNull()?.let { list ->
                    _followers.value = list.distinctBy { handleKey(it.handle) }
                }
            }

            sp.getString(KEY_FOLLOWING_JSON, null)?.let { json ->
                runCatching { connectionListAdapter.fromJson(json) }.getOrNull()?.let { list ->
                    val cleaned = list.distinctBy { handleKey(it.handle) }
                    _following.value = cleaned
                    _followingHandles.value = cleaned.mapTo(HashSet()) { handleKey(it.handle) }
                }
            }

            // Sync handle/displayName from cloud auth session if available and profile hasn't been customized yet
            val session = JapXCloudSessionStore.sessionFlow.value
            if (session != null && _profileState.value.lastSavedAt == 0L) {
                val updated = _profileState.value.copy(
                    handle = formatHandle(session.authorLabel),
                    displayName = session.displayName.ifBlank { _profileState.value.displayName }
                )
                _profileState.value = updated
            }
        }
    }

    fun handleKey(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun formatHandle(raw: String): String {
        val clean = raw.trim().removePrefix("@")
        return if (clean.isBlank()) "@japcoinx" else "@$clean"
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*").matches(trimmed)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = URI(withScheme)
            val host = uri.host?.trim().orEmpty()
            if (host.isBlank() || !host.contains('.')) "" else withScheme
        }.getOrDefault("")
    }

    fun sanitizeLinks(rawLinks: List<String>): List<String> =
        rawLinks.mapNotNull { candidate ->
            val trimmed = candidate.trim()
            if (trimmed.isEmpty()) {
                null
            } else {
                normalizeUrl(trimmed).ifEmpty {
                    // Keep valid explicit scheme URIs (e.g. japx://...) even without a dot
                    if (trimmed.contains("://")) trimmed else null
                }
            }
        }.distinct()

    fun isFollowing(handleOrAuthor: String): Boolean {
        val key = handleKey(handleOrAuthor)
        if (key.isEmpty()) return false
        return key in _followingHandles.value
    }

    /**
     * Persists edited profile details and links immediately on-device and syncs to AWS backend.
     */
    suspend fun saveProfile(
        displayName: String,
        bio: String,
        profilePicture: String,
        accountType: String,
        bioLinks: List<String>
    ): UserProfileState {
        val cleanName = displayName.trim().ifBlank { _profileState.value.displayName }
        val cleanBio = bio.trim()
        val cleanPic = profilePicture.trim().ifBlank { _profileState.value.profilePicture }
        val cleanAccountType = accountType.trim().ifBlank { "Creator" }
        val cleanLinks = sanitizeLinks(bioLinks)

        val updated = _profileState.value.copy(
            displayName = cleanName,
            bio = cleanBio,
            profilePicture = cleanPic,
            accountType = cleanAccountType,
            bioLinks = cleanLinks,
            lastSavedAt = System.currentTimeMillis()
        )
        _profileState.value = updated
        persistProfile(updated)

        if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val walletState = TurnkeyWalletManager.uiState.value
                    val req = UpdateProfileRequest(
                        displayName = cleanName,
                        bio = cleanBio,
                        avatarUrl = cleanPic,
                        accountType = cleanAccountType,
                        links = cleanLinks,
                        solanaAddress = walletState.solanaAddress,
                        ethereumAddress = walletState.ethereumAddress,
                        polygonAddress = walletState.polygonAddress,
                        bitcoinAddress = walletState.bitcoinAddress
                    )
                    val resp = JapXCloudApiClient.api().updateMyProfile(req)
                    if (resp.isSuccessful) {
                        val dto = JapXCloudApiClient.unwrap(resp, "Save profile")
                        mergeCloudProfile(dto, preferLocalEdits = true)
                    }
                }
            }
        }
        return _profileState.value
    }

    suspend fun addLink(rawUrl: String): Boolean {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isEmpty()) return false
        val current = _profileState.value
        if (current.bioLinks.any { it.equals(normalized, ignoreCase = true) }) {
            return true
        }
        saveProfile(
            displayName = current.displayName,
            bio = current.bio,
            profilePicture = current.profilePicture,
            accountType = current.accountType,
            bioLinks = current.bioLinks + normalized
        )
        return true
    }

    suspend fun removeLink(url: String) {
        val current = _profileState.value
        saveProfile(
            displayName = current.displayName,
            bio = current.bio,
            profilePicture = current.profilePicture,
            accountType = current.accountType,
            bioLinks = current.bioLinks.filterNot { it.equals(url, ignoreCase = true) }
        )
    }

    fun normalizeJapIdDomain(rawInput: String, defaultTld: String = ".jap"): String {
        val cleaned = rawInput.trim().lowercase(Locale.US).removePrefix("@")
        if (cleaned.isEmpty()) return ""
        val allowedTlds = listOf(".jap", ".kenya", ".dubai", ".singapore")
        val hasKnownTld = allowedTlds.any { cleaned.endsWith(it) }
        val basePart = if (hasKnownTld) {
            val matchedTld = allowedTlds.first { cleaned.endsWith(it) }
            cleaned.removeSuffix(matchedTld)
        } else {
            cleaned.substringBefore(".")
        }.filter { it.isLetterOrDigit() || it == '-' }.trim('-')
        if (basePart.length < 2) return ""
        val resolvedTld = if (hasKnownTld) {
            allowedTlds.first { cleaned.endsWith(it) }
        } else {
            defaultTld
        }
        return "$basePart$resolvedTld"
    }

    fun isReservedJapId(rawInput: String): Boolean {
        val normalized = normalizeJapIdDomain(rawInput)
        val label = normalized.substringBefore(".")
        return label in setOf("satoshi", "japcoin", "japx", "admin", "root", "treasury", "dao")
    }

    fun connectJapId(
        rawDomain: String,
        verificationLevel: String = "Verified Human",
        boundWalletAddress: String? = null,
        identityProof: String? = null
    ): Result<UserProfileState> = runCatching {
        val normalizedDomain = normalizeJapIdDomain(rawDomain)
        require(normalizedDomain.isNotBlank()) {
            "Enter a valid JAP ID name (at least 2 letters or numbers)."
        }
        require(!isReservedJapId(normalizedDomain)) {
            "$normalizedDomain is reserved in the JapX registry."
        }
        val current = _profileState.value
        val nextReputation = when (verificationLevel) {
            "Verified Creator" -> maxOf(current.japIdReputationScore, 920)
            "Business" -> maxOf(current.japIdReputationScore, 900)
            "Verified Human" -> maxOf(current.japIdReputationScore, 880)
            else -> current.japIdReputationScore
        }
        val updated = current.copy(
            isJapIdConnected = true,
            japIdDomain = normalizedDomain,
            japIdVerificationLevel = verificationLevel.ifBlank { "Verified Human" },
            japIdBoundWallet = boundWalletAddress?.trim()?.takeIf { it.isNotEmpty() },
            japIdIdentityProof = identityProof?.trim()?.takeIf { it.isNotEmpty() },
            japIdReputationScore = nextReputation,
            lastSavedAt = System.currentTimeMillis()
        )
        _profileState.value = updated
        persistProfile(updated)
        updated
    }

    fun disconnectJapId(): UserProfileState {
        val updated = _profileState.value.copy(
            isJapIdConnected = false,
            japIdDomain = "",
            japIdBoundWallet = null,
            japIdIdentityProof = null
        )
        _profileState.value = updated
        persistProfile(updated)
        return updated
    }

    /**
     * Registers feed creators and initializes follow relationships from seeded/Room videos on first run.
     */
    fun seedFromVideos(videos: List<VideoModel>) {
        if (videos.isEmpty()) return

        _knownCreators.update { current ->
            val next = current.toMutableMap()
            videos.forEach { video ->
                val key = handleKey(video.authorName)
                if (key.isNotEmpty()) {
                    val existing = next[key]
                    next[key] = SocialConnectionUser(
                        handle = formatHandle(video.authorName),
                        displayName = existing?.displayName ?: video.authorName.removePrefix("@"),
                        avatarUrl = video.authorAvatarUrl.ifBlank { existing?.avatarUrl.orEmpty() },
                        bio = existing?.bio?.ifBlank { "Creator on JapX · ${video.topic}" }
                            ?: "Creator on JapX · ${video.topic}",
                        isVerified = video.isVerified || (existing?.isVerified == true),
                        followersCount = maxOf(existing?.followersCount ?: 0, maxOf(120, video.likesCount / 12)),
                        followingCount = existing?.followingCount ?: 84,
                        websiteUrl = existing?.websiteUrl
                    )
                }
            }
            next
        }

        val alreadySeeded = prefs?.getBoolean(KEY_FOLLOWING_INITIALIZED, false) == true
        if (!alreadySeeded && _following.value.isEmpty()) {
            val initialFollowing = videos
                .filter { it.isFollowingAuthor && !it.isUserUploaded }
                .distinctBy { handleKey(it.authorName) }
                .map { video ->
                    SocialConnectionUser(
                        handle = formatHandle(video.authorName),
                        displayName = video.authorName.removePrefix("@"),
                        avatarUrl = video.authorAvatarUrl,
                        bio = "Creator on JapX · ${video.topic}",
                        isVerified = video.isVerified,
                        followersCount = maxOf(120, video.likesCount / 12),
                        followingCount = 84
                    )
                }
            if (initialFollowing.isNotEmpty()) {
                _following.value = initialFollowing
                _followingHandles.value = initialFollowing.mapTo(HashSet()) { handleKey(it.handle) }
                persistFollowing(initialFollowing)
            }
            prefs?.edit()?.putBoolean(KEY_FOLLOWING_INITIALIZED, true)?.apply()
        }
    }

    /**
     * Toggles follow status in real time across Profile, UserProfile, Feed, Room DB, and AWS Cloud.
     */
    suspend fun toggleFollow(
        targetHandle: String,
        displayName: String = targetHandle.removePrefix("@"),
        avatarUrl: String = "",
        bio: String = "",
        isVerified: Boolean = true,
        videoRepository: VideoRepository? = null
    ): Boolean {
        val key = handleKey(targetHandle)
        if (key.isEmpty()) return false
        val formattedHandle = formatHandle(targetHandle)
        val currentlyFollowing = key in _followingHandles.value
        val nextFollowing = !currentlyFollowing

        prefs?.edit()?.putBoolean(KEY_FOLLOWING_INITIALIZED, true)?.apply()

        if (nextFollowing) {
            val known = _knownCreators.value[key]
            val entry = SocialConnectionUser(
                handle = formattedHandle,
                displayName = displayName.ifBlank { known?.displayName ?: formattedHandle.removePrefix("@") },
                avatarUrl = avatarUrl.ifBlank { known?.avatarUrl.orEmpty() },
                bio = bio.ifBlank { known?.bio ?: "JapX Creator" },
                isVerified = isVerified || (known?.isVerified == true),
                followersCount = (known?.followersCount ?: 0) + 1,
                followingCount = known?.followingCount ?: 0,
                websiteUrl = known?.websiteUrl,
                followedAt = System.currentTimeMillis()
            )
            val updatedList = (listOf(entry) + _following.value.filterNot { handleKey(it.handle) == key })
            _following.value = updatedList
            _followingHandles.value = updatedList.mapTo(HashSet()) { handleKey(it.handle) }
            persistFollowing(updatedList)
        } else {
            val updatedList = _following.value.filterNot { handleKey(it.handle) == key }
            _following.value = updatedList
            _followingHandles.value = updatedList.mapTo(HashSet()) { handleKey(it.handle) }
            persistFollowing(updatedList)
        }

        // Keep followers list's mutual "isFollowingBack" flags in sync immediately
        _followers.update { list ->
            list.map { follower ->
                if (handleKey(follower.handle) == key) {
                    follower.copy(isFollowingBack = nextFollowing)
                } else {
                    follower
                }
            }
        }
        persistFollowers(_followers.value)

        // Update known creator follower counter immediately
        _knownCreators.update { map ->
            val currentCreator = map[key] ?: return@update map
            val adjustedCount = if (nextFollowing) {
                currentCreator.followersCount + 1
            } else {
                maxOf(0, currentCreator.followersCount - 1)
            }
            map.toMutableMap().apply {
                put(key, currentCreator.copy(followersCount = adjustedCount))
            }
        }

        // Mirror to Room video entries (handle with and without '@' to match seeded/cloud names)
        withContext(Dispatchers.IO) {
            if (videoRepository != null) {
                videoRepository.setFollowForAuthor(targetHandle, nextFollowing)
                videoRepository.setFollowForAuthor(formattedHandle, nextFollowing)
                videoRepository.setFollowForAuthor(targetHandle.removePrefix("@"), nextFollowing)
            }

            if (JapXCloudSessionStore.isCloudConfigured() && JapXCloudSessionStore.isSignedIn()) {
                runCatching {
                    val api = JapXCloudApiClient.api()
                    val resp = if (nextFollowing) {
                        api.followUser(key)
                    } else {
                        api.unfollowUser(key)
                    }
                    if (resp.isSuccessful) {
                        val action = JapXCloudApiClient.unwrap(resp, "Update follow")
                        action.followingCount?.let { count ->
                            _profileState.update { it.copy(cloudFollowingCount = count) }
                        }
                    }
                }
            }
        }

        return nextFollowing
    }

    /**
     * Polls AWS backend for authoritative profile, real-time followers, and following list.
     */
    suspend fun syncFromCloud() {
        _isSyncing.value = true
        try {
            if (!JapXCloudSessionStore.isCloudConfigured() || !JapXCloudSessionStore.isSignedIn()) {
                _lastSyncedAtMs.value = System.currentTimeMillis()
                _syncStatusLabel.value = "Live · Device Sync"
                return
            }

            val syncedRemote = withContext(Dispatchers.IO) {
                coroutineScope {
                    val api = JapXCloudApiClient.api()
                    val profileDeferred = async { runCatching { api.getMyProfile() }.getOrNull() }
                    val followersDeferred = async { runCatching { api.getMyFollowers() }.getOrNull() }
                    val followingDeferred = async { runCatching { api.getMyFollowing() }.getOrNull() }

                    var anyCloudSuccess = false

                    profileDeferred.await()?.takeIf { it.isSuccessful }?.let { resp ->
                        runCatching { JapXCloudApiClient.unwrap(resp, "Fetch profile") }.getOrNull()?.let { dto ->
                            mergeCloudProfile(dto, preferLocalEdits = _profileState.value.lastSavedAt > 0L)
                            anyCloudSuccess = true
                        }
                    }

                    followersDeferred.await()?.takeIf { it.isSuccessful }?.let { resp ->
                        runCatching { JapXCloudApiClient.unwrap(resp, "Fetch followers") }.getOrNull()?.let { listResp ->
                            val remoteFollowers = listResp.resolvedUsers().map { it.toSocialConnection(_followingHandles.value) }
                            val merged = remoteFollowers.distinctBy { handleKey(it.handle) }
                            _followers.value = merged
                            persistFollowers(merged)
                            listResp.totalCount?.let { total ->
                                _profileState.update { it.copy(cloudFollowersCount = total) }
                            }
                            anyCloudSuccess = true
                        }
                    }

                    followingDeferred.await()?.takeIf { it.isSuccessful }?.let { resp ->
                        runCatching { JapXCloudApiClient.unwrap(resp, "Fetch following") }.getOrNull()?.let { listResp ->
                            val remoteFollowing = listResp.resolvedUsers().map { it.toSocialConnection(_followingHandles.value) }
                            val merged = (remoteFollowing + _following.value).distinctBy { handleKey(it.handle) }
                            _following.value = merged
                            _followingHandles.value = merged.mapTo(HashSet()) { handleKey(it.handle) }
                            persistFollowing(merged)
                            listResp.totalCount?.let { total ->
                                _profileState.update { it.copy(cloudFollowingCount = total) }
                            }
                            anyCloudSuccess = true
                        }
                    }

                    anyCloudSuccess
                }
            }
            _lastSyncedAtMs.value = System.currentTimeMillis()
            _syncStatusLabel.value = if (syncedRemote) "Live · AWS Cloud" else "Live · Device Sync"
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun resolveCreatorProfile(
        userIdOrHandle: String,
        videos: List<VideoModel> = emptyList()
    ): ResolvedCreatorProfile {
        val key = handleKey(userIdOrHandle)
        val formattedHandle = formatHandle(userIdOrHandle)
        val creatorVideos = videos.filter { handleKey(it.authorName) == key }
        val firstVideo = creatorVideos.firstOrNull()
        val cached = _knownCreators.value[key]

        val cloudDto = if (key.isNotEmpty() && JapXCloudSessionStore.isCloudConfigured()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resp = JapXCloudApiClient.api().getUserProfile(key)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Fetch user profile")
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else {
            null
        }

        val resolvedLinks = sanitizeLinks(
            cloudDto?.links.orEmpty().ifEmpty { listOfNotNull(cached?.websiteUrl) }
        )
        val display = cloudDto?.displayName?.takeIf { it.isNotBlank() }
            ?: cached?.displayName?.takeIf { it.isNotBlank() }
            ?: formattedHandle.removePrefix("@")
        val avatar = cloudDto?.avatarUrl?.takeIf { it.isNotBlank() }
            ?: firstVideo?.authorAvatarUrl?.takeIf { it.isNotBlank() }
            ?: cached?.avatarUrl?.takeIf { it.isNotBlank() }
            ?: "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=500&q=80"
        val bio = cloudDto?.bio?.takeIf { it.isNotBlank() }
            ?: cached?.bio?.takeIf { it.isNotBlank() }
            ?: firstVideo?.let { "Creator on JapX · ${it.topic}" }
            ?: "Digital creator on JapX"
        val followersCount = cloudDto?.followersCount
            ?: cached?.followersCount
            ?: maxOf(if (isFollowing(key)) 1 else 0, (firstVideo?.likesCount ?: 0) / 12)
        val followingCount = cloudDto?.followingCount
            ?: cached?.followingCount
            ?: 84

        val resolvedWallets = resolveLocalOrCloudWallets(key, cloudDto)

        return ResolvedCreatorProfile(
            handle = cloudDto?.handle?.let(::formatHandle) ?: formattedHandle,
            displayName = display,
            avatarUrl = avatar,
            bio = bio,
            links = resolvedLinks,
            isVerified = cloudDto?.isVerified ?: firstVideo?.isVerified ?: cached?.isVerified ?: true,
            followersCount = followersCount,
            followingCount = followingCount,
            wallets = resolvedWallets
        )
    }

    suspend fun resolveCreatorWallets(
        userIdOrHandle: String,
        fallbackSolanaAddress: String? = null
    ): CreatorWalletAddresses {
        val key = handleKey(userIdOrHandle)
        val cloudWallets = if (key.isNotEmpty() && JapXCloudSessionStore.isCloudConfigured()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resp = JapXCloudApiClient.api().getCreatorWallets(key)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Fetch creator wallets")
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else {
            null
        }
        val profileDto = if (cloudWallets == null && key.isNotEmpty() && JapXCloudSessionStore.isCloudConfigured()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resp = JapXCloudApiClient.api().getUserProfile(key)
                    if (resp.isSuccessful) {
                        JapXCloudApiClient.unwrap(resp, "Fetch creator profile")
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else {
            null
        }
        val known = _knownCreators.value[key]
        val isCurrentUser = key.isNotEmpty() && key == handleKey(_profileState.value.handle)
        val ownWallet = if (isCurrentUser) TurnkeyWalletManager.uiState.value else null

        return CreatorWalletAddresses(
            solanaAddress = cloudWallets?.solanaAddress?.takeIf { it.isNotBlank() }
                ?: profileDto?.solanaAddress?.takeIf { it.isNotBlank() }
                ?: known?.solanaAddress?.takeIf { it.isNotBlank() }
                ?: fallbackSolanaAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.solanaAddress,
            ethereumAddress = cloudWallets?.ethereumAddress?.takeIf { it.isNotBlank() }
                ?: profileDto?.ethereumAddress?.takeIf { it.isNotBlank() }
                ?: known?.ethereumAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.ethereumAddress,
            polygonAddress = cloudWallets?.polygonAddress?.takeIf { it.isNotBlank() }
                ?: profileDto?.polygonAddress?.takeIf { it.isNotBlank() }
                ?: known?.polygonAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.polygonAddress,
            bitcoinAddress = cloudWallets?.bitcoinAddress?.takeIf { it.isNotBlank() }
                ?: profileDto?.bitcoinAddress?.takeIf { it.isNotBlank() }
                ?: known?.bitcoinAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.bitcoinAddress
        )
    }

    private fun resolveLocalOrCloudWallets(
        handleKey: String,
        cloudDto: UserProfileDto?
    ): CreatorWalletAddresses {
        val known = _knownCreators.value[handleKey]
        val isCurrentUser = handleKey.isNotEmpty() && handleKey == handleKey(_profileState.value.handle)
        val ownWallet = if (isCurrentUser) TurnkeyWalletManager.uiState.value else null
        return CreatorWalletAddresses(
            solanaAddress = cloudDto?.solanaAddress?.takeIf { it.isNotBlank() }
                ?: known?.solanaAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.solanaAddress,
            ethereumAddress = cloudDto?.ethereumAddress?.takeIf { it.isNotBlank() }
                ?: known?.ethereumAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.ethereumAddress,
            polygonAddress = cloudDto?.polygonAddress?.takeIf { it.isNotBlank() }
                ?: known?.polygonAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.polygonAddress,
            bitcoinAddress = cloudDto?.bitcoinAddress?.takeIf { it.isNotBlank() }
                ?: known?.bitcoinAddress?.takeIf { it.isNotBlank() }
                ?: ownWallet?.bitcoinAddress
        )
    }

    fun resetForTest() {
        prefs?.edit()?.clear()?.commit()
        prefs = null
        _profileState.value = UserProfileState()
        _followers.value = emptyList()
        _following.value = emptyList()
        _followingHandles.value = emptySet()
        _knownCreators.value = emptyMap()
        _lastSyncedAtMs.value = 0L
        _isSyncing.value = false
    }

    private fun mergeCloudProfile(dto: UserProfileDto, preferLocalEdits: Boolean) {
        val current = _profileState.value
        val mergedLinks = if (preferLocalEdits && current.bioLinks.isNotEmpty()) {
            current.bioLinks
        } else {
            sanitizeLinks(dto.links).ifEmpty { current.bioLinks }
        }
        val next = current.copy(
            handle = dto.handle?.takeIf { it.isNotBlank() }?.let(::formatHandle) ?: current.handle,
            displayName = if (preferLocalEdits) current.displayName else dto.displayName?.takeIf { it.isNotBlank() } ?: current.displayName,
            bio = if (preferLocalEdits) current.bio else dto.bio?.takeIf { it.isNotBlank() } ?: current.bio,
            profilePicture = if (preferLocalEdits) current.profilePicture else dto.avatarUrl?.takeIf { it.isNotBlank() } ?: current.profilePicture,
            accountType = if (preferLocalEdits) current.accountType else dto.accountType?.takeIf { it.isNotBlank() } ?: current.accountType,
            isVerified = dto.isVerified ?: current.isVerified,
            bioLinks = mergedLinks,
            cloudFollowersCount = dto.followersCount ?: current.cloudFollowersCount,
            cloudFollowingCount = dto.followingCount ?: current.cloudFollowingCount
        )
        _profileState.value = next
        persistProfile(next)
    }

    private fun FollowUserDto.toSocialConnection(followingKeys: Set<String>): SocialConnectionUser {
        val formatted = formatHandle(handle.ifBlank { username.orEmpty() })
        val key = handleKey(formatted)
        return SocialConnectionUser(
            handle = formatted,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: formatted.removePrefix("@"),
            avatarUrl = avatarUrl.orEmpty(),
            bio = bio.orEmpty(),
            isVerified = isVerified ?: true,
            followersCount = followersCount ?: 0,
            followingCount = followingCount ?: 0,
            websiteUrl = websiteUrl,
            followedAt = followedAt ?: System.currentTimeMillis(),
            isFollowingBack = isFollowingBack ?: (key in followingKeys)
        )
    }

    private fun persistProfile(state: UserProfileState) {
        prefs?.let { sp ->
            runCatching { profileAdapter.toJson(state) }.getOrNull()?.let { json ->
                sp.edit().putString(KEY_PROFILE_JSON, json).apply()
            }
        }
    }

    private fun persistFollowing(list: List<SocialConnectionUser>) {
        prefs?.let { sp ->
            runCatching { connectionListAdapter.toJson(list) }.getOrNull()?.let { json ->
                sp.edit().putString(KEY_FOLLOWING_JSON, json).apply()
            }
        }
    }

    private fun persistFollowers(list: List<SocialConnectionUser>) {
        prefs?.let { sp ->
            runCatching { connectionListAdapter.toJson(list) }.getOrNull()?.let { json ->
                sp.edit().putString(KEY_FOLLOWERS_JSON, json).apply()
            }
        }
    }
}
