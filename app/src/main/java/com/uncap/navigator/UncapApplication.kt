package com.uncap.navigator

import android.app.Application
import com.uncap.navigator.database.UncapDatabase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class UncapApplication : Application() {
    val db: UncapDatabase by lazy { UncapDatabase.getInstance(this) }

    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
}
