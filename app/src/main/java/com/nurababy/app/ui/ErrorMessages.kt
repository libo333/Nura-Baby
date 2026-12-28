package com.nurababy.app.ui

import androidx.annotation.StringRes
import com.nurababy.app.R
import com.nurababy.app.data.AppError

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.NICKNAME_REQUIRED -> R.string.error_nickname_required
    AppError.NICKNAME_TOO_LONG -> R.string.error_nickname_too_long
    AppError.BIRTH_DATE_IN_FUTURE -> R.string.error_birth_date_in_future
    AppError.END_NOT_AFTER_START -> R.string.error_end_before_start
    AppError.END_IN_FUTURE -> R.string.error_end_in_future
    AppError.OVERLAPS_EXISTING -> R.string.error_overlap
    AppError.BABY_PROFILE_MISSING -> R.string.error_baby_profile_missing
    AppError.TIMER_ALREADY_RUNNING -> R.string.error_timer_already_running
    AppError.NO_RUNNING_TIMER -> R.string.error_no_running_timer
    AppError.RECORD_NOT_FOUND -> R.string.error_record_not_found
    AppError.RECORD_IS_RUNNING -> R.string.error_record_is_running
    AppError.CLOCK_BEFORE_START -> R.string.error_clock_before_start
    AppError.WAKE_ALREADY_RUNNING -> R.string.error_wake_already_running
    AppError.CARE_TIME_IN_FUTURE -> R.string.error_care_time_in_future
    AppError.CARE_VALUE_INVALID -> R.string.error_care_value_invalid
}
