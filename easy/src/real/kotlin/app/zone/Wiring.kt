package app.zone

import android.content.Context
import android.os.Handler

fun makeEnv(context: Context, handler: Handler): Env = PhoneEnv(context, handler)
