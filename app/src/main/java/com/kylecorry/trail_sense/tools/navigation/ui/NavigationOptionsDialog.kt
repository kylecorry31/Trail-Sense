package com.kylecorry.trail_sense.tools.navigation.ui

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import com.google.android.material.materialswitch.MaterialSwitch
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.AlertMode
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.shared.permissions.requestBackgroundNavigationPermission
import com.kylecorry.trail_sense.shared.permissions.requestBacktrackPermission
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackAutomations
import com.kylecorry.trail_sense.tools.paths.services.BacktrackToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.flow.first

class NavigationOptionsDialog : DialogFragment() {

    private val prefs by lazy { getAppService<UserPreferences>() }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val view = View.inflate(requireContext(), R.layout.dialog_navigation_options, null)
        val backgroundSwitch = view.findViewById<MaterialSwitch>(R.id.background_navigation_switch)
        val backtrackSwitch = view.findViewById<MaterialSwitch>(R.id.backtrack_switch)

        val wasBackgroundEnabled = prefs.navigation.isBackgroundNavigationEnabled
        backgroundSwitch.isChecked = wasBackgroundEnabled
        view.findViewById<View>(R.id.backtrack_option).isVisible = requireArguments().getBoolean(ARG_SHOW_BACKTRACK)

        return Alerts.dialogBuilder(
            requireContext(),
            getString(R.string.navigation_options),
            contentView = view,
            okText = getString(R.string.done),
            cancelText = null
        ) { cancelled ->
            if (!cancelled) {
                if (!backgroundSwitch.isChecked) {
                    prefs.navigation.isBackgroundNavigationEnabled = false
                }
                requireParentFragment().enableOptions(
                    background = backgroundSwitch.isChecked && !wasBackgroundEnabled,
                    backtrack = backtrackSwitch.isChecked
                )
            }
        }.create()
    }

    companion object {
        private const val TAG = "navigation-options"
        private const val ARG_SHOW_BACKTRACK = "show_backtrack"

        suspend fun showOnce(fragment: Fragment) {
            val prefs = getAppService<UserPreferences>().navigation
            val rules = getAppService<AutomationRepo>().getAll().first()
            if (!prefs.showNavigationOptions || !fragment.isAdded || fragment.childFragmentManager.isStateSaved) {
                return
            }

            prefs.showNavigationOptions = false
            NavigationOptionsDialog().apply {
                arguments = Bundle().apply { putBoolean(ARG_SHOW_BACKTRACK, automations.none { it in rules }) }
            }.show(fragment.childFragmentManager, TAG)
        }

        private fun Fragment.enableOptions(background: Boolean, backtrack: Boolean) {
            val onPermissionResult = { granted: Boolean ->
                if (granted) {
                    requestNotifications {
                        inBackground {
                            if (background) {
                                getAppService<UserPreferences>().navigation.isBackgroundNavigationEnabled = true
                            }
                            if (backtrack) {
                                enableBacktrack(requireContext())
                            }
                        }
                    }
                }
            }
            if (background) {
                requestBackgroundNavigationPermission(onPermissionResult)
            } else if (backtrack) {
                requestBacktrackPermission(onPermissionResult)
            } else if (getAppService<UserPreferences>().navigation.arrivedAlertMode != AlertMode.Off) {
                requestNotifications()
            }
        }

        private suspend fun enableBacktrack(context: Context) {
            getAppService<UserPreferences>().paths.stopOnlyAutomaticBacktrack = true
            getAppService<AutomationRepo>().enableAll(automations)
            if (getAppService<Navigator>().getDestination() != null) {
                val service = Tools.getService(context, PathsToolRegistration.SERVICE_BACKTRACK) as? BacktrackToolService
                service?.enable(automatic = true)
            }
        }

        private val automations = listOf(BacktrackAutomations.start, BacktrackAutomations.stop)
    }
}
