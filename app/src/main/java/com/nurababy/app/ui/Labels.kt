package com.nurababy.app.ui

import androidx.annotation.StringRes
import com.nurababy.app.R
import com.nurababy.app.data.SleepType

@StringRes
fun SleepType.labelRes(): Int = when (this) {
    SleepType.NAP -> R.string.sleep_type_nap
    SleepType.NIGHT_SLEEP -> R.string.sleep_type_night_sleep
    SleepType.NIGHT_WAKE -> R.string.sleep_type_night_wake
}
