package org.fossify.messages.dialogs

import android.app.Activity
import android.content.DialogInterface.BUTTON_POSITIVE
import android.view.inputmethod.EditorInfo
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toast
import org.fossify.messages.databinding.DialogFolderNameBinding

class FolderNameDialog(
    private val activity: Activity,
    private val currentName: String = "",
    private val onCancel: () -> Unit = {},
    private val callback: (name: String) -> Unit,
) {
    init {
        val binding = DialogFolderNameBinding.inflate(activity.layoutInflater).apply {
            folderNameEditText.setText(currentName)
        }

        val titleId = if (currentName.isEmpty()) {
            org.fossify.commons.R.string.create_new_folder
        } else {
            org.fossify.commons.R.string.rename
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel) { _, _ -> onCancel() }
            .setOnCancelListener { onCancel() }
            .apply {
                activity.setupDialogStuff(binding.root, this, titleId) { alertDialog ->
                    alertDialog.showKeyboard(binding.folderNameEditText)
                    val positiveButton = alertDialog.getButton(BUTTON_POSITIVE)
                    positiveButton.setOnClickListener {
                        val name = binding.folderNameEditText.text.toString().trim()
                        if (name.isEmpty()) {
                            activity.toast(org.fossify.commons.R.string.empty_name)
                            return@setOnClickListener
                        }

                        callback(name)
                        alertDialog.dismiss()
                    }

                    // the keyboard can cover the buttons on small screens
                    binding.folderNameEditText.setOnEditorActionListener { _, actionId, _ ->
                        (actionId == EditorInfo.IME_ACTION_DONE).also { isDone ->
                            if (isDone) positiveButton.performClick()
                        }
                    }
                }
            }
    }
}
