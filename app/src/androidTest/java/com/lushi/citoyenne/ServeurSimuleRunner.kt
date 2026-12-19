package com.lushi.citoyenne

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import com.lushi.citoyenne.data.network.ApiClient

/**
 * Lanceur des tests instrumentés. Il démarre [ServeurSimule] et lui adresse l'API avant
 * le premier accès à [ApiClient] : aucun test ne peut joindre le serveur configuré dans
 * local.properties, même si l'appareil garde une session ouverte et connaît sa position.
 */
class ServeurSimuleRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        ServeurSimule.demarrer()
        System.setProperty(ApiClient.PROPRIETE_URL_TEST, ServeurSimule.url)
        super.onCreate(arguments)
    }
}
