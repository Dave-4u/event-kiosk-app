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

    const val OLD_EMULATOR_DEFAULT = "http://10.0.2.2:4000" // v1.3.2: the built-in default that older APKs (up to 1.3.1) used

    /**
     * v1.3.2: picks the address to use when the app starts.
     * Nothing saved -> the built-in address. The old emulator default saved -> the built-in address (Dave's ngrok link).
     * Anything else someone saved on purpose (e.g. a Wi-Fi address) -> keep it exactly as saved.
     */
    fun startupServer(saved: String?, builtIn: String): String { // the address the app should start with
        if (saved == null || saved.isBlank()) return builtIn // nothing saved yet: use the built-in address
        if (isOldEmulatorDefault(saved)) return builtIn // the old emulator default (with or without a final "/"): move to the built-in address
        return saved // a different address was saved on purpose: keep it exactly as it was saved
    } // end of startupServer

    fun isOldEmulatorDefault(saved: String?): Boolean = // true if this saved address is the old emulator default
        saved?.trim()?.trimEnd('/') == OLD_EMULATOR_DEFAULT // ignore spaces around it and a final "/"

    private fun guessScheme(s: String): String { // picks http or https for an address typed without one
        val hostAndPort = s.substringBefore("/") // e.g. "192.168.0.5:4000" or "abc.trycloudflare.com"
        val host = hostAndPort.substringBefore(":") // just the name or IP
        val hasPort = hostAndPort.contains(":") // a port like :4000 means a computer on your own network
        val isIp = host.all { it.isDigit() || it == '.' } // numbers and dots only = an IP address
        val isLocalName = !host.contains(".") // "localhost" or "my-pc" = this network only
        return if (hasPort || isIp || isLocalName) "http://" else "https://" // internet names (like a Cloudflare tunnel) use https
    } // end of guessScheme
} // end of ServerUrl
