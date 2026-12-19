package eus.christian.myapplication.app.navigation

object Routes {
    const val HOME = "home"
    const val PLANS = "plans"
    const val RECOVERY = "recovery"
    const val PERFORMANCE = "performance"
    const val PROGRESS = "progress"
    const val WORKOUT = "workout"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LICENSES = "licenses"
    const val GALLERY = "gallery"
    const val SOCIAL = "social"
    const val PLAN_DETAIL = "plan/{planId}"
    const val SESSION_EDITOR = "session/{sessionId}"
    const val EXERCISE_DETAIL = "exercise/{exerciseId}"

    fun planDetail(planId: String): String = "plan/$planId"
    fun sessionEditor(sessionId: String): String = "session/$sessionId"
    fun exerciseDetail(exerciseId: String): String = "exercise/$exerciseId"
}
