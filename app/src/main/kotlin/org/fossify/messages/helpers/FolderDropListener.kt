package org.fossify.messages.helpers

import android.graphics.Rect
import android.view.DragEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import org.fossify.messages.models.Message
import kotlin.math.hypot

/** What a drag out of the inbox carries. */
class DraggedMessages(val messages: List<Message>)

/**
 * Lets messages dragged out of the inbox be dropped onto a folder of the drawer.
 * The drawer slides out once the messages really move, so that a plain long press only selects.
 */
class FolderDropListener(
    private val drawer: DrawerLayout,
    private val getFolderRows: () -> List<View>,
    private val onDrop: (messages: List<Message>, folderRow: View) -> Unit,
) : View.OnDragListener {
    private val dragSlop = ViewConfiguration.get(drawer.context).scaledTouchSlop * SLOP_FACTOR
    private var startX = 0f
    private var startY = 0f
    private var hasStartLocation = false
    private var hoveredRow: View? = null

    override fun onDrag(view: View, event: DragEvent): Boolean {
        val dragged = event.localState as? DraggedMessages ?: return false
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> hasStartLocation = false
            DragEvent.ACTION_DRAG_LOCATION -> {
                if (!hasStartLocation) {
                    startX = event.x
                    startY = event.y
                    hasStartLocation = true
                }

                if (hypot(event.x - startX, event.y - startY) > dragSlop) {
                    drawer.openDrawer(GravityCompat.START)
                }

                hover(getRowAt(event))
            }

            DragEvent.ACTION_DROP -> getRowAt(event)?.let { onDrop(dragged.messages, it) }
            DragEvent.ACTION_DRAG_ENDED -> {
                hover(null)
                drawer.closeDrawer(GravityCompat.START)
            }
        }

        return true
    }

    private fun hover(row: View?) {
        if (row != hoveredRow) {
            hoveredRow?.isActivated = false
            row?.isActivated = true
            hoveredRow = row
        }
    }

    private fun getRowAt(event: DragEvent): View? {
        val bounds = Rect()
        drawer.getGlobalVisibleRect(bounds)
        val x = bounds.left + event.x.toInt()
        val y = bounds.top + event.y.toInt()
        return getFolderRows().firstOrNull { it.getGlobalVisibleRect(bounds) && bounds.contains(x, y) }
    }

    companion object {
        private const val SLOP_FACTOR = 3
    }
}
