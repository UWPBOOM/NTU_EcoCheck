package com.ntu.electricity

import android.app.Application
import com.ntu.electricity.data.local.AppDatabase
import com.ntu.electricity.data.local.UserPreferences

class EcoCheckApplication : Application() {
    val preferences by lazy { UserPreferences(this) }
    val database by lazy { AppDatabase.getInstance(this) }
}
