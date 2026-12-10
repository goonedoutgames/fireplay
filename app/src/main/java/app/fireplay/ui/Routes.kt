package app.fireplay.ui

import android.net.Uri
import app.fireplay.feed.FeedKey
import app.fireplay.link.LinkTarget

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val DOWNLOADS = "downloads"
    const val ACCOUNT = "account"
    const val LOGIN = "login"
    const val FEED = "feed/{key}"
    const val VIEWER = "viewer/{key}/{index}"
    const val CREATOR = "creator/{name}"
    const val NICHE = "niche/{id}"
    const val LOCAL = "local/{uri}"
    const val PLAYLISTS = "playlists"
    const val BLOCKED = "blocked"
    const val PLAYLIST_EDIT = "playlist/{id}"

    val topLevel = setOf(HOME, DISCOVER, PLAYLISTS, DOWNLOADS, ACCOUNT)

    /** Editor for playlist [id], or a new one when null. */
    fun playlistEditor(id: String?) = "playlist/${Uri.encode(id ?: "new")}"

    fun feed(key: FeedKey) = "feed/${Uri.encode(key.encode())}"
    fun viewer(key: FeedKey, index: Int) = "viewer/${Uri.encode(key.encode())}/$index"
    fun creator(name: String) = "creator/${Uri.encode(name)}"
    fun niche(id: String) = "niche/${Uri.encode(id)}"
    fun local(uri: Uri) = "local/${Uri.encode(uri.toString())}"

    fun forLink(target: LinkTarget): String = when (target) {
        is LinkTarget.Watch -> viewer(FeedKey.Single(target.id), 0)
        is LinkTarget.Creator -> creator(target.username)
        is LinkTarget.Niche -> niche(target.id)
        is LinkTarget.Search -> feed(FeedKey.Tag(target.query))
    }
}
