package com.example

import android.app.Application
import com.example.data.BeamRepository
import com.example.data.local.BeamDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.IptvHttp
import com.example.data.network.XtreamApi
import com.example.player.StreamPlayerController

class AppContainer(application: Application) {
    val database: BeamDatabase = BeamDatabase.getInstance(application)
    val prefs: UserPreferencesRepository = UserPreferencesRepository(application)
    val iptvHttp: IptvHttp = IptvHttp()
    val xtreamApi: XtreamApi = XtreamApi(iptvHttp)
    val updateChecker: GitHubUpdateChecker = GitHubUpdateChecker(iptvHttp.client)
    val repository: BeamRepository = BeamRepository(
        dao = database.beamDao(),
        prefs = prefs,
        http = iptvHttp,
        api = xtreamApi
    )
    val playerController: StreamPlayerController = StreamPlayerController(
        context = application.applicationContext,
        iptvHttp = iptvHttp
    )
}

class BeamApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
