package com.dtd.slotly

/**
 * So sánh tag bản phát hành ("v1.2.0") với versionName đang cài ("1.1.3").
 * Bỏ tiền tố "v", so từng phần số, thiếu phần nào coi là 0.
 */
fun isNewerVersion(remoteTag: String, current: String): Boolean {
    val remote = versionParts(remoteTag)
    val local = versionParts(current)
    for (i in 0 until maxOf(remote.size, local.size)) {
        val r = remote.getOrElse(i) { 0 }
        val l = local.getOrElse(i) { 0 }
        if (r != l) return r > l
    }
    return false
}

private fun versionParts(v: String): List<Int> =
    v.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
