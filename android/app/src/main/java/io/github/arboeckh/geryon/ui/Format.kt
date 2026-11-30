package io.github.arboeckh.geryon.ui

import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Policy
import io.github.arboeckh.geryon.block.Subject
import io.github.arboeckh.geryon.block.Target

// Pure display helpers. Kept free of Compose so they can be unit tested.

/** "4:05" under an hour, "1h 05m" above. Never negative. */
fun formatRemaining(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%dh %02dm".format(h, m) else "%d:%02d".format(m, sec)
}

fun formatMinutes(minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60} h"
    else if (minutes > 60) "${minutes / 60} h ${minutes % 60} min"
    else "$minutes min"

/**
 * What the policy currently says about a whole target. Asks about its apps if it has any
 * (domains are often shared between targets), otherwise its domains. Any "blocked" wins.
 */
fun targetDecision(policy: Policy, target: Target, now: Long): Decision {
    val subjects: List<Subject> =
        if (target.packages.isNotEmpty()) target.packages.map { Subject.App(it) }
        else target.domains.map { Subject.Domain(it) }
    val decisions = subjects.map { policy.decide(it, now) }
    return decisions.firstOrNull { it.blocked }
        ?: decisions.firstOrNull { it.layer == Layer.Grant }
        ?: decisions.firstOrNull()
        ?: Decision.Allowed
}
