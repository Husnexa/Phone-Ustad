package pk.husnexa.phoneustad.core

object StepMaker {
    private val idShape = Regex("[A-Za-z0-9_.]{1,80}:id/[A-Za-z0-9_]{1,80}")

    /** Names used for every control, or for another button on each tab ("fab"). */
    private val uselessIds = setOf("fab", "name_removed", "content", "container", "root", "button", "icon", "title", "text")

    /** "com.whatsapp:id/send" becomes "send", so WhatsApp and WhatsApp Business match each other. */
    fun idName(raw: String?): String? =
        raw?.takeIf { idShape.matches(it) }?.substringAfter(":id/")
            // WhatsApp ships several layouts of its message bar; this is the same button in each.
            ?.let { if (it.startsWith("input_attach_button")) "input_attach_button" else it }?.takeIf { it.lowercase() !in uselessIds }

    /**
     * Null means "choose it yourself": a row of a list (a chat, a photo), or a control with no
     * reliable clue. Nothing about it is kept.
     */
    fun clues(screen: Screen, tapped: UiNode): Clues? {
        if (tapped.inList && tapped.concept == null) return null
        if (tapped.digit || Private.id(tapped.viewId)) return null
        val id = tapped.viewId?.takeIf { id -> screen.nodes.count { it.viewId == id } <= 1 }
        if (id == null && tapped.concept == null) return null
        return Clues(
            id, tapped.concept, tapped.cls, tapped.path.takeLast(GuideFile.MAX_PATH),
            ((tapped.box.l + tapped.box.r) / 2f / screen.width).coerceIn(0f, 1f),
            ((tapped.box.t + tapped.box.b) / 2f / screen.height).coerceIn(0f, 1f),
        )
    }
}
