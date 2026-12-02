package io.github.arboeckh.geryon.ui

import io.github.arboeckh.geryon.block.Target
import kotlin.math.pow
import kotlin.math.roundToInt

// The way down, and who is held where. Kept free of Compose so it can be unit tested.

/** The stops on the way down: the wood where it starts, then Dante's nine circles. */
enum class Circle(val numeral: String, val title: String, val line: String) {
    Wood("", "The Dark Wood", "The straight way is lost."),
    Limbo("I", "Limbo", "No torment here, only sighing without hope."),
    Lust("II", "The Lustful", "Blown about for ever by a wind that never rests."),
    Gluttony("III", "The Gluttons", "Sunk in the mire, under a cold and endless rain."),
    Greed("IV", "The Hoarders", "Rolling great weights against one another, to no end."),
    Wrath("V", "The Wrathful", "Tearing at one another in the marsh of Styx."),
    Heresy("VI", "The Heretics", "Shut in open tombs, with the fire inside."),
    Violence("VII", "The Violent", "Sunk in the river of blood."),
    Fraud("VIII", "Malebolge", "Ten ditches of stone, for those who deceive."),
    Treachery("IX", "Cocytus", "The lake of ice. What is held here is never let up."),
}

/**
 * Where each catalogue app is held: the worse it is, the further down. Anything the catalogue
 * gains that isn't placed here goes to [Unplaced].
 */
private val Held = mapOf(
    "linkedin" to Circle.Limbo,
    "snapchat" to Circle.Lust,
    "netflix" to Circle.Gluttony,
    "youtube" to Circle.Gluttony,
    "pinterest" to Circle.Greed,
    "x" to Circle.Wrath,
    "reddit" to Circle.Wrath,
    "threads" to Circle.Heresy,
    "facebook" to Circle.Heresy,
    "twitch" to Circle.Violence,
    "instagram" to Circle.Fraud,
    "tiktok" to Circle.Fraud,
)

/** Deep, so that something new is hard to reach until it has been given a place. */
val Unplaced = Circle.Fraud

fun circleOf(target: Target): Circle = Held[target.id] ?: Unplaced

/** The wheel: turning it clockwise goes down, and everything is measured in degrees of turn. */
object Descent {
    /** How far the wheel is turned to go down one circle. */
    const val TurnPerCircle = 270f

    /** Each circle is this much narrower than the one above it, seen from over the mouth. */
    const val Shrink = 0.62f

    val Bottom = Circle.entries.lastIndex
    val MaxTurn = Bottom * TurnPerCircle

    fun clamp(turn: Float): Float = turn.coerceIn(0f, MaxTurn)

    /** 0 in the wood, 9 on the ice, and everything between while the wheel is turning. */
    fun depth(turn: Float): Float = clamp(turn) / TurnPerCircle

    /** The circle the wheel is nearest, which is where it comes to rest when let go. */
    fun nearest(turn: Float): Circle = Circle.entries[depth(turn).roundToInt()]

    fun restingTurn(turn: Float): Float = nearest(turn).ordinal * TurnPerCircle

    /**
     * How large circle [index] looks from [depth]: 1 when you stand on it, smaller below you,
     * larger (and soon out of sight) once you have passed it.
     */
    fun scale(index: Int, depth: Float): Float = Shrink.pow(index - depth)

    /** Whether what stands on circle [index] can be touched from [depth]. */
    fun withinReach(index: Int, depth: Float): Boolean = index > 0 && kotlin.math.abs(index - depth) < 0.2f
}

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

/** The apps that may stand on the home page: everything that can be opened and isn't held below. */
fun goodPackages(launchable: Collection<String>, held: Set<String>, own: String): List<String> =
    launchable.filter { it != own && it !in held }.distinct()
