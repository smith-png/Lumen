package com.example.data

import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import rikka.shizuku.Shizuku

/** The two network modes, switched with the shell's telephony command through Shizuku. */
object NetworkSwitch {
    // Android numbers each radio type; type n is bit n-1. NR is 20.
    enum class Mode(val label: String, types: List<Int>) {
        NR_ONLY("NR only", listOf(20)),
        // GSM, WCDMA (including HSPA), LTE and NR.
        AUTO("NR / LTE / GSM / WCDMA", listOf(1, 2, 3, 8, 9, 10, 13, 15, 16, 19, 20));

        val mask: Long = types.fold(0L) { bits, type -> bits or (1L shl (type - 1)) }
    }

    fun running(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun allowed(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** SIM slot used for mobile data. */
    private fun slot(): Int {
        if (Build.VERSION.SDK_INT < 29) return 0
        return SubscriptionManager.getSlotIndex(SubscriptionManager.getDefaultDataSubscriptionId())
            .coerceAtLeast(0)
    }

    /** What the phone reports for the user's allowed types, or null if the command failed. */
    fun read(): String? = run("get-allowed-network-types-for-users", "-s", slot().toString())

    fun set(mode: Mode): Boolean = run(
        "set-allowed-network-types-for-users", "-s", slot().toString(),
        java.lang.Long.toBinaryString(mode.mask),
    ) != null

    /** Matches the reply, which is either type names or a bit string depending on the build. */
    fun modeOf(reply: String): Mode? {
        val text = reply.trim()
        if (text.isNotEmpty() && text.all { it == '0' || it == '1' }) {
            val bits = text.toLongOrNull(2)
            return Mode.entries.firstOrNull { it.mask == bits }
        }
        val names = text.uppercase().split('|', ',', ' ').filter { it.isNotBlank() }
        return when {
            names == listOf("NR") -> Mode.NR_ONLY
            "NR" in names && "LTE" in names && "GSM" in names -> Mode.AUTO
            else -> null
        }
    }

    // Shizuku.newProcess is not public in this API version, hence reflection.
    private fun run(vararg args: String): String? = runCatching {
        val start = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
        ).apply { isAccessible = true }
        val command = arrayOf("cmd", "phone", *args)
        val process = start.invoke(null, command, null, null) as Process
        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor() == 0) output.trim() else null
    }.getOrNull()
}
