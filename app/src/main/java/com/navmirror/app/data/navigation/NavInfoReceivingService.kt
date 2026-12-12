package com.navmirror.app.data.navigation

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.google.android.libraries.mapsplatform.turnbyturn.TurnByTurnManager
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Sink receiving live turn-by-turn NavInfo packets from Google Navigation SDK. */
interface NavigationTelemetrySink {
    fun onNavInfoReceived(navInfo: NavInfo)
}

/**
 * Bound Service registered with Navigator.registerServiceForNavUpdates().
 * Uses Hilt @AndroidEntryPoint to forward turn-by-turn updates cleanly into the repository layer.
 */
@AndroidEntryPoint
class NavInfoReceivingService : Service() {

    @Inject
    lateinit var telemetrySink: NavigationTelemetrySink

    private val turnByTurnManager: TurnByTurnManager by lazy { TurnByTurnManager.createInstance() }
    private lateinit var incomingMessenger: Messenger

    override fun onCreate() {
        super.onCreate()
        val handler = object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what == TurnByTurnManager.MSG_NAV_INFO) {
                    val navInfo = turnByTurnManager.readNavInfoFromBundle(msg.data)
                    if (navInfo != null) {
                        telemetrySink.onNavInfoReceived(navInfo)
                    }
                } else {
                    super.handleMessage(msg)
                }
            }
        }
        incomingMessenger = Messenger(handler)
    }

    override fun onBind(intent: Intent): IBinder = incomingMessenger.binder
}
