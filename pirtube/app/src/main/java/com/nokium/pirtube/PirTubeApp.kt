package com.nokium.pirtube
import android.app.Application
import com.nokium.pirtube.net.PirTubeNetwork
import com.nokium.pirtube.extractor.ExtractorBootstrap
import com.nokium.pirtube.data.AppDatabase
class PirTubeApp : Application() {
 val database by lazy { AppDatabase.get(this) }
 override fun onCreate() { super.onCreate(); PirTubeNetwork.initialize(); ExtractorBootstrap.initialize(PirTubeNetwork.client) }
}
