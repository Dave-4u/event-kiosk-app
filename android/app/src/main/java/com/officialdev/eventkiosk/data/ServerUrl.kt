package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

/** Cleans up what someone types as the server address. */
object ServerUrl { // a single shared helper
    fun normalize(input: String): String? { // returns a clean address, or null if it makes no sense
        var s = input.trim().trimEnd('/') // remove spaces and a trailing "/"
        if (s.isEmpty()) return null // nothing typed
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s" // add http:// if they forgot
        val host = s.substringAfter("://").substringBefore("/").substringBefore(":") // the computer name or IP
        if (host.isBlank() || host.contains(" ")) return null // empty or has spaces: not valid
        return s // looks fine
    } // end of normalize
} // end of ServerUrl
