package vn.projectb.app

enum class SetupStep { ENABLE, SELECT, DONE }

object SetupStatus {
    /** Các id là tên component đầy đủ (`ComponentName.flattenToString()`). */
    fun step(enabledIds: List<String>, currentId: String?, ourId: String): SetupStep = when {
        ourId !in enabledIds -> SetupStep.ENABLE
        currentId != ourId -> SetupStep.SELECT
        else -> SetupStep.DONE
    }
}
