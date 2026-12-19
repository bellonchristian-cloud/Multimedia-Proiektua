package eus.christian.myapplication.domain.engine

object BodyWeightLoad {
    fun isBodyWeightExercise(equipment: String?): Boolean {
        val normalized = equipment?.trim()?.lowercase() ?: return false
        return normalized == "body weight" || normalized == "bodyweight"
    }

    /**
     * Para ejercicios de peso corporal, lo introducido en el campo de peso es lastre y se suma
     * al peso corporal del perfil. En el resto de ejercicios el peso introducido ya es la carga total.
     */
    fun effectiveWeightKg(
        enteredWeightKg: Double?,
        bodyWeightKg: Double?,
        isBodyWeight: Boolean,
    ): Double {
        val entered = enteredWeightKg ?: 0.0
        return if (isBodyWeight) entered + (bodyWeightKg ?: 0.0) else entered
    }
}
