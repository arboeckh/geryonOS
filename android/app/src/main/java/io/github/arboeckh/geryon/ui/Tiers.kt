package io.github.arboeckh.geryon.ui

// Which apps stand where. Kept free of Compose and Android so it can be unit tested.
//
// Below the light there are three tiers. The first is what a phone is for, and is simply there.
// The second is everything else that can be opened, and waits behind the sign of the cross. The third
// is what the catalogue holds: it appears in neither, and only an unlock tag opens the way down to it.

/** The messengers that start in the first tier, when they are installed. */
val Messengers = setOf(
    "com.whatsapp",
    "com.whatsapp.w4b",
    "org.thoughtcrime.securesms",
    "im.molly.app",
    "org.telegram.messenger",
    "com.google.android.apps.messaging",
    "com.facebook.orca",
)

/** Every app that may stand in the first two tiers: all that can be opened and isn't held. */
fun goodPackages(launchable: Collection<String>, held: Set<String>, own: String): List<String> =
    launchable.filter { it != own && it !in held }.distinct()

/**
 * The first tier until the user moves something: the phone's [basics], or what they had [kept] on
 * the old home page, with the [messengers] they have; never the [errands] (mail, browsers, stores),
 * which belong a tier further down.
 */
fun startingFirstTier(
    kept: Set<String>?,
    basics: Set<String>,
    messengers: Set<String>,
    errands: Set<String>,
): Set<String> = LinkedHashSet<String>().apply {
    addAll(kept ?: basics)
    addAll(messengers)
    removeAll(errands)
}

/** [items] split into the first tier and the second, each in the order given. */
fun <T> splitTiers(items: List<T>, first: Set<String>, pkg: (T) -> String): Pair<List<T>, List<T>> =
    items.partition { pkg(it) in first }

/**
 * Those of [items] whose name answers to [query], best first: names that begin with it, then
 * names with a word that begins with it, then names that merely contain it. Case is ignored.
 */
fun <T> searchByName(items: List<T>, query: String, name: (T) -> String): List<T> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return items
    fun rank(item: T): Int {
        val n = name(item).lowercase()
        return when {
            n.startsWith(q) -> 0
            n.split(' ', '-', '.', '_').any { it.startsWith(q) } -> 1
            q in n -> 2
            else -> 3
        }
    }
    return items.map { it to rank(it) }.filter { it.second < 3 }.sortedBy { it.second }.map { it.first }
}
