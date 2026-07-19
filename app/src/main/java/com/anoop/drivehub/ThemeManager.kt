import android.content.Context
import android.content.res.Configuration
import java.util.Calendar

object ThemeManager {

    fun isDarkMode(context: Context): Boolean {
        val prefs = context.getSharedPreferences("settings", 0)

        val isAuto = prefs.getBoolean("auto_mode", false)
        var isDark = prefs.getBoolean("dark_mode", false)

        if (isAuto) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            isDark = hour >= 18 || hour <= 6
        }

        return isDark
    }
}