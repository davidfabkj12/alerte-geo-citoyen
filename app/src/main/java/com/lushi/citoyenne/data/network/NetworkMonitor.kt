package com.lushi.citoyenne.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

/**
 * Suit la connectivité Internet du système et l'expose en [LiveData]
 * (`true` = en ligne). Singleton démarré une fois depuis l'activité hôte ;
 * sert à afficher un bandeau hors-ligne global.
 *
 * On s'appuie sur `registerDefaultNetworkCallback` (API 24+, = minSdk) et la
 * capability `VALIDATED` pour refléter « Internet réellement accessible » et pas
 * seulement « une interface est active ».
 */
object NetworkMonitor {

    private val _enLigne = MutableLiveData(true)
    val enLigne: LiveData<Boolean> = _enLigne

    private var demarre = false

    fun demarrer(context: Context) {
        if (demarre) return
        val cm = context.applicationContext
            .getSystemService(ConnectivityManager::class.java) ?: return

        _enLigne.postValue(estEnLigne(cm))

        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _enLigne.postValue(true)
            }

            override fun onLost(network: Network) {
                // Re-vérifie : il peut rester un autre réseau actif.
                _enLigne.postValue(estEnLigne(cm))
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                _enLigne.postValue(ok)
            }
        })
        demarre = true
    }

    private fun estEnLigne(cm: ConnectivityManager): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
