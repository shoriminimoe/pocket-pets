package com.pocketpets.app.domain

/** What a pet can be called, at adoption and later. */
object PetName {
    private const val MAX_LENGTH = 20

    /** Spaces around a name don't count. They are dropped when it is saved. */
    fun isValid(name: String): Boolean = name.trim().length in 1..MAX_LENGTH
}
