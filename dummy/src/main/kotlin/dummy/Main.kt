package dummy

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Saves a "login" on first run so tests can prove data survives hiding. */
class Main : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("login", 0)
        if (!p.contains("token")) p.edit().putString("token", "logged-in").commit()
        setContentView(TextView(this).apply { text = "$packageName ${p.getString("token", "")}" })
    }
}
