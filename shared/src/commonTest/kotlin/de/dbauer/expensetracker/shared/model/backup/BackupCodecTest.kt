package de.dbauer.expensetracker.shared.model.backup

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class BackupCodecTest {
    private val content = BackupSamples.V1_CONTENT

    @Test
    fun priceChangesSurviveARoundTrip() =
        runTest {
            val withChanges =
                content.copy(
                    expenses =
                        content.expenses.map {
                            it.copy(
                                priceChanges =
                                    listOf(
                                        BackupPriceChange(Instant.parse("2026-02-01T00:00:00Z"), 12.5f),
                                    ),
                            )
                        },
                )
            assertEquals(
                DecodedBackup.Content(withChanges),
                BackupCodec.decode(BackupCodec.encode(withChanges, null), null),
            )
        }

    @Test
    fun filesOfTheFirstVersionHaveNoPriceChanges() =
        runTest(timeout = 2.minutes) {
            val decoded = BackupCodec.decode(BackupSamples.V1_ENCRYPTED, BackupSamples.PASSWORD)
            val expenses = (decoded as DecodedBackup.Content).content.expenses
            assertTrue(expenses.isNotEmpty() && expenses.all { it.priceChanges.isEmpty() })
        }

    @Test
    fun brokenPriceChangesAreRejected() {
        val day = Instant.parse("2026-02-01T00:00:00Z")

        fun isValid(vararg changes: BackupPriceChange) =
            content
                .copy(expenses = content.expenses.take(1).map { it.copy(priceChanges = changes.toList()) })
                .isValid()

        assertTrue(
            isValid(BackupPriceChange(day, 1f), BackupPriceChange(Instant.parse("2026-02-02T00:00:00Z"), 1f)),
        )
        assertFalse(isValid(BackupPriceChange(day, Float.NaN)))
        assertFalse(isValid(BackupPriceChange(Instant.DISTANT_FUTURE, 1f)))
        assertFalse(
            isValid(BackupPriceChange(day, 1f), BackupPriceChange(Instant.parse("2026-02-01T10:00:00Z"), 2f)),
        )
    }

    @Test
    fun readsPlainVersion1File() =
        runTest {
            assertEquals(DecodedBackup.Content(content), BackupCodec.decode(BackupSamples.V1_PLAIN, null))
        }

    @Test
    fun readsEncryptedVersion1File() =
        runTest(timeout = 2.minutes) {
            assertEquals(
                DecodedBackup.Content(content),
                BackupCodec.decode(BackupSamples.V1_ENCRYPTED, BackupSamples.PASSWORD),
            )
        }

    @Test
    fun plainRoundTripKeepsEverything() =
        runTest {
            val text = BackupCodec.encode(content, password = null)
            assertEquals(DecodedBackup.Content(content), BackupCodec.decode(text, null))
            // A saved password must not get in the way of unencrypted files.
            assertEquals(DecodedBackup.Content(content), BackupCodec.decode(text, "password"))
        }

    @Test
    fun encryptedRoundTripKeepsEverythingAndHidesContent() =
        runTest(timeout = 2.minutes) {
            val text = BackupCodec.encode(content, "secret")
            // With quotes, because random Base64 text can contain the name itself.
            assertFalse("\"Gym\"" in text)
            assertNotEquals(text, BackupCodec.encode(content, "secret"))
            assertEquals(DecodedBackup.Content(content), BackupCodec.decode(text, "secret"))
            assertEquals(DecodedBackup.PasswordRequired, BackupCodec.decode(text, null))
            assertEquals(DecodedBackup.WrongPassword, BackupCodec.decode(text, "Secret"))
        }

    @Test
    fun modifiedEncryptedFileIsRejected() =
        runTest(timeout = 2.minutes) {
            val encrypted = BackupSamples.V1_ENCRYPTED
            val changedHeader = encrypted.replace("600000", "600001")
            assertEquals(DecodedBackup.WrongPassword, BackupCodec.decode(changedHeader, BackupSamples.PASSWORD))
            val absurdIterations = encrypted.replace("600000", "2000000000")
            assertEquals(DecodedBackup.Invalid, BackupCodec.decode(absurdIterations, BackupSamples.PASSWORD))
        }

    @Test
    fun newerFormatIsReportedAsTooNew() =
        runTest {
            val newer =
                """{"format":"recurring-expense-tracker-backup","formatVersion":3,"content":[],"encryption":"new"}"""
            assertEquals(DecodedBackup.TooNew, BackupCodec.decode(newer, null))
            val otherCipher = BackupSamples.V1_ENCRYPTED.replace("AES-256-GCM", "FUTURE-CIPHER")
            assertEquals(DecodedBackup.TooNew, BackupCodec.decode(otherCipher, BackupSamples.PASSWORD))
        }

    @Test
    fun otherFilesAreInvalid() =
        runTest {
            listOf(
                "",
                "hello",
                "[]",
                "{}",
                "null",
                """{"format":"something-else","formatVersion":1,"content":{}}""",
                """{"format":"recurring-expense-tracker-backup","formatVersion":0,"content":{}}""",
                """{"format":"recurring-expense-tracker-backup","formatVersion":1}""",
                """{"format":"recurring-expense-tracker-backup","formatVersion":1,"content":"text"}""",
                """{"format":"recurring-expense-tracker-backup","formatVersion":1,"content":{}}""",
                BackupSamples.V1_PLAIN.dropLast(40),
                BackupSamples.V1_PLAIN.replace("950.5", "\"a lot\""),
            ).forEach { assertEquals(DecodedBackup.Invalid, BackupCodec.decode(it, null), it) }
        }

    @Test
    fun unknownFieldsAreIgnoredAndMissingOnesUseDefaults() =
        runTest {
            val text =
                """
                {
                  "format": "recurring-expense-tracker-backup",
                  "formatVersion": 1,
                  "addedLater": true,
                  "content": {
                    "addedLater": {},
                    "expenses": [
                      {
                        "uuid": "1", "name": "Rent", "price": 5, "currency": "EUR",
                        "recurrence": "yearly", "addedLater": [1]
                      }
                    ]
                  }
                }
                """.trimIndent()
            val decoded = assertIs<DecodedBackup.Content>(BackupCodec.decode(text, null)).content
            assertEquals(
                BackupContent(
                    expenses =
                        listOf(
                            BackupExpense(
                                uuid = "1",
                                name = "Rent",
                                price = 5f,
                                currency = "EUR",
                                recurrence = "yearly",
                            ),
                        ),
                ),
                decoded,
            )
            assertTrue(decoded.isValid())
        }

    @Test
    fun contentThatWouldBreakTheAppIsNotValid() {
        assertTrue(content.isValid())
        val expense = content.expenses.first()

        fun isValid(changed: BackupExpense) = content.copy(expenses = listOf(changed)).isValid()

        assertFalse(isValid(expense.copy(recurrence = "hourly")))
        assertFalse(isValid(expense.copy(every = 0)))
        assertFalse(isValid(expense.copy(price = Float.NaN)))
        assertFalse(isValid(expense.copy(uuid = " ")))
        listOf("-100000000-01-01T00:00:00Z", "+300000-01-01T00:00:00Z").map(Instant::parse).forEach { date ->
            assertFalse(isValid(expense.copy(firstPayment = date)))
            assertFalse(isValid(expense.copy(endDate = date)))
            assertFalse(isValid(expense.copy(archivedDate = date)))
            assertFalse(isValid(expense.copy(payments = listOf(date))))
        }
        assertTrue(isValid(expense.copy(firstPayment = Instant.parse("1900-01-01T00:00:00Z"))))
        assertTrue(isValid(expense.copy(endDate = Instant.parse("2100-12-31T00:00:00Z"))))
        assertFalse(isValid(expense.copy(reminders = listOf(BackupReminder(daysBefore = -1)))))
        assertFalse(content.copy(expenses = listOf(expense, expense)).isValid())
        assertFalse(content.copy(tags = content.tags + content.tags).isValid())
    }
}

