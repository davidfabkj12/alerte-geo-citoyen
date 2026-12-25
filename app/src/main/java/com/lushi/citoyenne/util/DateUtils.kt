package com.lushi.citoyenne.util

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Utilitaires de formatage des dates renvoyées par le backend (ISO 8601, UTC). */
object DateUtils {

    /**
     * Convertit un horodatage ISO du backend (ex. `2026-06-04T12:34:56.789Z`)
     * en texte lisible dans le fuseau [cible] (ex. `4 juin 2026 à 14:34`).
     * Renvoie la chaîne d'entrée telle quelle si elle est illisible, "" si vide.
     */
    /** Instant présent au format ISO 8601 UTC (ex. 2026-10-25T14:03:07.120Z), compatible API 24. */
    fun maintenantIso(): String = isoDepuis(System.currentTimeMillis())

    /** Instant [ms] (depuis 1970) au format ISO 8601 UTC, compatible API 24. */
    fun isoDepuis(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(java.util.Date(ms))

    /** Inverse de [isoDepuis] : instant en ms depuis 1970, ou null si le texte est illisible. */
    fun msDepuisIso(iso: String): Long? = try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(iso)?.time
    } catch (e: java.text.ParseException) {
        null
    }

    fun formaterDateIso(iso: String?, cible: TimeZone = TimeZone.getDefault()): String {
        if (iso.isNullOrBlank()) return ""
        return try {
            // On ne garde que "yyyy-MM-ddTHH:mm:ss" (millisecondes/timezone ignorées).
            val brut = iso.take(19)
            val parseur = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.FRANCE).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parseur.parse(brut) ?: return iso
            SimpleDateFormat("d MMM yyyy 'à' HH:mm", Locale.FRANCE).apply {
                timeZone = cible
            }.format(date)
        } catch (e: Exception) {
            iso
        }
    }
}
