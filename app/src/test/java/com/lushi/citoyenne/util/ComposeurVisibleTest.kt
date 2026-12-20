package com.lushi.citoyenne.util

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Depuis Android 11, `appeler()` ne trouve le composeur que si le manifeste le déclare
 * dans `<queries>` : sans cela, `resolveActivity()` renvoie null et les boutons d'appel
 * affichent « numéro indisponible ».
 */
class ComposeurVisibleTest {

    private fun enfants(parent: Element, balise: String): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }
            .filterIsInstance<Element>().filter { it.tagName == balise }

    @Test
    fun `le manifeste declare le composeur telephonique`() {
        val manifeste = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml")).documentElement
        val declare = enfants(manifeste, "queries").flatMap { enfants(it, "intent") }.any { intent ->
            enfants(intent, "action").any {
                it.getAttribute("android:name") == "android.intent.action.DIAL"
            } && enfants(intent, "data").any { it.getAttribute("android:scheme") == "tel" }
        }
        assertTrue("<queries> sans intention DIAL tel: : le composeur reste invisible", declare)
    }
}
