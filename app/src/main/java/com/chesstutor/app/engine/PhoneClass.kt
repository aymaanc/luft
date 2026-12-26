package com.chesstutor.app.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Process

/** Whether this is a modest phone: little memory, or running the 32-bit engine. */
object PhoneClass {
    /** Phones sold as "2 GB" report a little less than that to apps. */
    private const val MODEST_RAM_BYTES = 2_200_000_000L

    fun isModest(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        return isModest(manager.isLowRamDevice, memory.totalMem, Process.is64Bit())
    }

    internal fun isModest(lowRamDevice: Boolean, totalRamBytes: Long, is64Bit: Boolean): Boolean =
        lowRamDevice || !is64Bit || totalRamBytes < MODEST_RAM_BYTES
}
