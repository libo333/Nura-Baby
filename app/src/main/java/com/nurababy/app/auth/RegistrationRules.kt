package com.nurababy.app.auth

/** Rules for the analytics `register` event (contract 3.2, development doc 9.3). */
object RegistrationRules {
    /**
     * `register` is only reported the first time a uid is seen on this device, and never for an
     * empty uid.
     */
    fun shouldReportRegister(uid: String, registeredUids: Set<String>): Boolean =
        uid.isNotBlank() && uid !in registeredUids
}
