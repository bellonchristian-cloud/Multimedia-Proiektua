package eus.christian.myapplication.feature.social

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.RecoveryDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.data.PublicStatsSyncManager
import eus.christian.myapplication.data.remote.PublicStats
import eus.christian.myapplication.data.remote.SocialPost
import eus.christian.myapplication.data.remote.SocialPostKind
import eus.christian.myapplication.data.remote.SocialProfile
import eus.christian.myapplication.data.remote.SocialReply
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.repository.PlanRepository
import eus.christian.myapplication.domain.repository.SocialRepository
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class LocalPrOption(
    val exerciseId: String,
    val exerciseName: String,
    val type: PrType,
    val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    val e1rm: Double?,
)

data class ShareRoutineOption(
    val id: String,
    val name: String,
    val scheduleType: ScheduleType,
    val sessionCount: Int,
)

data class SocialUiState(
    val configured: Boolean = true,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val signedIn: Boolean = false,
    val profile: SocialProfile? = null,
    val error: String? = null,
    val info: String? = null,
    val feed: List<SocialPost> = emptyList(),
    val feedLoading: Boolean = false,
    val profiles: List<SocialProfile> = emptyList(),
    val localPrs: List<LocalPrOption> = emptyList(),
    val shareablePlans: List<ShareRoutineOption> = emptyList(),
    val myStats: PublicStats? = null,
    val autoPublicStats: Boolean = true,
)

