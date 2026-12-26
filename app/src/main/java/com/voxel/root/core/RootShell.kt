package com.voxel.root.core

import android.util.Base64
import com.voxel.root.VoxelApp

/** Runs one shell command as uid 0: over adb with su, or over the q2 channel. */
object RootShell {

    fun exec(command: String, timeoutSec: Int = 30): Pair<Boolean, String> {
        val serial = runCatching {
            AdbBinary.firstSerial(AdbBinary.devices(VoxelApp.appContext).out)
        }.getOrNull()
        if (serial != null) {
            val encoded = Base64.encodeToString(command.toByteArray(), Base64.NO_WRAP)
            val r = AdbBinary.shell(
                VoxelApp.appContext,
                serial,
                "echo $encoded | base64 -d > /data/local/tmp/.voxel_cmd; " +
                    "su -c 'sh /data/local/tmp/.voxel_cmd'",
                timeoutSec = timeoutSec,
            )
            if (r.code == 0) return true to r.out
        }
        if (Headset.detect()?.usesQ2Channel == true) {
            val out = Q2Channel.exec(command, budgetMs = timeoutSec * 1000)
            if (out != null) return true to out
        }
        return false to ""
    }
}

// Made by dup3r
