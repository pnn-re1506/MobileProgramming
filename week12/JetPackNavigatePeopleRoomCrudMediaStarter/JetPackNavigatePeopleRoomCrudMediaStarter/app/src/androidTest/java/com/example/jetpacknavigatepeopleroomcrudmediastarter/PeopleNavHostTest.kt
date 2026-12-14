package com.example.jetpacknavigatepeopleroomcrudmediastarter

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for JetPackNavigatePeopleRoomCrud: the original list/details/navigation
 * requirements, carried over unmodified from JetPackNavigatePeopleRoomAdd, plus new
 * coverage for insert, delete, and update against the real on-device Room database.
 *
 * See the testing lecture's "test-isolation bug" section for why resetDatabase() in
 * @Before exists: once the app can insert/delete/update, test runs are no longer
 * idempotent against the persisted "people.db" file, and the first-run seed guard
 * (dao.count() == 0) never re-fires once the table is non-empty but in the wrong shape.
 */
@RunWith(AndroidJUnit4::class)
class PeopleNavHostTest {

    // This has to be set BEFORE the composeTestRule property below is initialized,
    // not merely before any @Before method runs. createAndroidComposeRule<MainActivity>()
    // builds on ActivityScenarioRule, whose constructor launches MainActivity
    // immediately — not lazily when the rule's Statement wraps the test, which is
    // the ordinary JUnit4 TestRule behavior most other rules follow. Kotlin
    // initializes a class's properties top to bottom, in declaration order, so
    // putting this assignment in a property initializer ABOVE composeTestRule is
    // what guarantees it runs first: by the time ActivityScenarioRule's constructor
    // calls MainActivity.onCreate() -> PeopleDatabase.getInstance(...), databaseName
    // has already been switched away from the production "people.db". A @Before
    // method here would be too late: it was confirmed (via logging) to run only
    // after MainActivity had already opened "people.db" and cached that instance.
    private val useTestDatabase = run { PeopleDatabase.databaseName = "people_test.db" }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    // Runs BEFORE the @get:Rule above launches MainActivity (JUnit4 always runs
    // @Before, then enters the @Rule's wrapped statement) — so by the time
    // MainActivity.onCreate() calls PeopleDatabase.getInstance(...), the "people"
    // table is already back to exactly the four seeded rows, with no fifth person
    // or edited row left over from whichever test ran previously. This is setup, not
    // a UI action, so it goes straight through the dao with runBlocking rather than
    // through a click.
    @Before
    fun resetDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = PeopleDatabase.getInstance(context).personDao()
        runBlocking {
            dao.deleteAll()
            dao.insertAll(
                listOf(
                    Person(name = "Ada", age = 36),
                    Person(name = "Bob", age = 24),
                    Person(name = "Cleo", age = 41),
                    Person(name = "Dan", age = 19)
                )
            )
        }
    }

    // The fix for the flaky race: every write (insert/delete/update) goes through
    // `rememberCoroutineScope().launch { dao.xxx(person) }`, and the suspend DAO call
    // dispatches its SQL onto Room's own internal query executor — a background
    // thread pool that Compose's test-idling clock has no visibility into at all.
    // performClick() returning only proves Compose has no *currently scheduled*
    // recomposition pending; at the instant a write-triggering click returns, the
    // write often hasn't reached the table yet, so there's nothing yet for Compose to
    // see as pending — the gap is below Compose's layer entirely, which is why no
    // amount of waitForIdle() fixes it.
    //
    // The fix: poll the actual UI for the state the write should produce, instead of
    // asserting immediately. waitUntil re-triggers Compose's own synchronization on
    // every poll, so it still only checks once the UI has had a chance to settle —
    // but unlike a single waitForIdle() snapshot, it keeps checking until the
    // condition is true or the timeout elapses, so it isn't fooled by an idle moment
    // that happens to land before the write has reached the table. The timeout
    // (5 seconds, far longer than any real write should take) exists purely so a
    // genuinely broken write fails with a clear, fast, readable error instead of
    // hanging the test indefinitely.
    private fun ComposeTestRule.waitUntilDisplayed(text: String, timeoutMillis: Long = 5_000) {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun ComposeTestRule.waitUntilGone(text: String, timeoutMillis: Long = 5_000) {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    // --- Requirement 1: show the list of people ---

    @Test
    fun peopleListScreen_showsAllFourPeople() {
        composeTestRule.onNodeWithText("Ada (36)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob (24)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
    }

    // --- Requirement 2: show the details of every person ---
    // One test per person, so a failure for one person doesn't hide a failure for another.

    @Test
    fun tappingAda_showsAdasDetails() {
        composeTestRule.onNodeWithText("Ada (36)").performClick()

        composeTestRule.onNodeWithText("Name: Ada").assertIsDisplayed()
        composeTestRule.onNodeWithText("Age: 36").assertIsDisplayed()
    }

    @Test
    fun tappingBob_showsBobsDetails() {
        composeTestRule.onNodeWithText("Bob (24)").performClick()

        composeTestRule.onNodeWithText("Name: Bob").assertIsDisplayed()
        composeTestRule.onNodeWithText("Age: 24").assertIsDisplayed()
    }

    @Test
    fun tappingCleo_showsCleosDetails() {
        composeTestRule.onNodeWithText("Cleo (41)").performClick()

        composeTestRule.onNodeWithText("Name: Cleo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Age: 41").assertIsDisplayed()
    }

    @Test
    fun tappingDan_showsDansDetails() {
        composeTestRule.onNodeWithText("Dan (19)").performClick()

        composeTestRule.onNodeWithText("Name: Dan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Age: 19").assertIsDisplayed()
    }

    // --- Supporting behavior: both ways of going back return to the list ---

    @Test
    fun backButton_returnsToPeopleList() {
        composeTestRule.onNodeWithText("Cleo (41)").performClick()
        composeTestRule.onNodeWithText("Name: Cleo").assertIsDisplayed()

        composeTestRule.onNodeWithText("Back").performClick()

        composeTestRule.onNodeWithText("Ada (36)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob (24)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
    }

    @Test
    fun systemBackGesture_returnsToPeopleList() {
        composeTestRule.onNodeWithText("Bob (24)").performClick()
        composeTestRule.onNodeWithText("Name: Bob").assertIsDisplayed()

        pressBack()

        composeTestRule.onNodeWithText("Ada (36)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob (24)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
    }

    @Test
    fun canVisitEveryPersonsDetailsInOneSession() {
        for (expected in listOf(
            "Ada (36)" to ("Name: Ada" to "Age: 36"),
            "Bob (24)" to ("Name: Bob" to "Age: 24"),
            "Cleo (41)" to ("Name: Cleo" to "Age: 41"),
            "Dan (19)" to ("Name: Dan" to "Age: 19")
        )) {
            val (listEntry, details) = expected
            val (nameText, ageText) = details

            composeTestRule.onNodeWithText(listEntry).performClick()
            composeTestRule.onNodeWithText(nameText).assertIsDisplayed()
            composeTestRule.onNodeWithText(ageText).assertIsDisplayed()

            composeTestRule.onNodeWithText("Back").performClick()
        }
    }

    // --- Requirement 3: adding a person (carried over from JetPackNavigatePeopleRoomAdd) ---

    @Test
    fun addingAPerson_appearsInTheListImmediately() {
        composeTestRule.onNodeWithText("Name").performTextInput("Eve")
        composeTestRule.onNodeWithText("Age").performTextInput("30")
        composeTestRule.onNodeWithText("Add").performClick()
        composeTestRule.waitUntilDisplayed("Eve (30)")

        composeTestRule.onNodeWithText("Eve (30)").assertIsDisplayed()

        // The four original people are all still there too.
        composeTestRule.onNodeWithText("Ada (36)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob (24)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
    }

    // --- Requirement 4: deleting a person ---

    @Test
    fun deletingAPerson_removesOnlyThatPersonFromTheList() {
        composeTestRule.onNodeWithContentDescription("Delete Bob").performClick()
        composeTestRule.waitUntilGone("Bob (24)")

        composeTestRule.onNodeWithText("Bob (24)").assertDoesNotExist()

        // Everyone else is still there, unaffected by Bob's removal.
        composeTestRule.onNodeWithText("Ada (36)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
    }

    // --- Requirement 5: updating a person ---

    @Test
    fun updatingAPerson_isReflectedOnDetailsScreenImmediately() {
        composeTestRule.onNodeWithText("Cleo (41)").performClick()
        composeTestRule.onNodeWithText("Name: Cleo").assertIsDisplayed()

        composeTestRule.onNodeWithText("Name").performTextClearance()
        composeTestRule.onNodeWithText("Name").performTextInput("Cleopatra")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntilDisplayed("Name: Cleopatra")

        composeTestRule.onNodeWithText("Name: Cleopatra").assertIsDisplayed()
        composeTestRule.onNodeWithText("Age: 41").assertIsDisplayed()
    }

    @Test
    fun updatingAPerson_isReflectedBackOnTheListScreenAfterNavigatingBack() {
        composeTestRule.onNodeWithText("Dan (19)").performClick()
        composeTestRule.onNodeWithText("Name: Dan").assertIsDisplayed()

        composeTestRule.onNodeWithText("Age").performTextClearance()
        composeTestRule.onNodeWithText("Age").performTextInput("20")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntilDisplayed("Age: 20")
        composeTestRule.onNodeWithText("Age: 20").assertIsDisplayed()

        composeTestRule.onNodeWithText("Back").performClick()

        composeTestRule.waitUntilDisplayed("Dan (20)")
        composeTestRule.onNodeWithText("Dan (20)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertDoesNotExist()
    }

    // --- Integration: add, edit, delete, and navigate, all in one session ---

    @Test
    fun fullCrudRoundTrip_endsWithExactlyTheExpectedPeople() {
        // Add a fifth person.
        composeTestRule.onNodeWithText("Name").performTextInput("Eve")
        composeTestRule.onNodeWithText("Age").performTextInput("30")
        composeTestRule.onNodeWithText("Add").performClick()
        composeTestRule.waitUntilDisplayed("Eve (30)")
        composeTestRule.onNodeWithText("Eve (30)").assertIsDisplayed()

        // Edit the newly added person.
        composeTestRule.onNodeWithText("Eve (30)").performClick()
        composeTestRule.onNodeWithText("Name: Eve").assertIsDisplayed()

        composeTestRule.onNodeWithText("Age").performTextClearance()
        composeTestRule.onNodeWithText("Age").performTextInput("31")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntilDisplayed("Age: 31")
        composeTestRule.onNodeWithText("Age: 31").assertIsDisplayed()

        composeTestRule.onNodeWithText("Back").performClick()
        composeTestRule.waitUntilDisplayed("Eve (31)")
        composeTestRule.onNodeWithText("Eve (31)").assertIsDisplayed()

        // Delete one of the original four.
        composeTestRule.onNodeWithContentDescription("Delete Ada").performClick()
        composeTestRule.waitUntilGone("Ada (36)")
        composeTestRule.onNodeWithText("Ada (36)").assertDoesNotExist()

        // Final state: Bob, Cleo, Dan, and the edited Eve — nothing else.
        composeTestRule.onNodeWithText("Bob (24)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cleo (41)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dan (19)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Eve (31)").assertIsDisplayed()
    }
}
