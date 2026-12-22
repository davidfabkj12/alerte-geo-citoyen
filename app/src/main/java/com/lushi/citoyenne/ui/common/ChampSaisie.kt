package com.lushi.citoyenne.ui.common

import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.view.accessibility.AccessibilityNodeInfo
import com.google.android.material.textfield.TextInputEditText

/**
 * Champ de formulaire dont le libellé reste lu par TalkBack une fois le champ rempli.
 *
 * TextInputLayout transmet son libellé comme indication du champ ; TalkBack 17 ne lit plus cette
 * indication dès que le champ contient du texte (« Lou. Zone d'édition »). Le libellé est donc
 * aussi porté par l'infobulle du nœud d'accessibilité, que TalkBack lit après le rôle. Rien ne
 * change à l'écran ni à l'appui long : seule la description du champ pour l'accessibilité change.
 */
class ChampSaisie : TextInputEditText {
    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        // Champ vide : TalkBack lit déjà l'indication, l'infobulle la répéterait.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !text.isNullOrEmpty()) {
            info.tooltipText = hint
        }
    }
}
