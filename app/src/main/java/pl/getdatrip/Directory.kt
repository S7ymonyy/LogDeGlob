package pl.getdatrip

// Matches searchKey in firestore.rules, including Polish letters.
internal fun directoryKey(name: String): String = buildString {
    for (c in name) append(when (c) {
        in 'A'..'Z' -> c.lowercaseChar()
        in "ąáàâäãåĄÁÀÂÄÃÅ" -> 'a'
        in "ćçčĆÇČ" -> 'c'
        in "ęéèêëĘÉÈÊË" -> 'e'
        in "íìîïÍÌÎÏ" -> 'i'
        in "łŁ" -> 'l'
        in "ńñŃÑ" -> 'n'
        in "óòôöõøÓÒÔÖÕØ" -> 'o'
        in "śšŚŠ" -> 's'
        in "úùûüÚÙÛÜ" -> 'u'
        in "ýÿÝŸ" -> 'y'
        in "źżžŹŻŽ" -> 'z'
        else -> c
    })
}
