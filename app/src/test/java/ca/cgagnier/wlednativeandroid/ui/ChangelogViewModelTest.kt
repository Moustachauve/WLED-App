package ca.cgagnier.wlednativeandroid.ui

import ca.cgagnier.wlednativeandroid.BuildConfig
import ca.cgagnier.wlednativeandroid.domain.ChangelogProvider
import ca.cgagnier.wlednativeandroid.domain.VersionChangelog
import ca.cgagnier.wlednativeandroid.repository.UserPreferencesRepository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@OptIn(ExperimentalCoroutinesApi::class)
class ChangelogViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val preferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val changelogProvider: ChangelogProvider = mockk()
    private val currentVersion = BuildConfig.VERSION_NAME

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(entries: List<VersionChangelog>, lastSeen: String = "0.0.1"): ChangelogViewModel {
        every { preferencesRepository.lastChangelogVersionSeen } returns flowOf(lastSeen)
        every { changelogProvider.getChangelog(lastSeen, currentVersion) } returns entries
        return ChangelogViewModel(preferencesRepository, changelogProvider)
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2])
    fun `minor-only updates are suppressed and advance last seen version`(count: Int) = runTest(testDispatcher) {
        val entries = (count downTo 1).map { VersionChangelog("8.0.$it", "Fix $it", isMinor = true) }
        val viewModel = createViewModel(entries)
        advanceUntilIdle()

        assertTrue(viewModel.changelogs.value.isEmpty())
        coVerify { preferencesRepository.updateLastChangelogVersionSeen(currentVersion) }
    }

    @Test
    fun `mixed minor and non-minor updates show all entries`() = runTest(testDispatcher) {
        val entries = listOf(
            VersionChangelog("8.1.1", "Hotfix", isMinor = true),
            VersionChangelog("8.1.0", "Feature", isMinor = false),
        )
        val viewModel = createViewModel(entries)
        advanceUntilIdle()

        assertEquals(entries, viewModel.changelogs.value)
        coVerify(exactly = 0) { preferencesRepository.updateLastChangelogVersionSeen(any()) }
    }

    @Test
    fun `showAllChangelogs displays minor updates`() = runTest(testDispatcher) {
        val entries = listOf(VersionChangelog("8.0.1", "Fix", isMinor = true))
        every { changelogProvider.getChangelog("0.0.0", currentVersion) } returns entries
        val viewModel = createViewModel(emptyList(), lastSeen = currentVersion)

        viewModel.showAllChangelogs()
        advanceUntilIdle()

        assertEquals(entries, viewModel.changelogs.value)
    }
}
