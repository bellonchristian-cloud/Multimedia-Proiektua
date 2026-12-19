package eus.christian.myapplication.data.repository

import android.content.Intent
import eus.christian.myapplication.BuildConfig
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.data.remote.SocialPost
import eus.christian.myapplication.data.remote.SocialPostDto
import eus.christian.myapplication.data.remote.SocialPostKind
import eus.christian.myapplication.data.remote.SocialProfile
import eus.christian.myapplication.data.remote.SocialProfileDto
import eus.christian.myapplication.domain.repository.SocialRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Singleton
class SupabaseSocialRepository @Inject constructor() : SocialRepository {
    private val configured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    private val client: SupabaseClient? = if (configured) {
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth) {
                scheme = AUTH_SCHEME
                host = AUTH_HOST
            }
            install(Postgrest)
            install(Storage)
        }
    } else {
        null
    }

    override val isConfigured: Boolean get() = configured

    override val authState: Flow<String?> = flow {
        val supabase = client
        if (supabase == null) {
            emit(null)
            return@flow
        }
        supabase.auth.sessionStatus.collect { status ->
            val userId = if (status is SessionStatus.Authenticated) {
                supabase.auth.currentUserOrNull()?.id
            } else {
                null
            }
            emit(userId)
        }
    }

    private fun requireClient(): SupabaseClient =
        client ?: error("Supabase no está configurado")

    override suspend fun awaitInitialization() {
        client?.auth?.awaitInitialization()
    }

    override fun handleDeeplink(intent: Intent) {
        val supabase = client ?: return
        supabase.handleDeeplinks(intent)
    }

    override suspend fun signUp(email: String, password: String, username: String, displayName: String): Boolean {
        val supabase = requireClient()
        supabase.auth.signUpWith(Email, AUTH_REDIRECT_URL) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("username", username.trim())
                put("display_name", displayName.trim())
            }
        }
        return supabase.auth.currentUserOrNull() != null
    }

    override suspend fun signIn(email: String, password: String) {
        val supabase = requireClient()
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signInWithGoogle() {
        // Abre el navegador del sistema con el flujo OAuth de Supabase;
        // la sesión se completa en MainActivity.handleAuthDeepLink mediante handleDeeplinks.
        requireClient().auth.signInWith(Google, AUTH_REDIRECT_URL)
    }

    override suspend fun signOut() {
        client?.auth?.signOut()
    }

    override suspend fun resetPassword(email: String) {
        requireClient().auth.resetPasswordForEmail(email.trim(), AUTH_REDIRECT_URL)
    }

    override suspend fun loadProfile(): SocialProfile? {
        val supabase = client ?: return null
        val userId = supabase.auth.currentUserOrNull()?.id ?: return null
        val dto = supabase.postgrest.from("profiles")
            .select { filter { eq("id", userId) } }
            .decodeSingleOrNull<SocialProfileDto>() ?: return null
        return dto.toSocialProfile(supabase)
    }

    private fun SocialProfileDto.toSocialProfile(supabase: SupabaseClient): SocialProfile {
        val url = avatarPath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { supabase.storage.from("avatars").publicUrl(path) }.getOrNull()
        }
        return SocialProfile(
            id = id,
            username = username,
            displayName = displayName,
            bio = bio,
            avatarUrl = url,
            stats = stats,
        )
    }

    override suspend fun updateProfile(username: String, displayName: String, bio: String?): SocialProfile? {
        val supabase = requireClient()
        val userId = supabase.auth.currentUserOrNull()?.id ?: error("Sin sesión")
        supabase.postgrest.from("profiles").update({
            set("username", username.trim())
            set("display_name", displayName.trim())
            set("bio", bio?.trim()?.takeIf { it.isNotEmpty() })
        }) {
            filter { eq("id", userId) }
        }
        return loadProfile()
    }

    override suspend fun uploadAvatar(bytes: ByteArray): SocialProfile? {
        val supabase = requireClient()
        val userId = supabase.auth.currentUserOrNull()?.id ?: error("Sin sesión")
        val path = "$userId/avatar.webp"
        supabase.storage.from("avatars").upload(path, bytes) {
            upsert = true
            contentType = ContentType.parse("image/webp")
        }
        supabase.postgrest.from("profiles").update({
            set("avatar_path", path)
        }) {
            filter { eq("id", userId) }
        }
        val base = loadProfile()
        val publicUrl = runCatching { supabase.storage.from("avatars").publicUrl(path) }.getOrNull()
        return base?.copy(avatarUrl = publicUrl?.let { "$it?t=${System.currentTimeMillis()}" })
    }

    override suspend fun updatePublicStats(stats: PublicStats): SocialProfile? {
        val supabase = requireClient()
        val userId = supabase.auth.currentUserOrNull()?.id ?: error("Sin sesión")
        supabase.postgrest.from("profiles").update({
            set("stats", stats)
        }) {
            filter { eq("id", userId) }
        }
        return loadProfile()
    }

    override suspend fun updatePublicStatsIfSignedIn(stats: PublicStats): Boolean {
        val supabase = client ?: return false
        val userId = supabase.auth.currentUserOrNull()?.id ?: return false
        return runCatching {
            supabase.postgrest.from("profiles").update({
                set("stats", stats)
            }) {
                filter { eq("id", userId) }
            }
        }.isSuccess
    }

    override suspend fun loadFeed(limit: Int): List<SocialPost> {
        val supabase = client ?: return emptyList()
        val posts = supabase.postgrest.from("posts")
            .select {
                order("created_at", Order.DESCENDING)
                limit(limit.toLong())
            }
            .decodeList<SocialPostDto>()
        if (posts.isEmpty()) return emptyList()
        val profiles = runCatching {
            supabase.postgrest.from("profiles").select().decodeList<SocialProfileDto>()
        }.getOrDefault(emptyList()).associate { it.id to it.toSocialProfile(supabase) }
        return posts.map { dto ->
            val imageUrl = dto.imagePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { supabase.storage.from("post_images").publicUrl(path) }.getOrNull()
            }
            SocialPost(
                id = dto.id,
                authorId = dto.authorId,
                author = profiles[dto.authorId],
                kind = runCatching { SocialPostKind.valueOf(dto.kind) }.getOrDefault(SocialPostKind.STATUS),
                title = dto.title,
                body = dto.body,
                payload = dto.payload,
                imagePath = dto.imagePath,
                imageUrl = imageUrl,
                createdAt = dto.createdAt,
            )
        }
    }

    override suspend fun createPost(
        kind: SocialPostKind,
        title: String?,
        body: String,
        payload: JsonObject?,
        imageBytes: ByteArray?,
    ): SocialPost {
        val supabase = requireClient()
        val userId = supabase.auth.currentUserOrNull()?.id ?: error("Sin sesión")
        val postId = UUID.randomUUID().toString()
        val now = Instant.now().toString()
        var imagePath: String? = null
        if (imageBytes != null) {
            val path = "$userId/$postId.webp"
            supabase.storage.from("post_images").upload(path, imageBytes) {
                upsert = true
                contentType = ContentType.parse("image/webp")
            }
            imagePath = path
        }
        val dto = SocialPostDto(
            id = postId,
            authorId = userId,
            kind = kind.name,
            title = title?.trim()?.takeIf { it.isNotEmpty() },
            body = body.trim(),
            payload = payload,
            imagePath = imagePath,
            createdAt = now,
        )
        supabase.postgrest.from("posts").insert(dto)
        val imageUrl = imagePath?.let { path ->
            runCatching { supabase.storage.from("post_images").publicUrl(path) }.getOrNull()
        }
        return SocialPost(
            id = postId,
            authorId = userId,
            author = loadProfile(),
            kind = kind,
            title = dto.title,
            body = dto.body,
            payload = payload,
            imagePath = imagePath,
            imageUrl = imageUrl,
            createdAt = now,
        )
    }

    override suspend fun deletePost(postId: String, imagePath: String?) {
        val supabase = requireClient()
        val userId = supabase.auth.currentUserOrNull()?.id ?: error("Sin sesión")
        supabase.postgrest.from("posts").delete {
            filter {
                eq("id", postId)
                eq("author_id", userId)
            }
        }
        if (!imagePath.isNullOrBlank()) {
            runCatching { supabase.storage.from("post_images").delete(imagePath) }
        }
    }

    override suspend fun deleteAccount() {
        val supabase = requireClient()
        val token = supabase.auth.currentAccessTokenOrNull() ?: error("Sin sesión")
        val http = HttpClient(OkHttp)
        try {
            val url = BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/delete-account"
            val response = http.post(url) {
                header("Authorization", "Bearer $token")
                header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            }
            if (!response.status.isSuccess()) {
                error("No se pudo eliminar la cuenta (${response.status.value}). Comprueba que la Edge Function delete-account esté desplegada.")
            }
        } finally {
            http.close()
        }
        supabase.auth.signOut()
    }

    companion object {
        const val AUTH_SCHEME = "eus.christian.myapplication"
        const val AUTH_HOST = "auth-callback"
        const val AUTH_REDIRECT_URL = "$AUTH_SCHEME://$AUTH_HOST"
    }
}
