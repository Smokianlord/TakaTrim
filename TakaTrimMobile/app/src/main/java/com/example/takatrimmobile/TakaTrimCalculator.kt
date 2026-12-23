package com.example.takatrimmobile

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure calculation logic, kept free of Android/Compose so it can be unit tested on the JVM.
 * Mirrors the desktop app (bkash_zero_balance_desktop_app.py).
 */
enum class TransferMethod(val label: String) {
    NPSB("NPSB"),
    BANK("Bank Transfer"),
}

enum class FeeRounding(val label: String, val mode: RoundingMode) {
    NORMAL("Round normally", RoundingMode.HALF_UP),
    CUT_DOWN("Cut extra decimals", RoundingMode.DOWN),
}

/** Fee % as listed on bkash.com in December 2026. Each rate can be changed in the app. */
enum class Bank(val label: String, val defaultPercent: String) {
    OTHER("Other bank", "1.10"),
    AB("AB Bank", "1.10"),
    AGRANI("Agrani Bank", "1.00"),
    BRAC("BRAC Bank", "1.10"),
    CITY("City Bank", "1.10"),
    DHAKA("Dhaka Bank", "1.10"),
    EASTERN("Eastern Bank", "1.10"),
    IFIC("IFIC Bank", "1.10"),
    MUTUAL_TRUST("Mutual Trust Bank", "1.10"),
    PUBALI("Pubali Bank", "1.10"),
    SONALI("Sonali Bank", "1.00"),
    SOUTHEAST("Southeast Bank", "1.10"),
    VISA("Visa debit card", "1.25"),
}

/** Remembered fee for NPSB (rate = Tk per 1,000) or for one bank (rate = percent). */
data class FeeProfile(
    val rate: String,
    val minFee: String = "0",
    val rounding: FeeRounding = FeeRounding.NORMAL,
) {
    fun toSettings() = FeeSettings(
        npsbPer1000 = rate,
        bankPercent = rate,
        minFee = minFee,
        rounding = rounding,
    )

    companion object {
        /** [bank] is null for NPSB. */
        fun default(bank: Bank?) = FeeProfile(rate = bank?.defaultPercent ?: "8.50")
    }
}

data class LearnedRate(val percent: BigDecimal, val rounding: FeeRounding)

data class FeeSettings(
    val npsbPer1000: String = "8.50",
    val bankPercent: String = "1.10",
    val minFee: String = "0",
    val rounding: FeeRounding = FeeRounding.NORMAL,
)

data class CalculationResult(
    val transfer: BigDecimal,
    val fee: BigDecimal,
    val total: BigDecimal,
    val remaining: BigDecimal,
    val exact: Boolean,
)

class CalculatorException(message: String) : IllegalArgumentException(message)

object TakaTrimCalculator {
    private val MAX_AMOUNT = BigDecimal("100000000")
    private val HUNDRED = BigDecimal("100")
    private val THOUSAND = BigDecimal("1000")

    /** Parses user text such as "1,000.50", "৳ 940.39" or "940 Tk". */
    fun parseNumber(text: String, fieldName: String): BigDecimal {
        var cleaned = text.trim()
        for (junk in listOf(",", "৳", "Tk", "tk", "TK", " ")) {
            cleaned = cleaned.replace(junk, "")
        }
        if (cleaned.isEmpty()) throw CalculatorException("$fieldName cannot be empty.")

        val number = cleaned.toBigDecimalOrNull()
            ?: throw CalculatorException("$fieldName is not a valid number.")
        if (number.abs() > MAX_AMOUNT) throw CalculatorException("$fieldName is too large.")
        return number
    }

    fun parseMoney(text: String, fieldName: String): BigDecimal =
        parseNumber(text, fieldName).setScale(2, RoundingMode.HALF_UP)

    /** Formats a rate with at least 2 decimals and no trailing zeros after that. */
    fun plainRate(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return stripped.setScale(maxOf(2, stripped.scale())).toPlainString()
    }

    /** Checks a profile typed by the user and returns it tidied up. */
    fun validated(profile: FeeProfile) = profile.copy(
        rate = plainRate(parseFeeSetting(profile.rate, "Fee rate")),
        minFee = plainRate(parseFeeSetting(profile.minFee, "Minimum fee")),
    )

