package com.notifshare.app

data class NotifModel(
    val id: String = "",
    val packageName: String = "",
    val appName: String = "",
    val title: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val timeFormatted: String = ""
)
