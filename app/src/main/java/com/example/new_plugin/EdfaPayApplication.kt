package com.example.new_plugin

import android.app.Application
import com.edfapay.payment_gateway.app.core.EdfaPgSdk

class EdfaPayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.EDFAPAY_API_KEY.isNotBlank() && BuildConfig.EDFAPAY_BASE_URL.isNotBlank()) {
            EdfaPgSdk.enableLogs = BuildConfig.DEBUG
            EdfaPgSdk.initialize(
                apiKey = "",
                baseUrl = BuildConfig.EDFAPAY_BASE_URL,
            )
        }
    }
}