@HiltViewModel
class SocialViewModel @Inject constructor(
    private val repository: SocialRepository,
    private val planRepository: PlanRepository,
    private val progressDao: ProgressDao,
    private val workoutDao: WorkoutDao,
    private val recoveryDao: RecoveryDao,
    private val stepsDao: StepsDao,
    private val planDao: PlanDao,
    private val exerciseDao: ExerciseDao,
    private val preferences: AppPreferences,
    private val publicStatsSyncManager: PublicStatsSyncManager,
    private val clock: AppClock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val contentLang: String
        get() = contentLanguage(context.resources.configuration.locales[0].language)
    private val _state = MutableStateFlow(SocialUiState(configured = repository.isConfigured, loading = repository.isConfigured))
    val state: StateFlow<SocialUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.autoPublicStats.collect { enabled ->
                _state.update { it.copy(autoPublicStats = enabled) }
            }
        }
        if (!repository.isConfigured) {
            _state.value = SocialUiState(configured = false, loading = false)
        } else {
            viewModelScope.launch {
                runCatching { repository.awaitInitialization() }
                    .onFailure { error ->
                        _state.update { it.copy(error = error.message ?: "Error de inicialización") }
                    }
                repository.authState.collect { userId ->
                    if (userId == null) {
                        _state.update {
                            it.copy(
                                loading = false,
                                signedIn = false,
                                profile = null,
                                busy = false,
                                feed = emptyList(),
                                profiles = emptyList(),
                            )
                        }
                    } else {
                        val profile = runCatching { repository.loadProfile() }.getOrNull()
                        _state.update {
                            it.copy(
                                loading = false,
                                signedIn = true,
                                profile = profile,
                                busy = false,
                                myStats = profile?.stats ?: it.myStats,
                            )
                        }
                        loadFeed()
                        loadLocalOptions()
                        viewModelScope.launch {
                            runCatching { repository.loadProfiles(100) }
                                .onSuccess { profiles ->
                                    _state.update { state -> state.copy(profiles = profiles) }
                                }
                        }
                        launch { publicStatsSyncManager.syncIfPossible() }
                    }
                }
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(error = null, info = null) }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.length < 6) {
            _state.update { it.copy(error = "Introduce un email válido y una contraseña de al menos 6 caracteres") }
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.signIn(email, password) }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo iniciar sesión") }
                }
                .onSuccess { _state.update { it.copy(busy = false) } }
        }
    }

    fun signUp(email: String, password: String, username: String, displayName: String) {
        if (email.isBlank() || password.length < 8 || !username.matches(Regex("^[A-Za-z0-9_]{3,24}$")) || displayName.isBlank()) {
            _state.update {
                it.copy(error = "Revisa los campos: email válido, contraseña ≥ 8, usuario de 3–24 letras/números/_ y nombre")
            }
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.signUp(email, password, username, displayName) }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo crear la cuenta") }
                }
                .onSuccess { hasSession ->
                    _state.update {
                        it.copy(
                            busy = false,
                            info = if (hasSession) null else "Cuenta creada. Revisa tu correo para confirmarla; luego abre el enlace en este dispositivo.",
                        )
                    }
                }
        }
    }

    fun resetPassword(email: String) {
        if (email.isBlank()) {
            _state.update { it.copy(error = "Escribe tu email para recuperar la contraseña") }
            return
        }
        viewModelScope.launch {
            runCatching { repository.resetPassword(email) }
                .onSuccess { _state.update { it.copy(info = "Te hemos enviado un correo para restablecer la contraseña", error = null) } }
                .onFailure { error -> _state.update { it.copy(error = error.message ?: "No se pudo enviar el correo") } }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { repository.signOut() }
                .onFailure { error -> _state.update { it.copy(error = error.message) } }
        }
    }

    fun updateProfile(username: String, displayName: String, bio: String?) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.updateProfile(username, displayName, bio) }
                .onSuccess { profile ->
                    _state.update { it.copy(busy = false, profile = profile, info = "Perfil actualizado") }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo actualizar el perfil") }
                }
        }
    }

    fun uploadAvatar(uri: Uri) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val bytes = runCatching { compressAvatar(uri) }.getOrNull()
            if (bytes == null) {
                _state.update { it.copy(busy = false, error = "No se pudo procesar la imagen") }
                return@launch
            }
            runCatching { repository.uploadAvatar(bytes) }
                .onSuccess { profile ->
                    _state.update { it.copy(busy = false, profile = profile ?: it.profile, info = "Foto actualizada") }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo subir la foto") }
                }
        }
    }

    private fun decodeSampledBitmap(uri: Uri, targetWidth: Int, targetHeight: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= targetWidth &&
            bounds.outHeight / (sampleSize * 2) >= targetHeight
        ) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private suspend fun compressAvatar(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val bitmap = decodeSampledBitmap(uri, 256, 256) ?: return@withContext null
        val maxDim = 256
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else {
            bitmap
        }
        val bytes = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, out)
            out.toByteArray()
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        bytes
    }

    private suspend fun compressPostImage(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val bitmap = decodeSampledBitmap(uri, 1280, 720) ?: return@withContext null
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return@withContext null
        val longDim = maxOf(width, height).toFloat()
        val shortDim = minOf(width, height).toFloat()
        val scale = minOf(1f, 1280f / longDim, 720f / shortDim)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (width * scale).toInt(), (height * scale).toInt(), true)
        } else {
            bitmap
        }
        val bytes = ByteArrayOutputStream().use { out ->
            // Máximo 720p (1280×720 / 720×1280) en WebP calidad 75.
            scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, 75, out)
            out.toByteArray()
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        bytes
    }

    fun loadFeed() {
        if (!_state.value.signedIn) return
        _state.update { it.copy(feedLoading = true, error = null) }
        viewModelScope.launch {
            runCatching { repository.loadFeed(50) }
                .onSuccess { posts -> _state.update { it.copy(feedLoading = false, feed = posts) } }
                .onFailure { error ->
                    _state.update { it.copy(feedLoading = false, error = error.message ?: "No se pudo cargar el feed") }
                }
        }
    }

    private fun loadLocalOptions() {
        viewModelScope.launch {
            coroutineScope {
                val prsDeferred = async {
                    runCatching {
                        val rawPrs = progressDao.getAllPrs()
                            .filter { it.type != PrType.MAX_REPS }
                            .take(30)
                        val ids = rawPrs.map { it.exerciseId }.distinct()
                        val names = if (ids.isEmpty()) {
                            emptyMap()
                        } else {
                            exerciseDao.getLocalizedNames(ids, contentLang)
                                .associate { it.exerciseId to ExerciseNameFormatter.withoutVariant(it.name) }
                        }
                        rawPrs.map { pr ->
                            LocalPrOption(
                                exerciseId = pr.exerciseId,
                                exerciseName = names[pr.exerciseId] ?: pr.exerciseId,
                                type = pr.type,
                                weightKg = pr.weightKg,
                                reps = pr.reps,
                                rir = pr.rir,
                                e1rm = if (pr.type == PrType.MAX_E1RM) pr.value else null,
                            )
                        }
                    }.getOrDefault(emptyList())
                }
                val plansDeferred = async {
                    runCatching {
                        val plans = planDao.observePlans().first().filter { it.archivedAt == null }
                        plans.map { plan ->
                            async {
                                ShareRoutineOption(
                                    id = plan.id,
                                    name = plan.name,
                                    scheduleType = plan.scheduleType,
                                    sessionCount = planRepository.getSessions(plan.id).size,
                                )
                            }
                        }.awaitAll()
                    }.getOrDefault(emptyList())
                }
                val statsDeferred = async {
                    runCatching { publicStatsSyncManager.computeLocalStats() }.getOrNull()
                }
                val prs = prsDeferred.await()
                val plans = plansDeferred.await()
                val stats = statsDeferred.await()
                _state.update { it.copy(localPrs = prs, shareablePlans = plans, myStats = it.profile?.stats ?: stats) }
            }
        }
    }

    fun publishStatus(title: String?, body: String) {
        publishPost(SocialPostKind.STATUS, title, body, null, null)
    }

    fun publishPr(pr: LocalPrOption, note: String, photoUri: Uri? = null) {
        val payload = buildJsonObject {
            put("exerciseId", pr.exerciseId)
            put("exercise", pr.exerciseName)
            put("type", pr.type.name)
            put("weightKg", pr.weightKg)
            put("reps", pr.reps)
            pr.rir?.let { put("rir", it) }
            pr.e1rm?.let { put("e1rm", it) }
        }
        if (photoUri == null) {
            publishPost(SocialPostKind.PR, pr.exerciseName, note, payload, null)
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val bytes = runCatching { compressPostImage(photoUri) }.getOrNull()
            if (bytes == null) {
                _state.update { it.copy(busy = false, error = "No se pudo procesar la imagen") }
                return@launch
            }
            _state.update { it.copy(busy = false) }
            publishPost(SocialPostKind.PR, pr.exerciseName, note, payload, bytes)
        }
    }

    fun publishRoutine(option: ShareRoutineOption, note: String) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val payloadResult = runCatching { buildRoutinePayload(option.id) }
            payloadResult.onFailure { error ->
                _state.update { it.copy(busy = false, error = error.message ?: "No se pudo preparar la rutina") }
            }.onSuccess { payload ->
                _state.update { it.copy(busy = false) }
                publishPost(SocialPostKind.ROUTINE, option.name, note, payload, null)
            }
        }
    }

    private suspend fun buildRoutinePayload(planId: String): JsonObject {
        val plan = planRepository.getPlan(planId) ?: error("Plan no encontrado")
        data class SetData(
            val repMin: Int,
            val repMax: Int,
            val targetWeightKg: Double?,
            val targetRir: Int?,
            val isWarmup: Boolean,
            val isPerSide: Boolean,
        )
        data class ExerciseData(
            val exerciseId: String,
            val name: String,
            val restSec: Int,
            val targetRir: Int?,
            val incrementKg: Double?,
            val sets: List<SetData>,
        )
        data class SessionData(val name: String, val type: String, val exercises: List<ExerciseData>)

        val sessionEntities = planRepository.getSessions(planId)
        val planExercisesBySession = coroutineScope {
            sessionEntities.map { session ->
                async { session.id to planRepository.getPlanExercises(session.id) }
            }.awaitAll().toMap()
        }
        val allPlanExercises = planExercisesBySession.values.flatten()
        val setsByExercise = if (allPlanExercises.isEmpty()) {
            emptyMap()
        } else {
            planRepository.getPlanSetsForExercises(allPlanExercises.map { it.id })
                .groupBy { it.planExerciseId }
        }
        val exerciseIds = allPlanExercises.map { it.exerciseId }.distinct()
        val exerciseNames = if (exerciseIds.isEmpty()) {
            emptyMap()
        } else {
            exerciseDao.getLocalizedNames(exerciseIds, contentLang)
                .associate { it.exerciseId to ExerciseNameFormatter.withoutVariant(it.name) }
        }
        val sessions = sessionEntities.map { session ->
            val exercises = planExercisesBySession[session.id].orEmpty().map { planExercise ->
                ExerciseData(
                    exerciseId = planExercise.exerciseId,
                    name = exerciseNames[planExercise.exerciseId] ?: planExercise.exerciseId,
                    restSec = planExercise.restSec,
                    targetRir = planExercise.targetRir,
                    incrementKg = planExercise.weightIncrementKg,
                    sets = setsByExercise[planExercise.id].orEmpty().map { set ->
                        SetData(
                            repMin = set.repMin,
                            repMax = set.repMax,
                            targetWeightKg = set.targetWeightKg,
                            targetRir = set.targetRir,
                            isWarmup = set.isWarmup,
                            isPerSide = set.isPerSide,
                        )
                    },
                )
            }
            SessionData(name = session.name, type = session.type.name, exercises = exercises)
        }
        return buildJsonObject {
            put("planName", plan.name)
            put("scheduleType", plan.scheduleType.name)
            put(
                "sessions",
                buildJsonArray {
                    sessions.forEach { session ->
                        addJsonObject {
                            put("name", session.name)
                            put("type", session.type)
                            put(
                                "exercises",
                                buildJsonArray {
                                    session.exercises.forEach { exercise ->
                                        addJsonObject {
                                            put("exerciseId", exercise.exerciseId)
                                            put("name", exercise.name)
                                            put("restSec", exercise.restSec)
                                            exercise.targetRir?.let { put("targetRir", it) }
                                            exercise.incrementKg?.let { put("incrementKg", it) }
                                            put(
                                                "sets",
                                                buildJsonArray {
                                                    exercise.sets.forEach { set ->
                                                        addJsonObject {
                                                            put("repMin", set.repMin)
                                                            put("repMax", set.repMax)
                                                            set.targetWeightKg?.let { put("targetWeightKg", it) }
                                                            set.targetRir?.let { put("targetRir", it) }
                                                            put("isWarmup", set.isWarmup)
                                                            put("isPerSide", set.isPerSide)
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                },
            )
        }
    }

    fun publishPhoto(uri: Uri, caption: String) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            val bytes = runCatching { compressPostImage(uri) }.getOrNull()
            if (bytes == null) {
                _state.update { it.copy(busy = false, error = "No se pudo procesar la imagen") }
                return@launch
            }
            _state.update { it.copy(busy = false) }
            publishPost(SocialPostKind.PHOTO, null, caption, null, bytes)
        }
    }

    fun publishStats(note: String) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                val stats = publicStatsSyncManager.computeLocalStats().copy(updatedAt = Instant.now().toString())
                val updatedProfile = repository.updatePublicStats(stats)
                val payload = buildJsonObject {
                    put("workouts", stats.workouts)
                    put("prs", stats.prs)
                    put("volumeKg", stats.volumeKg)
                    put("monthlyVolumeKg", stats.monthlyVolumeKg)
                    put("monthlyWorkouts", stats.monthlyWorkouts)
                    put("streak", stats.streak)
                    put("updatedAt", stats.updatedAt ?: "")
                }
                val post = repository.createPost(SocialPostKind.STATS, "Mis estadísticas", note, payload, null)
                publicStatsSyncManager.clearPending()
                updatedProfile to post
            }.onSuccess { (profile, post) ->
                _state.update {
                    it.copy(
                        busy = false,
                        profile = profile ?: it.profile,
                        myStats = profile?.stats ?: it.myStats,
                        feed = listOf(post) + it.feed,
                        info = "Estadísticas publicadas",
                    )
                }
            }.onFailure { error ->
                _state.update { it.copy(busy = false, error = error.message ?: "No se pudieron publicar las estadísticas") }
            }
        }
    }

    private fun publishPost(
        kind: SocialPostKind,
        title: String?,
        body: String,
        payload: kotlinx.serialization.json.JsonObject?,
        imageBytes: ByteArray?,
    ) {
        if (kind != SocialPostKind.PHOTO && body.length > 2000) {
            _state.update { it.copy(error = "El texto es demasiado largo (máximo 2000 caracteres)") }
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.createPost(kind, title, body, payload, imageBytes) }
                .onSuccess { post ->
                    _state.update {
                        it.copy(
                            busy = false,
                            feed = listOf(post) + it.feed,
                            info = "Publicado",
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo publicar") }
                }
        }
    }

    fun setAutoPublicStats(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoPublicStats(enabled)
            if (enabled && _state.value.signedIn) {
                preferences.setPublicStatsSyncPending(true)
                val ok = publicStatsSyncManager.syncIfPossible()
                if (ok) {
                    val profile = runCatching { repository.loadProfile() }.getOrNull()
                    _state.update { it.copy(profile = profile ?: it.profile, myStats = profile?.stats ?: it.myStats) }
                }
            }
        }
    }

    fun createReply(postId: String, body: String, parentReplyId: String? = null) {
        val text = body.trim()
        if (text.isEmpty()) return
        if (text.length > 1000) {
            _state.update { it.copy(error = "La respuesta es demasiado larga (máximo 1000 caracteres)") }
            return
        }
        if (!_state.value.signedIn) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.createReply(postId, parentReplyId, text) }
                .onSuccess { reply ->
                    _state.update { state ->
                        state.copy(
                            busy = false,
                            info = "Respuesta publicada",
                            feed = state.feed.map { post ->
                                if (post.id == postId) {
                                    post.copy(replies = post.replies + reply)
                                } else {
                                    post
                                }
                            },
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(busy = false, error = error.message ?: "No se pudo publicar la respuesta")
                    }
                }
        }
    }

    fun deleteReply(postId: String, reply: SocialReply) {
        if (reply.authorId != _state.value.profile?.id) {
            _state.update { it.copy(error = "Solo puedes eliminar tus propias respuestas") }
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.deleteReply(reply.id) }
                .onSuccess {
                    _state.update { state ->
                        val removedIds = mutableSetOf(reply.id)
                        var changed = true
                        while (changed) {
                            changed = false
                            state.feed.firstOrNull { it.id == postId }?.replies.orEmpty().forEach { item ->
                                if (item.parentReplyId in removedIds && removedIds.add(item.id)) changed = true
                            }
                        }
                        state.copy(
                            busy = false,
                            info = "Respuesta eliminada",
                            feed = state.feed.map { post ->
                                if (post.id == postId) {
                                    post.copy(replies = post.replies.filterNot { it.id in removedIds })
                                } else {
                                    post
                                }
                            },
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(busy = false, error = error.message ?: "No se pudo eliminar la respuesta")
                    }
                }
        }
    }

    fun deletePost(post: SocialPost) {
        if (post.authorId != _state.value.profile?.id) {
            _state.update { it.copy(error = "Solo puedes eliminar tus propias publicaciones") }
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.deletePost(post.id, post.imagePath) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            busy = false,
                            feed = it.feed.filterNot { item -> item.id == post.id },
                            info = "Publicación eliminada",
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "No se pudo eliminar la publicación") }
                }
        }
    }

    fun deleteAccount() {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repository.deleteAccount() }
                .onSuccess { _state.update { it.copy(busy = false, signedIn = false, profile = null, feed = emptyList(), profiles = emptyList()) } }
                .onFailure { error -> _state.update { it.copy(busy = false, error = error.message ?: "No se pudo eliminar la cuenta") } }
        }
    }
}
