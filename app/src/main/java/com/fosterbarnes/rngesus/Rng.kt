package com.fosterbarnes.rngesus

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** Shared entropy source for outcome draws — OS-seeded and non-deterministic. */
object AppRng {
    val random: Random = SecureRandom().asKotlinRandom()
}
