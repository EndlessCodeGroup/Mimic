// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.test

/** Base of a test provider: makes its calls fail on demand, and records its writes. */
internal abstract class TestOperations {
    /** If set, calls wrapped in [checked] throw it. */
    var failure: Throwable? = null
    val writes = mutableListOf<String>()

    protected inline fun <T> checked(block: () -> T): T {
        failure?.let { throw it }
        return block()
    }

    /** Records the write [operation] and returns `true`, as a successful write does. */
    protected fun write(operation: String): Boolean = checked { writes += operation; true }
}
