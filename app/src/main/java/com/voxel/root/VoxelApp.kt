package com.voxel.root

import android.app.Application
import android.content.Context

/** Holds the app context for the core helpers that run outside a composable. */
class VoxelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
    }

    companion object {
        lateinit var appContext: Context
    }
}

// Made by dup3r
