package com.atel.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.atel.ui.compose.MilestonesScreen
import com.atel.ui.theme.AselTheme

/**
 * Modern Jetpack Compose implementation of Milestones
 * This replaces the old XML-based MilestonesFragment
 */
class MilestonesFragmentCompose : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            // Dispose composition when view lifecycle is destroyed
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            
            setContent {
                AselTheme {
                    MilestonesScreen()
                }
            }
        }
    }
}
