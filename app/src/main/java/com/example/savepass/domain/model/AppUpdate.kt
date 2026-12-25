package com.example.savepass.domain.model

/** An update available on GitHub Releases. */
data class AppUpdate(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val downloadUrl: String,
    val apkFileName: String,
    val sizeBytes: Long,
)
