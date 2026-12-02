package io.github.hadiazraq.acronome

import java.text.Normalizer

private val marks = Regex("\\p{Mn}+")

internal actual fun foldDiacritics(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFKD).lowercase().replace(marks, "")
