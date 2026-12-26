package com.pocketpets.app.ui.pet

import androidx.annotation.DrawableRes
import com.pocketpets.app.R
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage

/** Every pose of a cat. The rows are listed in tools/generate_cat.py. */
@DrawableRes
fun catSheet(
    stage: GrowthStage,
    coat: Coat,
): Int =
    when (coat) {
        Coat.Ginger -> stage.pick(R.drawable.cat_baby_ginger, R.drawable.cat_juvenile_ginger, R.drawable.cat_adult_ginger)
        Coat.GreyTabby -> stage.pick(R.drawable.cat_baby_grey_tabby, R.drawable.cat_juvenile_grey_tabby, R.drawable.cat_adult_grey_tabby)
        Coat.Black -> stage.pick(R.drawable.cat_baby_black, R.drawable.cat_juvenile_black, R.drawable.cat_adult_black)
        Coat.Tuxedo -> stage.pick(R.drawable.cat_baby_tuxedo, R.drawable.cat_juvenile_tuxedo, R.drawable.cat_adult_tuxedo)
        Coat.White -> stage.pick(R.drawable.cat_baby_white, R.drawable.cat_juvenile_white, R.drawable.cat_adult_white)
        Coat.Calico -> stage.pick(R.drawable.cat_baby_calico, R.drawable.cat_juvenile_calico, R.drawable.cat_adult_calico)
        Coat.Siamese -> stage.pick(R.drawable.cat_baby_siamese, R.drawable.cat_juvenile_siamese, R.drawable.cat_adult_siamese)
    }

/** What shows of a cat that is hiding. */
@DrawableRes
fun tellSheet(
    stage: GrowthStage,
    coat: Coat,
): Int =
    when (coat) {
        Coat.Ginger -> stage.pick(R.drawable.tell_baby_ginger, R.drawable.tell_juvenile_ginger, R.drawable.tell_adult_ginger)
        Coat.GreyTabby -> stage.pick(R.drawable.tell_baby_grey_tabby, R.drawable.tell_juvenile_grey_tabby, R.drawable.tell_adult_grey_tabby)
        Coat.Black -> stage.pick(R.drawable.tell_baby_black, R.drawable.tell_juvenile_black, R.drawable.tell_adult_black)
        Coat.Tuxedo -> stage.pick(R.drawable.tell_baby_tuxedo, R.drawable.tell_juvenile_tuxedo, R.drawable.tell_adult_tuxedo)
        Coat.White -> stage.pick(R.drawable.tell_baby_white, R.drawable.tell_juvenile_white, R.drawable.tell_adult_white)
        Coat.Calico -> stage.pick(R.drawable.tell_baby_calico, R.drawable.tell_juvenile_calico, R.drawable.tell_adult_calico)
        Coat.Siamese -> stage.pick(R.drawable.tell_baby_siamese, R.drawable.tell_juvenile_siamese, R.drawable.tell_adult_siamese)
    }

private fun GrowthStage.pick(
    baby: Int,
    juvenile: Int,
    adult: Int,
): Int =
    when (this) {
        GrowthStage.BABY -> baby
        GrowthStage.JUVENILE -> juvenile
        GrowthStage.ADULT -> adult
    }
