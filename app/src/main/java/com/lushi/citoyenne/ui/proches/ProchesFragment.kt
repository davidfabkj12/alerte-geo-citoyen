package com.lushi.citoyenne.ui.proches

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.lushi.citoyenne.R
import com.lushi.citoyenne.R.layout.fragment_proches

class ProchesFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(fragment_proches, container, false)
    }
}