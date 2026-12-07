package com.coutts.medtracker.widget

fun interface WidgetRefresherContract {
  suspend fun refreshWidgets()
}
