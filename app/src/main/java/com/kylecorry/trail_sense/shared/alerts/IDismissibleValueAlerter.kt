package com.kylecorry.trail_sense.shared.alerts

interface IDismissibleValueAlerter<T> : IValueAlerter<T> {

    fun dismiss()
}
