package dev.lsands.tvhome.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.util.Log

data class HdmiInput(val id: String, val label: String)

/** The TV's HDMI sockets, and switching to one. */
class TvInputs(private val context: Context) {
    private val manager = context.getSystemService(TvInputManager::class.java)

    fun hdmi(): List<HdmiInput> = try {
        manager?.tvInputList.orEmpty()
            // A device that announces itself over HDMI shows up as a child of its socket. The socket stays put.
            .filter { it.isPassthroughInput && it.type == TvInputInfo.TYPE_HDMI && it.parentId == null }
            .map { HdmiInput(it.id, it.loadLabel(context)?.toString().orEmpty().ifBlank { "HDMI" }) }
            .sortedBy { it.label }
            .let(::numbered)
    } catch (e: RuntimeException) {
        Log.w("TvInputs", "The TV did not list its inputs", e)
        emptyList()
    }

    /** Shows the input. False when nothing on the TV would do it. */
    fun switchTo(id: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(TvContract.buildChannelUriForPassthroughInput(id), "vnd.android.cursor.item/channel")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // The TV's own app first: with a second app that claims channels, Android would ask which one to use.
        return start(Intent(intent).setPackage(TV_APP)) || start(intent)
    }

    private fun start(intent: Intent) = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w("TvInputs", "Not allowed to open the input", e)
        false
    }

    companion object {
        private const val TV_APP = "com.vt.tv.tvcenter"

        /** Sockets that share a name get a number, so they can be told apart. */
        fun numbered(inputs: List<HdmiInput>): List<HdmiInput> {
            val count = inputs.groupingBy { it.label }.eachCount()
            val seen = HashMap<String, Int>()
            return inputs.map {
                if (count.getValue(it.label) == 1) it
                else it.copy(label = "${it.label} ${seen.merge(it.label, 1, Int::plus)}")
            }
        }
    }
}
