package com.nurababy.app.ui

import androidx.annotation.StringRes
import com.nurababy.app.R
import com.nurababy.app.data.CareType
import com.nurababy.app.data.SleepType
import com.nurababy.app.prediction.SuggestionConfidence

@StringRes
fun SleepType.labelRes(): Int = when (this) {
    SleepType.NAP -> R.string.sleep_type_nap
    SleepType.NIGHT_SLEEP -> R.string.sleep_type_night_sleep
    SleepType.NIGHT_WAKE -> R.string.sleep_type_night_wake
}

@StringRes
fun SuggestionConfidence.labelRes(): Int = when (this) {
    SuggestionConfidence.LOW -> R.string.confidence_low
    SuggestionConfidence.MEDIUM -> R.string.confidence_medium
    SuggestionConfidence.HIGH -> R.string.confidence_high
}

@StringRes
fun CareType.labelRes(): Int = when (this) {
    CareType.FEEDING -> R.string.care_type_feeding
    CareType.DIAPER -> R.string.care_type_diaper
    CareType.SOLID_FOOD -> R.string.care_type_solid_food
    CareType.TEMPERATURE -> R.string.care_type_temperature
    CareType.MEDICATION -> R.string.care_type_medication
}
