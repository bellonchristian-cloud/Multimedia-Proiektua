package eus.christian.myapplication.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class PublicStats(
    val workouts: Int = 0,
    val prs: Int = 0,
    @SerialName("volume_kg") val volumeKg: Double = 0.0,
    @SerialName("monthly_volume_kg") val monthlyVolumeKg: Double = 0.0,
    @SerialName("monthly_workouts") val monthlyWorkouts: Int = 0,
    val streak: Int = 0,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class SocialProfileDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String? = null,
    @SerialName("avatar_path") val avatarPath: String? = null,
    val stats: PublicStats? = null,
)

data class SocialProfile(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String? = null,
    val avatarUrl: String? = null,
    val stats: PublicStats? = null,
)

enum class SocialPostKind { STATUS, PR, ROUTINE, PHOTO, STATS }

@Serializable
data class SocialPostDto(
    val id: String,
    @SerialName("author_id") val authorId: String,
    val kind: String,
    val title: String? = null,
    val body: String = "",
    val payload: JsonObject? = null,
    @SerialName("image_path") val imagePath: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class SocialReplyDto(
    val id: String,
    @SerialName("post_id") val postId: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("parent_reply_id") val parentReplyId: String? = null,
    val body: String,
    @SerialName("created_at") val createdAt: String? = null,
)

data class SocialReply(
    val id: String,
    val postId: String,
    val authorId: String,
    val author: SocialProfile?,
    val parentReplyId: String? = null,
    val body: String,
    val createdAt: String?,
)

data class SocialPost(
    val id: String,
    val authorId: String,
    val author: SocialProfile?,
    val kind: SocialPostKind,
    val title: String?,
    val body: String,
    val payload: JsonObject?,
    val imagePath: String? = null,
    val imageUrl: String?,
    val createdAt: String?,
    val replies: List<SocialReply> = emptyList(),
)
