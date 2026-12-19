package com.idola.game.net

/** Contenu du QR code de connexion : idola://join?ip=...&port=...&code=...&pw=0|1 */
data class JoinLink(val ip: String, val port: Int, val code: String, val passwordProtected: Boolean) {
    fun encode(): String = "idola://join?ip=$ip&port=$port&code=$code&pw=${if (passwordProtected) 1 else 0}"

    companion object {
        private val ipRegex = Regex("^(\\d{1,3})(\\.\\d{1,3}){3}$")

        fun parse(raw: String): JoinLink? {
            val text = raw.trim()
            if (!text.startsWith("idola://join?")) return null
            val params = text.substringAfter('?').split('&').mapNotNull {
                val i = it.indexOf('=')
                if (i <= 0) null else it.substring(0, i) to it.substring(i + 1)
            }.toMap()
            val ip = params["ip"]?.takeIf { ipRegex.matches(it) } ?: return null
            val port = params["port"]?.toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
            val code = params["code"]?.uppercase()?.takeIf { it.length in 4..8 && it.all { c -> c.isLetterOrDigit() } } ?: return null
            return JoinLink(ip, port, code, params["pw"] == "1")
        }
    }
}
