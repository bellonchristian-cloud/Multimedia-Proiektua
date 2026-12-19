package eus.christian.myapplication.domain.repository

import android.content.Intent
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.data.remote.SocialPost
import eus.christian.myapplication.data.remote.SocialPostKind
import eus.christian.myapplication.data.remote.SocialProfile
import eus.christian.myapplication.data.remote.SocialReply
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

interface SocialRepository {
    val isConfigured: Boolean
    val authState: Flow<String?>

    fun handleDeeplink(intent: Intent)
    suspend fun awaitInitialization()
    suspend fun signUp(email: String, password: String, username: String, displayName: String): Boolean
    suspend fun signIn(email: String, password: String)
    suspend fun signOut()
    suspend fun resetPassword(email: String)
    suspend fun loadProfile(): SocialProfile?
    suspend fun loadProfiles(limit: Int = 100): List<SocialProfile>
    suspend fun updateProfile(username: String, displayName: String, bio: String?): SocialProfile?
    suspend fun uploadAvatar(bytes: ByteArray): SocialProfile?
    suspend fun updatePublicStats(stats: PublicStats): SocialProfile?
    suspend fun updatePublicStatsIfSignedIn(stats: PublicStats): Boolean
    suspend fun loadFeed(limit: Int = 50): List<SocialPost>
    suspend fun createPost(
        kind: SocialPostKind,
        title: String?,
        body: String,
        payload: JsonObject?,
        imageBytes: ByteArray?,
    ): SocialPost
    suspend fun deletePost(postId: String, imagePath: String?)
    suspend fun createReply(postId: String, parentReplyId: String?, body: String): SocialReply
    suspend fun deleteReply(replyId: String)
    suspend fun deleteAccount()
}