private val BackupSamples.V1_CONTENT: BackupContent
    get() =
        BackupContent(
            createdAt = Instant.parse("2026-12-20T10:00:00Z"),
            appVersion = "0.22.0",
            expenses =
                listOf(
                    BackupExpense(
                        uuid = "1".repeat(32),
                        modifiedAt = Instant.parse("2026-12-01T08:30:00Z"),
                        name = "Miete 🏠",
                        description = "Wohnung",
                        price = 950.5f,
                        currency = "EUR",
                        every = 1,
                        recurrence = "monthly",
                        firstPayment = Instant.parse("2024-01-01T00:00:00Z"),
                        notify = true,
                        requireManualConfirmation = true,
                        tagUuids = listOf("a".repeat(32)),
                        reminders =
                            listOf(
                                BackupReminder(3, Instant.parse("2026-12-01T00:00:00Z")),
                                BackupReminder(7),
                            ),
                        payments =
                            listOf(
                                Instant.parse("2026-11-01T00:00:00Z"),
                                Instant.parse("2026-12-01T00:00:00Z"),
                            ),
                    ),
                    BackupExpense(
                        uuid = "2".repeat(32),
                        modifiedAt = Instant.parse("2026-12-02T08:30:00Z"),
                        name = "Gym",
                        price = 9.99f,
                        currency = "USD",
                        every = 2,
                        recurrence = "weekly",
                        endDate = Instant.parse("2026-06-01T00:00:00Z"),
                        archivedDate = Instant.parse("2026-06-02T00:00:00Z"),
                        notify = false,
                    ),
                ),
            tags =
                listOf(
                    BackupTag(
                        uuid = "a".repeat(32),
                        modifiedAt = Instant.parse("2026-12-01T08:00:00Z"),
                        title = "Wohnen",
                        color = 2157510656,
                    ),
                ),
            settings =
                BackupSettings(
                    themeMode = "amoled",
                    defaultTab = "upcoming",
                    gridMode = true,
                    defaultCurrency = "EUR",
                    showConvertedCurrency = false,
                    upcomingHorizonMonths = 12,
                    notificationsEnabled = true,
                    notificationTimeMinutes = 615,
                    notificationDaysAdvance = 5,
                    widgetBackgroundTransparent = true,
                ),
        )
