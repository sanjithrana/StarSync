package io.nexora.sync

val providers = mapOf("drive" to "Google Drive", "dropbox" to "Dropbox", "onedrive" to "OneDrive")

data class RemoteConfig(val name: String, val options: Map<String, String>) {
    val label get() = "${providers[options["type"]]} · $name"
}

fun parseRemotes(text: String): List<RemoteConfig> {
    require(text.length <= 1048576 && !text.contains("RCLONE_ENCRYPT_V")) {
        "Choose an unencrypted Rclone configuration under 1 MB."
    }
    val sections = linkedMapOf<String, MutableMap<String, String>>()
    var current: MutableMap<String, String>? = null
    for (raw in text.lineSequence()) {
        val line = raw.trim().removePrefix("\uFEFF")
        if (line.startsWith("[") && line.endsWith("]")) {
            val name = line.drop(1).dropLast(1)
            require(name.isNotBlank() && name !in sections) { "Invalid or duplicate account name." }
            current = mutableMapOf()
            sections[name] = current
        } else if ('=' in line && !line.startsWith("#") && !line.startsWith(";")) {
            current?.set(line.substringBefore('=').trim(), line.substringAfter('=').trim())
        }
    }
    return sections.mapNotNull { (name, options) ->
        val type = options["type"]
        if (type !in providers || options["token"].isNullOrBlank()) return@mapNotNull null
        val keys = setOf("type","token","client_id","client_secret") + when (type) {
            "onedrive" -> {
                if (options["drive_id"].isNullOrBlank() || options["drive_type"].isNullOrBlank() ||
                    options["region"].orEmpty() !in listOf("", "global")) return@mapNotNull null
                setOf("drive_id","drive_type")
            }
            "drive" -> setOf("scope","root_folder_id","team_drive","resource_key")
            else -> emptySet()
        }
        RemoteConfig(name, options.filterKeys { it in keys })
    }.also { require(it.isNotEmpty()) { "No supported OAuth accounts found. Use rclone config on your computer first." } }
}
