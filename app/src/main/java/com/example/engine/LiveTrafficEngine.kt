package com.example.engine

import com.example.model.GeoPoint
import com.example.model.TrafficStatus

/**
 * Keyless honest traffic status provider.
 * Never fabricates traffic congestion and never requires an API key.
 * Community-submitted road hazards and closures remain fully active offline via Room.
 */
class LiveTrafficEngine {
    suspend fun fetchLiveTrafficAround(
        center: GeoPoint,
        isOnline: Boolean
    ): TrafficStatus {
        return TrafficStatus.Unavailable(
            reasonEn = if (isOnline) {
                "Keyless offline-first mode active — showing real community road reports (no commercial traffic feed)."
            } else {
                "Offline mode — showing locally saved community road reports."
            },
            reasonAr = if (isOnline) {
                "الوضع المفتوح بدون مفاتيح API مفعل — يتم عرض بلاغات الطريق المحلية."
            } else {
                "وضع عدم الاتصال — يتم عرض بلاغات الطريق المحفوظة محلياً."
            }
        )
    }
}
