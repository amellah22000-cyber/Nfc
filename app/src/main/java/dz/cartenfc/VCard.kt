package dz.cartenfc

object VCard {
    fun build(name: String, phone: String, email: String, org: String): String {
        val sb = StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        sb.append("FN:").append(name).append("\r\n")
        sb.append("N:;").append(name).append(";;;\r\n")
        if (org.isNotBlank()) sb.append("ORG:").append(org).append("\r\n")
        if (phone.isNotBlank()) sb.append("TEL;TYPE=CELL:").append(phone).append("\r\n")
        if (email.isNotBlank()) sb.append("EMAIL:").append(email).append("\r\n")
        sb.append("END:VCARD\r\n")
        return sb.toString()
    }

    /** Retourne [nom, téléphone, email, société] */
    fun parse(text: String): List<String> {
        var fn = ""; var tel = ""; var mail = ""; var org = ""
        text.lines().forEach { l ->
            val v = l.substringAfter(':', "").trim()
            when {
                l.startsWith("FN") -> fn = v
                l.startsWith("TEL") -> tel = v
                l.startsWith("EMAIL") -> mail = v
                l.startsWith("ORG") -> org = v
            }
        }
        return listOf(fn, tel, mail, org)
    }
}
