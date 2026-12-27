package com.pocketpets.app.ui.pet

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatArtTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    /** As the files are named: GreyTabby is grey_tabby. */
    private val Coat.file get() = name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").lowercase()

    @Test fun `every stage in every coat has the drawings that are named after it`() {
        for (coat in Coat.entries) {
            for (stage in GrowthStage.entries) {
                val name = "${stage.name.lowercase()}_${coat.file}"
                assertThat(resources.getResourceEntryName(catSheet(stage, coat))).isEqualTo("cat_$name")
                assertThat(resources.getResourceEntryName(tellSheet(stage, coat))).isEqualTo("tell_$name")
            }
        }
    }
}
