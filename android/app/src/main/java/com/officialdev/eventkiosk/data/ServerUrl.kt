package com.officialdev.eventkiosk.data // this file lives in the "data" part of the app

/** Cleans up what someone types as the server address. */
object ServerUrl { // a single shared helper
    fun normalize(input: String): String? { // returns a clean address, or null if it makes no sense
        var s = input.trim().trimEnd('/') // remove spaces and a trailing "/"
        if (s.isEmpty()) return null // nothing typed
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = guessScheme(s) + s // add http:// or https:// if they forgot
        val host = s.substringAfter("://").substringBefore("/").substringBefore(":") // the computer name or IP
        if (host.isBlank() || host.contains(" ")) return null // empty or has spaces: not valid
        return s // looks fine
    } // end of normalize

    private fun guessScheme(s: String): String { // picks http or https for an address typed without one
        val hostAndPort = s.substringBefore("/") // e.g. "192.168.0.5:4000" or "abc.trycloudflare.com"
        val host = hostAndPort.substringBefore(":") // just the name or IP
        val hasPort = hostAndPort.contains(":") // a port like :4000 means a computer on your own network
        val isIp = host.all { it.isDigit() || it == '.' } // numbers and dots only = an IP address
        val isLocalName = !host.contains(".") // "localhost" or "my-pc" = this network only
        return if (hasPort || isIp || isLocalName) "http://" else "https://" // internet names (like a Cloudflare tunnel) use https
    } // end of guessScheme
} // end of ServerUrl
