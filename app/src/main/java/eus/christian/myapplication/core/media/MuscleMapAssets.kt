package eus.christian.myapplication.core.media

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Serializable
data class BodyViewBox(
    val originX: Double,
    val originY: Double,
    val width: Double,
    val height: Double,
)

@Serializable
data class BodyPartPaths(
    val slug: String,
    val common: List<String> = emptyList(),
    val left: List<String> = emptyList(),
    val right: List<String> = emptyList(),
)

@Serializable
data class MuscleBodyAsset(
    val viewBox: BodyViewBox,
    val parts: List<BodyPartPaths>,
)

@Singleton
class MuscleMapAssets @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, MuscleBodyAsset>()

    suspend fun load(gender: String, side: String): MuscleBodyAsset = withContext(Dispatchers.IO) {
        val key = "${if (gender == "female") "female" else "male"}_${if (side == "back") "back" else "front"}"
        cache[key]?.let { return@withContext it }
        val assetName = when (key) {
            "male_front" -> "male_front.json"
            "male_back" -> "male_back.json"
            "female_front" -> "female_front.json"
            else -> "female_back.json"
        }
        val stream = context.assets.open("muscles/$assetName")
        val parsed = stream.bufferedReader(Charsets.UTF_8).use { reader ->
            json.decodeFromString(MuscleBodyAsset.serializer(), reader.readText())
        }
        cache[key] = parsed
        parsed
    }
}
