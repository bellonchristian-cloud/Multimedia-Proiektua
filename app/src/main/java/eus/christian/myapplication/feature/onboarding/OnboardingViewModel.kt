package eus.christian.myapplication.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.model.Sex
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val profileDao: ProfileDao,
    private val preferences: AppPreferences,
    private val clock: AppClock,
) : ViewModel() {
    fun complete(sex: Sex, name: String, weightKg: Double?) {
        viewModelScope.launch {
            val now = clock.now()
            val existing = profileDao.getProfile()
            val profile = (existing ?: UserProfileEntity(
                id = "local",
                displayName = "",
                createdAt = now,
                updatedAt = now,
            )).copy(
                displayName = name.trim().ifEmpty { "Atleta" },
                sex = sex,
                updatedAt = now,
            )
            profileDao.upsertProfile(profile)
            if (weightKg != null && weightKg in 20.0..400.0) {
                profileDao.insertBodyWeight(
                    BodyWeightLogEntity(
                        id = UUID.randomUUID().toString(),
                        measuredAt = now,
                        localDate = clock.today(),
                        weightKg = weightKg,
                    ),
                )
            }
            preferences.setOnboardingDone(true)
        }
    }
}
