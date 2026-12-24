package com.example.data

/** Compares names so that "ep(2)" comes before "ep(10)". Ignores letter case. */
fun compareNatural(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        if (a[i] in '0'..'9' && b[j] in '0'..'9') {
            var endA = i
            while (endA < a.length && a[endA] in '0'..'9') endA++
            var endB = j
            while (endB < b.length && b[endB] in '0'..'9') endB++
            val numberA = a.substring(i, endA).trimStart('0')
            val numberB = b.substring(j, endB).trimStart('0')
            if (numberA.length != numberB.length) return numberA.length - numberB.length
            val byValue = numberA.compareTo(numberB)
            if (byValue != 0) return byValue
            i = endA
            j = endB
        } else {
            val byChar = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
            if (byChar != 0) return byChar
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}
