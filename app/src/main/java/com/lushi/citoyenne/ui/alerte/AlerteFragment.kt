package com.lushi.citoyenne.ui.alerte

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.lushi.citoyenne.R
import com.lushi.citoyenne.R.layout.fragment_alerte

class AlerteFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(fragment_alerte, container, false)
    }
}