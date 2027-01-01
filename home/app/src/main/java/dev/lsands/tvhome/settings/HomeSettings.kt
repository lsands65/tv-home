package dev.lsands.tvhome.settings

import android.content.Context
import android.content.SharedPreferences
import dev.lsands.tvhome.art.ArtDim
import dev.lsands.tvhome.art.ArtPace
import dev.lsands.tvhome.art.ArtShow
import dev.lsands.tvhome.art.ArtStay
import dev.lsands.tvhome.art.Favorites
import dev.lsands.tvhome.art.Piece
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Mat
import dev.lsands.tvhome.scene.BackgroundChange
import dev.lsands.tvhome.saver.SaverShow
import dev.lsands.tvhome.saver.SaverWait
import dev.lsands.tvhome.tiles.Tile
import dev.lsands.tvhome.update.Channel

/**
 * The choices made on the TV, kept on the TV. An update of the app leaves them alone.
 * The values here are only what a TV starts with.
 */
class HomeSettings(context: Context) {
    private val saved: SharedPreferences = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    var look: Look
        get() = Look.named(saved.getString("look", null))
        set(value) = saved.edit().putString("look", value.name).apply()

    var change: BackgroundChange
        get() = BackgroundChange.entries.firstOrNull { it.name == saved.getString("change", null) } ?: BackgroundChange.EVERY_HOUR
        set(value) = saved.edit().putString("change", value.name).apply()

    /** The keys of the dock's tiles, in order. */
    var dock: List<String>
        get() = saved.getString("dock", null)?.split('\n')?.filter { it.isNotEmpty() } ?: STARTING_DOCK
        set(value) = saved.edit().putString("dock", value.joinToString("\n")).apply()

    var hidden: Set<String>
        get() = saved.getString("hidden", null)?.split('\n')?.filterTo(LinkedHashSet()) { it.isNotEmpty() } ?: STARTING_HIDDEN
        set(value) = saved.edit().putString("hidden", value.joinToString("\n")).apply()

    /** The TV input the Steam Deck is on, or null until one is chosen. */
    var steamInput: String?
        get() = saved.getString("steam_input", null)
        set(value) = saved.edit().putString("steam_input", value).apply()

    /** The network address of the Steam Deck's dock, which the tile sends a wake signal to, or null to send none. */
    var deckAddress: String?
        get() = saved.getString("deck_address", null)
        set(value) = saved.edit().putString("deck_address", value).apply()

    var saverWait: SaverWait
        get() = SaverWait.entries.firstOrNull { it.name == saved.getString("saver_wait", null) } ?: SaverWait.MINUTE
        set(value) = saved.edit().putString("saver_wait", value.name).apply()

    var saverShow: SaverShow
        get() = SaverShow.entries.firstOrNull { it.name == saved.getString("saver_show", null) } ?: SaverShow.PAINTINGS
        set(value) = saved.edit().putString("saver_show", value.name).apply()

    var channel: Channel
        get() = Channel.entries.firstOrNull { it.name == saved.getString("channel", null) } ?: Channel.STABLE
        set(value) = saved.edit().putString("channel", value.name).apply()

    /** Which painting the screensaver shows next. */
    var saverIndex: Int
        get() = saved.getInt("saver_index", 0)
        set(value) = saved.edit().putInt("saver_index", value).apply()

    var artShow: ArtShow
        get() = ArtShow.entries.firstOrNull { it.name == saved.getString("art_show", null) } ?: ArtShow.ALL
        set(value) = saved.edit().putString("art_show", value.name).apply()

    var artPace: ArtPace
        get() = ArtPace.entries.firstOrNull { it.name == saved.getString("art_pace", null) } ?: ArtPace.HOUR
        set(value) = saved.edit().putString("art_pace", value.name).apply()

    var artMat: Mat
        get() = Mat.entries.firstOrNull { it.name == saved.getString("art_mat", null) } ?: Mat.NONE
        set(value) = saved.edit().putString("art_mat", value.name).apply()

    var artDim: ArtDim
        get() = ArtDim.entries.firstOrNull { it.name == saved.getString("art_dim", null) } ?: ArtDim.EIGHT
        set(value) = saved.edit().putString("art_dim", value.name).apply()

    var artStay: ArtStay
        get() = ArtStay.entries.firstOrNull { it.name == saved.getString("art_stay", null) } ?: ArtStay.FOUR
        set(value) = saved.edit().putString("art_stay", value.name).apply()

    var favorites: List<Piece>
        get() = Favorites.read(saved.getString("favorites", null).orEmpty())
        set(value) = saved.edit().putString("favorites", Favorites.write(value)).apply()

    /** Which painting Art mode shows, and since when. */
    val artTurn get() = saved.getInt("art_turn", 0)
    val artSince get() = saved.getLong("art_since", 0L)

    fun setArt(turn: Int, now: Long) = saved.edit().putInt("art_turn", turn).putLong("art_since", now).apply()

    /** How often the look's background has changed, which says which one is showing, and since when. */
    fun sceneTurn(look: Look) = saved.getInt("scene_${look.name}", 0)
    val sceneSince get() = saved.getLong("scene_since", 0L)

    fun setScene(look: Look, turn: Int, now: Long) =
        saved.edit().putInt("scene_${look.name}", turn).putLong("scene_since", now).apply()

    companion object {
        val STARTING_DOCK = listOf(
            "org.jellyfin.androidtv",
            "com.google.android.youtube.tv",
            "ar.tvplayer.tv",
            Tile.STEAM.key,
            "com.limelight",
            Tile.SETTINGS.key,
        )
        val STARTING_HIDDEN = setOf(
            "com.vt.tv.tvcenter", "com.vt.tv.singlelisten", "com.vt.tv.ai_sense", "com.spocky.projengmenu",
        )
    }
}
