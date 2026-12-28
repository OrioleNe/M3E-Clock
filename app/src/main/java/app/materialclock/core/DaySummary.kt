package app.materialclock.core

import java.time.DayOfWeek

/**
 * Groups the repeat days into runs of consecutive days, in the order the week is shown. A run may
 * wrap past the end of the week (Saturday, Sunday and Monday are one run, whichever day the week
 * starts on). Days that are all on, or all off, come back as one run per the whole week or none.
 */
fun dayRuns(order: List<DayOfWeek>, days: Set<DayOfWeek>): List<List<DayOfWeek>> {
    if (days.isEmpty()) return emptyList()
    val gap = order.indexOfFirst { it !in days }
    // Start just after a day that is off, so no run is cut in two by where the week begins.
    val rotated = if (gap < 0) order else order.drop(gap + 1) + order.take(gap + 1)
    val runs = mutableListOf<MutableList<DayOfWeek>>()
    var previousOn = false
    for (day in rotated) {
        if (day in days) {
            if (previousOn) runs.last().add(day) else runs.add(mutableListOf(day))
            previousOn = true
        } else {
            previousOn = false
        }
    }
    return runs.sortedBy { order.indexOf(it.first()) }
}
