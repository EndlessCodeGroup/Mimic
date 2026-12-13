// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.internal

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test

internal class UpdateCheckTest {

    @ParameterizedTest
    @CsvSource(
        nullValues = ["null"],
        value = [
            "1.20.4, null",
            "1.20.6, 0.11.0",
            "26.3,   0.11.0",
            "26.4,   0.11.0",
        ],
    )
    fun `when parse versions response - should return the latest release running on the server`(
        minecraftVersion: String,
        version: String?,
    ) {
        val response = javaClass.getResource("/hangar-versions.json")!!.readText()

        parseLatestRelease(response, minecraftVersion)?.version shouldBe version
    }

    @Test
    fun `when the latest release requires a newer Minecraft - should return the previous one`() {
        val response = versionsResponse(
            release("0.13.0", minecraftVersions = listOf("26.1", "26.2")),
            release("0.12.0", minecraftVersions = listOf("1.20.6", "26.2")),
        )

        parseLatestRelease(response, "1.21.5")?.version shouldBe "0.12.0"
    }

    @Test
    fun `when parse versions in any order - should return the numerically highest stable one`() {
        val response = versionsResponse(
            release("0.9.0", description = "Old."),
            release("0.13.0-beta", description = "Unstable."),
            release("0.12.0", description = "Latest."),
        )

        parseLatestRelease(response, "1.21.5") shouldBe Release("0.12.0", summary = "Latest.")
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        nullValues = ["null"],
        value = [
            """Fixes mana names.\n\n### Fixes\n\n- A fix             | Fixes mana names.""",
            """\nFixes mana\nnames.\n\nAdds Folia.\n- A fix          | Fixes mana\nnames.\nAdds Folia.""",
            """### Fixes\n\nFixed mana names.                        | null""",
            """- Fixed mana names.                                   | null""",
            """**Fixes** mana names.\n* A fix                        | **Fixes** mana names.""",
            """Fixes mana names.\n\n  - A fix                        | Fixes mana names.""",
        ],
    )
    fun `when parse release notes - should take the preamble as summary`(releaseNotes: String, summary: String?) {
        val response = versionsResponse(release("0.12.0", description = releaseNotes))

        parseLatestRelease(response, "1.21.5")?.summary shouldBe summary?.replace("""\n""", "\n")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"result": []}""",
            """{"result": [{"name": "0.13.0-SNAPSHOT", "platformDependencies": {"PAPER": ["1.20.6"]}}]}""",
        ],
    )
    fun `when parse a response without stable versions - should return null`(response: String) {
        parseLatestRelease(response, "1.21.5").shouldBeNull()
    }

    @ParameterizedTest
    @CsvSource(
        "0.12.1, 0.12.0,  true",
        "0.13.0, 0.12.1,  true",
        "0.100.0, 0.99.0, true",
        "0.12.0, 0.12.0,  false",
        "0.12,   0.12.0,  false",
        "0.11.0, 0.12.0,  false",
    )
    fun `when compare with the installed version - should tell if it is newer`(
        version: String,
        installedVersion: String,
        expected: Boolean,
    ) {
        isNewerVersion(version, installedVersion) shouldBe expected
    }

    private fun versionsResponse(vararg releases: String): String = """{"result": [${releases.joinToString()}]}"""

    /** The [description] is put into the JSON as is, so it may contain escapes. */
    private fun release(
        name: String,
        description: String = "",
        minecraftVersions: List<String> = listOf("1.20.6"),
    ): String {
        val versions = minecraftVersions.joinToString { "\"$it\"" }
        return """{"name": "$name", "description": "$description", "platformDependencies": {"PAPER": [$versions]}}"""
    }
}
