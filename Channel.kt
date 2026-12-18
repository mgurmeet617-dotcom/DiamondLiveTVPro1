package com.diamond.livetv

data class Channel(
    val name: String,
    val url: String,
    val group: String = "Other",
    val logo: String? = null,
    val source: String = "Other"
)
