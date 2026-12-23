package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.GeoPoint
import com.example.model.SaudiPlace
import com.example.model.TransportMode

/**
 * Official 1-tap Google Maps route pairing for live crowdsourced road traffic & accident detection.
 * Opens turn-by-turn navigation straight in Google Maps when installed (or web Google Maps fallback).
 */
fun buildGoogleMapsNavigationUri(
    destination: GeoPoint,
    mode: TransportMode
): String {
    val modeCode = when (mode) {
        TransportMode.WALKING -> "w"
        TransportMode.CYCLING -> "b"
        else -> "d"
    }
    return "google.navigation:q=${destination.latitude},${destination.longitude}&mode=$modeCode"
}

fun openInGoogleMapsNavigation(
    context: Context,
    destination: SaudiPlace,
    mode: TransportMode
) {
    val navUri = Uri.parse(buildGoogleMapsNavigationUri(destination.location, mode))
    val mapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(mapsIntent)
        true
    }.getOrDefault(false)

    if (!launched) {
        val travelMode = when (mode) {
            TransportMode.WALKING -> "walking"
            TransportMode.CYCLING -> "bicycling"
            TransportMode.TRANSIT, TransportMode.BUS -> "transit"
            TransportMode.DRIVING -> "driving"
        }
        val webUri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1&destination=${destination.location.latitude},${destination.location.longitude}&travelmode=$travelMode"
        )
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}
