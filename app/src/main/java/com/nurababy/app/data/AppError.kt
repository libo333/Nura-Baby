package com.nurababy.app.data

/**
 * Domain errors that can be shown to the user as localized text.
 * The UI layer maps every value to a string resource so no copy lives in the data layer.
 */
enum class AppError {
    NICKNAME_REQUIRED,
    NICKNAME_TOO_LONG,
    BIRTH_DATE_IN_FUTURE,
    END_NOT_AFTER_START,
    END_IN_FUTURE,
    OVERLAPS_EXISTING,
    BABY_PROFILE_MISSING,
    TIMER_ALREADY_RUNNING,
    NO_RUNNING_TIMER,
    RECORD_NOT_FOUND,
    RECORD_IS_RUNNING,
    CLOCK_BEFORE_START,
    WAKE_ALREADY_RUNNING,
    CARE_TIME_IN_FUTURE,
    CARE_VALUE_INVALID
}

class AppException(val error: AppError) : IllegalArgumentException(error.name)
