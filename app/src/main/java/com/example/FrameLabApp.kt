package com.example

import android.app.Application
import com.example.data.FrameLabDatabase
import com.example.data.SettingsRepository
import com.example.data.ShotRepository

class FrameLabApp : Application() {
    lateinit var database: FrameLabDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var shotRepository: ShotRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = FrameLabDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        shotRepository = ShotRepository(this, database.shotDao())
    }
}
