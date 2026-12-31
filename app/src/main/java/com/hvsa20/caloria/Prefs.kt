package com.hvsa20.caloria

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("caloria", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("api_key", "") ?: ""
        set(value) = sp.edit().putString("api_key", value.trim()).apply()
}
