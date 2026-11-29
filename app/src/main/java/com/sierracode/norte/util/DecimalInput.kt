package com.sierracode.norte.util

fun sanitizeDecimalInput(input: String, maxFractionDigits: Int? = null): String {
    val separatorIndex = input.indexOfFirst { it == '.' || it == ',' }
    if (separatorIndex < 0) return input.filter(Char::isDigit)

    val separator = input[separatorIndex]
    val integer = input.take(separatorIndex).filter(Char::isDigit)
    val fraction = input.drop(separatorIndex + 1)
        .filter(Char::isDigit)
        .let { digits -> maxFractionDigits?.let(digits::take) ?: digits }
    return "$integer$separator$fraction"
}