    /**
     * Works out the fee percent and rounding from one real bKash transfer.
     * The shown fee is already rounded, so many rates fit it. Real rates are tidy numbers,
     * so take the tidiest one that reproduces the fee exactly.
     */
    fun learnFeeRate(
        amountText: String,
        feeText: String,
        preferred: FeeRounding = FeeRounding.NORMAL,
    ): LearnedRate {
        val amount = parseMoney(amountText, "Amount")
        val fee = parseMoney(feeText, "Fee")
        if (amount.signum() <= 0 || fee.signum() <= 0) {
            throw CalculatorException("Enter the amount and the fee, both above 0.")
        }
        val raw = fee.multiply(HUNDRED).divide(amount, 12, RoundingMode.HALF_UP)
        if (raw > BigDecimal("5")) {
            throw CalculatorException("That fee is over 5% of the amount. Check both numbers.")
        }
        val modes = listOf(preferred) + FeeRounding.entries.filter { it != preferred }
        for (step in listOf("0.05", "0.01", "0.005", "0.001").map(::BigDecimal)) {
            val percent = raw.divide(step, 0, RoundingMode.HALF_UP).multiply(step)
            for (rounding in modes) {
                val candidate = amount.multiply(percent).divide(HUNDRED).setScale(2, rounding.mode)
                if (candidate.compareTo(fee) == 0) return LearnedRate(percent, rounding)
            }
        }
        return LearnedRate(raw.setScale(6, RoundingMode.HALF_UP), preferred)
    }

    private fun parseFeeSetting(text: String, fieldName: String): BigDecimal {
        val number = parseNumber(text, fieldName)
        if (number.signum() < 0) throw CalculatorException("$fieldName cannot be negative.")
        return number
    }

    private data class ParsedSettings(
        val npsbPer1000: BigDecimal,
        val bankPercent: BigDecimal,
        val minFee: BigDecimal,
        val rounding: RoundingMode,
    )

    private fun parse(settings: FeeSettings) = ParsedSettings(
        npsbPer1000 = parseFeeSetting(settings.npsbPer1000, "NPSB fee"),
        bankPercent = parseFeeSetting(settings.bankPercent, "Bank transfer fee %"),
        minFee = parseFeeSetting(settings.minFee, "Minimum fee").setScale(2, RoundingMode.HALF_UP),
        rounding = settings.rounding.mode,
    )

    private fun fee(amount: BigDecimal, method: TransferMethod, s: ParsedSettings): BigDecimal =
        when (method) {
            TransferMethod.NPSB ->
                amount.multiply(s.npsbPer1000).divide(THOUSAND).setScale(2, s.rounding)

            TransferMethod.BANK -> {
                val fee = amount.multiply(s.bankPercent).divide(HUNDRED).setScale(2, s.rounding)
                if (fee < s.minFee) s.minFee else fee
            }
        }

    fun calculateFee(amount: BigDecimal, method: TransferMethod, settings: FeeSettings = FeeSettings()): BigDecimal =
        fee(amount.setScale(2, RoundingMode.HALF_UP), method, parse(settings))

    /**
     * Highest transfer whose transfer + fee does not exceed the balance.
     * Fees are non-negative and never decrease as the transfer grows, so transfer + fee is
     * strictly increasing per paisa and a binary search gives the same answer as checking every paisa.
     */
    fun findTransferAmount(
        balanceText: String,
        method: TransferMethod,
        settings: FeeSettings = FeeSettings(),
    ): CalculationResult {
        val balance = parseMoney(balanceText, "Balance")
        if (balance.signum() <= 0) throw CalculatorException("Balance must be greater than 0.")
        val parsed = parse(settings)

        var low = 0L
        var high = balance.movePointRight(2).toLong()
        var best: Triple<BigDecimal, BigDecimal, BigDecimal>? = null

        while (low <= high) {
            val mid = (low + high) / 2L
            val transfer = BigDecimal.valueOf(mid, 2)
            val feeValue = fee(transfer, method, parsed)
            val total = transfer.add(feeValue)
            if (total <= balance) {
                best = Triple(transfer, feeValue, total)
                low = mid + 1L
            } else {
                high = mid - 1L
            }
        }

        val zero = BigDecimal("0.00")
        val (transfer, feeValue, total) = best ?: Triple(zero, zero, zero)
        return CalculationResult(
            transfer = transfer.setScale(2, RoundingMode.HALF_UP),
            fee = feeValue.setScale(2, RoundingMode.HALF_UP),
            total = total.setScale(2, RoundingMode.HALF_UP),
            remaining = balance.subtract(total).setScale(2, RoundingMode.HALF_UP),
            exact = best != null && total.compareTo(balance) == 0,
        )
    }
}
