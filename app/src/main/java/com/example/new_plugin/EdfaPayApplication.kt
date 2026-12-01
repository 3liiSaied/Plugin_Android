package com.example.new_plugin

import android.app.Application
import com.edfapay.payment_gateway.app.core.EdfaPgSdk

class EdfaPayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.EDFAPAY_API_KEY.isNotBlank() && BuildConfig.EDFAPAY_BASE_URL.isNotBlank()) {
            EdfaPgSdk.enableLogs = BuildConfig.DEBUG
            EdfaPgSdk.initialize(
                apiKey = "9E9C9C0554155C6453E5D4E0E03809C682EB8BD6D272C9E3D6B8889BFBEF5102",
                baseUrl = BuildConfig.EDFAPAY_BASE_URL,
            )
        }
    }
}
