package io.github.kuddev.pebrel.mobile.ui

/** Candidates only. Terminal output never initiates a file read. */
internal object TerminalPaths {
    private val token = Regex("""[\x60"']([^\x60"'\r\n]{1,1024})[\x60"']|[^\s<>()\[\]{}\x60"'|，。；：]+""")
    private val position = Regex(""":\d{1,9}(?::\d{1,9})?$""")
    private val extension = Regex("""\.[a-zA-Z][a-zA-Z0-9]{0,11}$""")
    private val drive = Regex("""^[a-zA-Z]:[\\/]""")

    fun scan(text: String): List<String> {
        val paths = linkedSetOf<String>()
        for (line in text.takeLast(64000).lineSequence()) {
            for (match in token.findAll(line)) {
                val raw = match.groups[1]?.value ?: match.value.trimEnd(',', '.', ';', ':')
                val path = raw.replace(position, "")
                if (path.length !in 2..1024 || !safe(path)) continue
                val name = path.substringAfterLast('/').substringAfterLast('\\')
                if (name.isBlank() || name == "." || name == "..") continue
                if (!extension.containsMatchIn(name) && !drive.containsMatchIn(path) &&
                    !path.startsWith('/') && !path.startsWith("./") && !path.startsWith("../")) continue
                paths.remove(path)
                paths.add(path)
                if (paths.size > 40) paths.remove(paths.first())
            }
        }
        return paths.toList().asReversed()
    }

    private fun safe(path: String): Boolean {
        if (path.isBlank() || path.any { it.isISOControl() } ||
            path.startsWith("//") || path.startsWith("\\") || path.contains("://")) return false
        return ':' !in path.drop(if (drive.containsMatchIn(path)) 2 else 0)
    }

    fun resolve(path: String, base: String, sftp: Boolean): String? {
        if (!safe(path) || path.startsWith("~")) return null
        if (drive.containsMatchIn(path)) return path.takeUnless { sftp }
        if (path.startsWith('/')) return path.takeIf { sftp || !drive.containsMatchIn(base) }
        if (!safe(base)) return null
        if (!sftp && drive.containsMatchIn(base)) return base.trimEnd('/', '\\') + "\\" + path.replace('/', '\\')
        if (!base.startsWith('/') || '\\' in path) return null
        return base.trimEnd('/') + "/" + path
    }
}
