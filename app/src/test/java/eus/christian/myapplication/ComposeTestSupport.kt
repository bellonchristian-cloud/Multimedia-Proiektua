package eus.christian.myapplication

import android.content.Context
import android.content.Intent
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.data.remote.SocialPost
import eus.christian.myapplication.data.remote.SocialPostKind
import eus.christian.myapplication.data.remote.SocialProfile
import eus.christian.myapplication.data.remote.SocialReply
import eus.christian.myapplication.domain.repository.SocialRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.JsonObject

class FixedClock(
    var instant: Instant,
    private val fixedToday: LocalDate? = null,
) : AppClock {
    override fun now(): Instant = instant
    override fun today(zoneId: ZoneId): LocalDate =
        fixedToday ?: instant.atZone(zoneId).toLocalDate()
}

fun defaultTestPreferences(context: Context) = eus.christian.myapplication.core.datastore.AppPreferences(context)

suspend fun seedBenchExercise(
    database: AppDatabase,
    id: String = "ex1",
    name: String = "barbell bench press",
) {
    database.exerciseDao().upsertAll(
        listOf(
            ExerciseEntity(
                id = id,
                nameOriginal = name,
                category = "chest",
                bodyPart = "chest",
                equipment = "barbell",
                target = "pectorals",
                attribution = "© Gym visual — https://gymvisual.com/",
            ),
        ),
    )
}

/** Doble de prueba: nunca sale a red y permite construir los ViewModels sin Hilt. */
class NoopSocialRepository : SocialRepository {
    override val isConfigured: Boolean = false
    override val authState: Flow<String?> = emptyFlow()
    override fun handleDeeplink(intent: Intent) = Unit
    override suspend fun awaitInitialization() = Unit
    override suspend fun signUp(email: String, password: String, username: String, displayName: String): Boolean = false
    override suspend fun signIn(email: String, password: String) = Unit
    override suspend fun signOut() = Unit
    override suspend fun resetPassword(email: String) = Unit
    override suspend fun loadProfile(): SocialProfile? = null
    override suspend fun loadProfiles(limit: Int): List<SocialProfile> = emptyList()
    override suspend fun updateProfile(username: String, displayName: String, bio: String?): SocialProfile? = null
    override suspend fun uploadAvatar(bytes: ByteArray): SocialProfile? = null
    override suspend fun updatePublicStats(stats: PublicStats): SocialProfile? = null
    override suspend fun updatePublicStatsIfSignedIn(stats: PublicStats): Boolean = false
    override suspend fun loadFeed(limit: Int): List<SocialPost> = emptyList()
    override suspend fun createPost(
        kind: SocialPostKind,
        title: String?,
        body: String,
        payload: JsonObject?,
        imageBytes: ByteArray?,
    ): SocialPost = error("No disponible en pruebas")

    override suspend fun deletePost(postId: String, imagePath: String?) = Unit
    override suspend fun createReply(postId: String, parentReplyId: String?, body: String): SocialReply =
        error("No disponible en pruebas")
    override suspend fun deleteReply(replyId: String) = Unit
    override suspend fun deleteAccount() = Unit
}

/** En Robolectric pausado hay que drenar también el looper principal mientras se espera al ViewModel. */
fun androidx.compose.ui.test.junit4.ComposeContentTestRule.waitUntilIdle(
    timeoutMillis: Long = 5_000,
    condition: () -> Boolean,
) {
    waitUntil(timeoutMillis) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        condition()
    }
}
