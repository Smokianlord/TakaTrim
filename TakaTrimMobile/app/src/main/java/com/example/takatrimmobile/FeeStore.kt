package com.example.takatrimmobile

import android.content.Context
import androidx.core.content.edit

/** Remembers fee profiles and the last choices between runs. The balance is never stored. */
class FeeStore(context: Context) {
    private val prefs = context.getSharedPreferences("takatrim", Context.MODE_PRIVATE)

    var method: TransferMethod
        get() = TransferMethod.entries.find { it.name == prefs.getString("method", null) } ?: TransferMethod.NPSB
        set(value) = prefs.edit { putString("method", value.name) }

    var bank: Bank
        get() = Bank.entries.find { it.name == prefs.getString("bank", null) } ?: Bank.OTHER
        set(value) = prefs.edit { putString("bank", value.name) }

    /** [bank] is null for NPSB. */
    fun profile(bank: Bank?): FeeProfile {
        val key = bank?.name ?: "NPSB"
        val default = FeeProfile.default(bank)
        return FeeProfile(
            rate = prefs.getString("$key.rate", null) ?: default.rate,
            minFee = prefs.getString("$key.minFee", null) ?: default.minFee,
            rounding = FeeRounding.entries.find { it.name == prefs.getString("$key.rounding", null) }
                ?: default.rounding,
        )
    }

    fun save(bank: Bank?, profile: FeeProfile) {
        val key = bank?.name ?: "NPSB"
        prefs.edit {
            putString("$key.rate", profile.rate)
            putString("$key.minFee", profile.minFee)
            putString("$key.rounding", profile.rounding.name)
        }
    }
}
