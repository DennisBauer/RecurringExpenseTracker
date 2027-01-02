package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PaymentTimeStringTest {
    private val originalLocale = Locale.getDefault()

    @BeforeTest
    fun useEnglish() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(originalLocale)

    @Test
    fun `past payments use the singular for one day`() =
        assertTexts(requiresConfirmation = false, -1 to "yesterday", -2 to "2 days ago")

    @Test
    fun `overdue payments use the singular for one day`() =
        assertTexts(requiresConfirmation = true, -1 to "1 day overdue", -2 to "2 days overdue")

    private fun assertTexts(
        requiresConfirmation: Boolean,
        vararg expected: Pair<Int, String>,
    ) = runComposeUiTest {
        setContent {
            Column {
                expected.forEach { (days, _) ->
                    Text(
                        text =
                            paymentTimeString(
                                remainingDays = days,
                                requiresConfirmation = requiresConfirmation,
                                isPaid = false,
                            ),
                    )
                }
            }
        }
        expected.forEach { (_, text) -> onNodeWithText(text).assertIsDisplayed() }
    }
}
