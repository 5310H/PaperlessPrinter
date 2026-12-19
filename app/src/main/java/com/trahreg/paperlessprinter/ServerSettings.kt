package com.trahreg.paperlessprinter

data class ServerSettings(
    val serverUrl: String,
    val apiToken: String,
    val defaultTags: List<String>,
    val correspondent: String,
    val documentType: String,
    val createdDate: String,
)
