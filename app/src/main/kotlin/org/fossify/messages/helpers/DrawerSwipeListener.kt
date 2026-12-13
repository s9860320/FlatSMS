package org.fossify.messages.helpers

import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Opens the drawer on a swipe to the right anywhere over a list. With gesture navigation the
 * system keeps swipes from the screen edge for going back, so the drawer can't rely on those.
 */
class DrawerSwipeListener(private val drawer: DrawerLayout) : RecyclerView.SimpleOnItemTouchListener() {
    private val swipeSlop = ViewConfiguration.get(drawer.context).scaledTouchSlop * SLOP_FACTOR
    private var downX = 0f
    private var downY = 0f

    // taking the gesture over keeps it from also counting as a tap on the row below
    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = e.x
            downY = e.y
            return false
        }

        val distanceX = e.x - downX
        val isSwipe = e.actionMasked == MotionEvent.ACTION_MOVE &&
            distanceX > swipeSlop &&
            distanceX > abs(e.y - downY) * DIRECTION_RATIO

        if (isSwipe && drawer.getDrawerLockMode(GravityCompat.START) == DrawerLayout.LOCK_MODE_UNLOCKED) {
            drawer.openDrawer(GravityCompat.START)
            return true
        }

        return false
    }

    companion object {
        private const val SLOP_FACTOR = 3
        private const val DIRECTION_RATIO = 2
    }
}
