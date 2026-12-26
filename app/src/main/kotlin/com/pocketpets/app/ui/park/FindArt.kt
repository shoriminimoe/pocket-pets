package com.pocketpets.app.ui.park

import androidx.annotation.DrawableRes
import com.pocketpets.app.R
import com.pocketpets.app.domain.park.Find

/** Each find is drawn in a cell of this many art pixels, standing on its bottom row. */
const val FIND_SIZE = 16

/** What it looks like in the cat's mouth: a fish leaves its bowl at home. */
@get:DrawableRes
val Find.carriedIcon: Int
    get() =
        when (this) {
            Find.Goldfish -> R.drawable.fish_goldfish
            Find.Koi -> R.drawable.fish_koi
            Find.Moonfish -> R.drawable.fish_moonfish
            else -> icon
        }

@get:DrawableRes
val Find.icon: Int
    get() =
        when (this) {
            Find.Feather -> R.drawable.find_feather
            Find.Acorn -> R.drawable.find_acorn
            Find.PineCone -> R.drawable.find_pine_cone
            Find.Pebble -> R.drawable.find_pebble
            Find.RedLeaf -> R.drawable.find_red_leaf
            Find.BottleCap -> R.drawable.find_bottle_cap
            Find.Button -> R.drawable.find_button
            Find.SnailShell -> R.drawable.find_snail_shell
            Find.Daisy -> R.drawable.find_daisy
            Find.Twig -> R.drawable.find_twig
            Find.Chestnut -> R.drawable.find_chestnut
            Find.Eggshell -> R.drawable.find_eggshell
            Find.PaperBoat -> R.drawable.find_paper_boat
            Find.Ribbon -> R.drawable.find_ribbon
            Find.TennisBall -> R.drawable.find_tennis_ball
            Find.Marble -> R.drawable.find_marble
            Find.Clover -> R.drawable.find_clover
            Find.SilverKey -> R.drawable.find_key
            Find.OldCoin -> R.drawable.find_coin
            Find.Fossil -> R.drawable.find_fossil
            Find.StarStone -> R.drawable.find_star_stone
            Find.Goldfish -> R.drawable.find_goldfish
            Find.Koi -> R.drawable.find_koi
            Find.Moonfish -> R.drawable.find_moonfish
        }
