package com.enoch02.resources.extensions

/**
 * Compare strings the way God intended, "Item 2" should come before "Item 12"
 *
 * @param other string being compared with [this]
 * @return an int used for comparison in a comparator
 */
fun String.naturalCompare(other: String): Int {
    var i = 0
    var j = 0
    while (i < length && j < other.length) {
        val left = this[i]
        val right = other[j]
        if (left.isAsciiDigit() && right.isAsciiDigit()) {
            val startLeft = i
            val startRight = j
            while (i < length && this[i].isAsciiDigit()) i++
            while (j < other.length && other[j].isAsciiDigit()) j++

            val numberLeft = substring(startLeft, i).trimStart('0')
            val numberRight = other.substring(startRight, j).trimStart('0')
            if (numberLeft.length != numberRight.length) {
                return numberLeft.length - numberRight.length
            }
            val numeric = numberLeft.compareTo(numberRight)
            if (numeric != 0) return numeric

            val leftDigits = i - startLeft
            val rightDigits = j - startRight
            if (leftDigits != rightDigits) return leftDigits - rightDigits
        } else {
            val leftChar = left.lowercaseChar()
            val rightChar = right.lowercaseChar()
            if (leftChar != rightChar) return leftChar.compareTo(rightChar)
            i++
            j++
        }
    }
    return (length - i) - (other.length - j)
}

private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
