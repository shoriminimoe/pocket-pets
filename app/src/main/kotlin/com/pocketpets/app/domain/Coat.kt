package com.pocketpets.app.domain

/**
 * What a cat looks like, for life. [label] reads as in "a grey tabby kitten".
 * Coats are saved by name. The drawings are in COATS in tools/generate_cat.py.
 */
enum class Coat(
    val label: String,
) {
    Ginger("ginger"),
    GreyTabby("grey tabby"),
    Black("black"),
    Tuxedo("tuxedo"),
    White("white"),
    Calico("calico"),
    Siamese("Siamese"),
}
