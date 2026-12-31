package dev.klarheit.launcher.model

/** One home-screen slot: either an app or a folder. */
sealed interface ItemRef {
    data class App(val key: AppKey) : ItemRef

    data class Folder(val folderId: String) : ItemRef {
        init {
            require(folderId.isNotBlank()) { "folderId must not be blank" }
        }
    }
}
