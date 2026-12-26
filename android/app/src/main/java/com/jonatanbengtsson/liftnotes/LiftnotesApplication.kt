package com.jonatanbengtsson.liftnotes

import android.app.Application

class LiftnotesApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
