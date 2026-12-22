package com.lushi.citoyenne

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.appcompat.content.res.AppCompatResources
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.hypot

/**
 * Android étire l'icône de démarrage sur toute sa zone, puis n'en garde que le disque
 * central, soit les deux tiers de la largeur. Tout ce qui en sort est rogné à l'écran.
 */
@RunWith(AndroidJUnit4::class)
class IconeDemarrageTest {

    @Test
    fun le_symbole_tient_dans_le_disque_visible() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        val icone = AppCompatResources.getDrawable(contexte, R.drawable.splash_lushisure)!!
        val cote = icone.intrinsicWidth
        assertTrue("taille propre absente", cote > 0)
        assertEquals(cote, icone.intrinsicHeight)

        val image = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
        icone.setBounds(0, 0, cote, cote)
        icone.draw(Canvas(image))

        val centre = cote / 2.0
        val rayon = cote / 3.0
        var rognes = 0
        for (y in 0 until cote) for (x in 0 until cote) {
            if (Color.alpha(image.getPixel(x, y)) != 0 &&
                hypot(x + 0.5 - centre, y + 0.5 - centre) > rayon
            ) rognes++
        }
        assertEquals("pixels hors du disque visible", 0, rognes)
        assertTrue("symbole absent", Color.alpha(image.getPixel(cote / 2, cote / 2)) != 0)
    }
}
