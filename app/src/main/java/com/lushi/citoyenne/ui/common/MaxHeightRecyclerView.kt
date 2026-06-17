package com.lushi.citoyenne.ui.common

import android.content.Context
import android.util.AttributeSet
import androidx.core.content.res.use
import androidx.recyclerview.widget.RecyclerView
import com.lushi.citoyenne.R

/**
 * RecyclerView qui se mesure jusqu'à une hauteur maximale (`app:maxHeight`).
 * En dessous du seuil, la liste reste compacte (wrap) ; au-delà, elle se plafonne
 * et défile à l'intérieur — pratique pour intégrer une liste dans un écran scrollable
 * sans qu'elle occupe toute la page.
 */
class MaxHeightRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private var maxHeight: Int = 0

    init {
        context.obtainStyledAttributes(attrs, R.styleable.MaxHeightRecyclerView).use {
            maxHeight = it.getDimensionPixelSize(R.styleable.MaxHeightRecyclerView_maxHeight, 0)
        }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val spec = if (maxHeight > 0) {
            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST)
        } else {
            heightSpec
        }
        super.onMeasure(widthSpec, spec)
    }
}
