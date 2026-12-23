package dev.lsands.tvhome.looks

import android.content.res.AssetManager
import android.graphics.Typeface

/** Outfit, in the three weights Home uses, all from one variable font file. */
class Type(assets: AssetManager) {
    val light = weight(assets, 300)
    val regular = weight(assets, 400)
    val medium = weight(assets, 500)

    private fun weight(assets: AssetManager, value: Int): Typeface =
        Typeface.Builder(assets, "fonts/outfit.ttf").setFontVariationSettings("'wght' $value").build()
            ?: Typeface.create(Typeface.DEFAULT, value, false)
}
