package com.hogar.guardian

import android.app.Application

class GuardianApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        FirebaseBridge.init(this)
        if (Prefs.protegido) {
            GuardianService.arrancar(this)
        }
    }
}
