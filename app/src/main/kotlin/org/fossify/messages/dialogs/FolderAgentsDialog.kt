package org.fossify.messages.dialogs

import android.app.Activity
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.helpers.AgentHandoffHelper
import org.fossify.messages.helpers.HandoffApp
import org.fossify.messages.models.Folder

/**
 * Lets the user pick at most one installed app a folder hands messages off to.
 * Defaults to Android digital assistants (ACTION_ASSIST & ACTION_SEND), with a collapsible
 * "Show other apps" section for any other text-sharing app.
 */
class FolderAgentsDialog(
    private val activity: Activity,
    folder: Folder,
    private val callback: (selectedPackages: List<String>) -> Unit,
) {
    private var selectedPackage: String? = folder.targetAgentPackages().firstOrNull()
    private val radioButtons = mutableListOf<Pair<String?, RadioButton>>()

    init {
        ensureBackgroundThread {
            val allApps = AgentHandoffHelper.queryAvailableApps(activity)
            val installedPackages = allApps.map { it.packageName }.toSet()
            if (selectedPackage !in installedPackages) {
                selectedPackage = null
            }
            val assistants = allApps.filter { it.isAssistant }
            val others = allApps.filterNot { it.isAssistant }
            val hasSelectedOther = others.any { it.packageName == selectedPackage }

            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val content = buildContentView(assistants, others, expandOthersInitially = hasSelectedOther)
                val scroll = ScrollView(activity).apply { addView(content) }

                activity.getAlertDialogBuilder()
                    .setPositiveButton(org.fossify.commons.R.string.ok) { _, _ ->
                        val chosen = selectedPackage?.takeIf { it in installedPackages }
                        callback(listOfNotNull(chosen))
                    }
                    .setNegativeButton(org.fossify.commons.R.string.cancel, null)
                    .apply {
                        activity.setupDialogStuff(scroll, this, R.string.folder_target_agents)
                    }
            }
        }
    }

    private fun buildContentView(
        assistants: List<HandoffApp>,
        others: List<HandoffApp>,
        expandOthersInitially: Boolean,
    ): LinearLayout {
        val textColor = activity.getProperTextColor()
        val primaryColor = activity.getProperPrimaryColor()
        val pad = activity.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.activity_margin)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)

            addView(optionRadioButton(null, activity.getString(R.string.no_target_agent), textColor))
            addView(sectionHeader(activity.getString(R.string.digital_assistants), primaryColor))

            if (assistants.isEmpty()) {
                addView(
                    TextView(activity).apply {
                        text = activity.getString(R.string.no_digital_assistants_found)
                        setTextColor(textColor)
                        alpha = EMPTY_HINT_ALPHA
                        setPadding(0, pad / QUARTER_DIVISOR, 0, pad / 2)
                    }
                )
            } else {
                assistants.forEach { app ->
                    addView(optionRadioButton(app.packageName, app.label, textColor))
                }
            }

            if (others.isNotEmpty()) {
                addOthersSection(this, others, expandOthersInitially, textColor, primaryColor, pad)
            }
        }
    }

    private fun addOthersSection(
        parent: LinearLayout,
        others: List<HandoffApp>,
        expandInitially: Boolean,
        textColor: Int,
        primaryColor: Int,
        pad: Int,
    ) {
        val othersContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (expandInitially) View.VISIBLE else View.GONE
            others.forEach { app ->
                addView(optionRadioButton(app.packageName, app.label, textColor))
            }
        }

        val toggle = TextView(activity).apply {
            text = activity.getString(
                if (expandInitially) R.string.hide_other_apps else R.string.show_other_apps
            )
            setTextColor(primaryColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, SECTION_TEXT_SP)
            setPadding(0, pad / 2, 0, pad / 2)
            setOnClickListener {
                val show = othersContainer.visibility != View.VISIBLE
                othersContainer.visibility = if (show) View.VISIBLE else View.GONE
                text = activity.getString(
                    if (show) R.string.hide_other_apps else R.string.show_other_apps
                )
            }
        }
        parent.addView(toggle)
        parent.addView(othersContainer)
    }

    private fun sectionHeader(title: String, color: Int): TextView {
        val pad = activity.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.small_margin)
        return TextView(activity).apply {
            text = title
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, SECTION_TEXT_SP)
            setPadding(0, pad, 0, pad)
        }
    }

    private fun optionRadioButton(packageName: String?, label: String, textColor: Int): RadioButton {
        val button = RadioButton(activity).apply {
            text = label
            setTextColor(textColor)
            isChecked = selectedPackage == packageName
            setOnClickListener {
                selectPackage(packageName)
            }
        }
        radioButtons.add(packageName to button)
        return button
    }

    private fun selectPackage(packageName: String?) {
        selectedPackage = packageName
        radioButtons.forEach { (pkg, radio) ->
            radio.isChecked = pkg == packageName
        }
    }

    companion object {
        private const val SECTION_TEXT_SP = 14f
        private const val EMPTY_HINT_ALPHA = 0.7f
        private const val QUARTER_DIVISOR = 4
    }
}
