package com.github.keeganwitt.applist

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class AppListViewModelTest {
    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: AppRepository
    private lateinit var dispatcherProvider: DispatcherProvider
    private lateinit var summaryCalculator: SummaryCalculator
    private lateinit var viewModel: AppListViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = mockk(relaxed = true)
        summaryCalculator = mockk(relaxed = true)
        dispatcherProvider =
            object : DispatcherProvider {
                override val io = testDispatcher
                override val main = testDispatcher
                override val default = testDispatcher
            }
        viewModel = AppListViewModel(repository, dispatcherProvider, summaryCalculator, { it.toString() }, "Unknown", "⚠ Failed to load")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given initial state, when init called, then loading state is true and apps are loaded`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.test.app1", "Test App 1"),
                    createTestApp("com.test.app2", "Test App 2"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(AppInfoField.VERSION, state.selectedField)
            assertEquals(2, state.items.size)
            assertFalse(state.isLoading)
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = false,
                    showArchivedApps = false,
                    descending = false,
                    reload = false,
                )
            }
        }

    @Test
    fun `given apps loaded, when updateSelectedField called, then apps are reloaded with new field`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1"))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.updateSelectedField(AppInfoField.TARGET_SDK)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(AppInfoField.TARGET_SDK, state.selectedField)
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.TARGET_SDK,
                    systemAppsOnly = false,
                    showArchivedApps = false,
                    descending = false,
                    reload = false,
                )
            }
        }

    @Test
    fun `given apps loaded, when toggleDescending called, then descending state is toggled`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1"))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.descending)

            viewModel.toggleDescending()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.descending)
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = false,
                    showArchivedApps = false,
                    descending = true,
                    reload = false,
                )
            }
        }

    @Test
    fun `given apps loaded, when setSystemAppsOnly called with true, then system apps are shown`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.test.app1", "Test App 1"),
                    createTestApp("com.android.system", "System App"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setSystemAppsOnly(true)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.systemAppsOnly)
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = true,
                    showArchivedApps = false,
                    descending = false,
                    reload = true,
                )
            }
        }

    @Test
    fun `given apps loaded, when setQuery called with search text, then items are filtered`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.myapp.one", "Test App 1"),
                    createTestApp("com.other.two", "Another App"),
                    createTestApp("com.example.three", "Example Test"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.items.size)

            viewModel.setQuery("test")

            val state = viewModel.uiState.value
            assertEquals("test", state.query)
            assertEquals(2, state.items.size)
            assertTrue(state.items.any { it.appName.contains("Test", ignoreCase = true) })
        }

    @Test
    fun `when toggleDescending called, then descending is toggled`() =
        runTest {
            viewModel.setDescending(true)
            assertTrue(viewModel.uiState.value.descending)

            viewModel.toggleDescending()
            assertFalse(viewModel.uiState.value.descending)

            viewModel.toggleDescending()
            assertTrue(viewModel.uiState.value.descending)
        }

    @Test
    fun `given apps loaded, when setQuery called with empty string, then all items are shown`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.myapp.one", "Test App 1"),
                    createTestApp("com.other.two", "Another App"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.items.size)

            viewModel.setQuery("test")
            assertEquals(1, viewModel.uiState.value.items.size)

            viewModel.setQuery("")

            assertEquals(2, viewModel.uiState.value.items.size)
        }

    @Test
    fun `given apps loaded, when refresh called, then apps are reloaded with reload flag true`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1"))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.refresh()
            advanceUntilIdle()

            coVerify(exactly = 2) {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = false,
                    showArchivedApps = false,
                    descending = false,
                    reload = any(),
                )
            }
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = false,
                    showArchivedApps = false,
                    descending = false,
                    reload = true,
                )
            }
        }

    @Test
    fun `given no apps, when init called, then empty list is emitted`() =
        runTest {
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(emptyList())

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.items.isEmpty())
            assertFalse(state.isLoading)
        }

    @Test
    fun `given apps with different fields, when mapToItem called, then correct info text is generated`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App", versionName = "1.2.3")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("1.2.3", state.items[0].infoText)
        }

    @Test
    fun `given store URL field, when mapToItem called, then info URL is set`() =
        runTest {
            val storeUrl = "https://play.google.com/store/apps/details?id=com.test.app"
            val app = createTestApp("com.test.app", "Test App").copy(storeUrl = storeUrl)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.STORE_URL,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals(storeUrl, item.infoText)
            assertEquals(storeUrl, item.infoUrl)
        }

    @Test
    fun `given store name and URL, when package manager field is selected, then store name links to URL`() =
        runTest {
            val storeUrl = "https://play.google.com/store/apps/details?id=com.test.app"
            val app = createTestApp("com.test.app", "Test App").copy(installerName = "Google Play", storeUrl = storeUrl)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.PACKAGE_MANAGER,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("Google Play", item.infoText)
            assertEquals(storeUrl, item.infoUrl)
        }

    @Test
    fun `given store name without URL, when package manager field is selected, then store name is not linked`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(installerName = "Google Play", storeUrl = null)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.PACKAGE_MANAGER,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("Google Play", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given blank store URL, when package manager field is selected, then store name is not linked`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(storeUrl = "")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.PACKAGE_MANAGER,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("Google Play", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given store URL without installer name, when package manager field is selected, then no link is exposed`() =
        runTest {
            val storeUrl = "https://play.google.com/store/apps/details?id=com.test.app"
            for (installerName in listOf(null, "", " ")) {
                val app = createTestApp("com.test.app", "Test App").copy(installerName = installerName, storeUrl = storeUrl)
                coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

                viewModel.init(
                    AppInfoField.PACKAGE_MANAGER,
                    initialSystemAppsOnly = false,
                    initialShowArchived = false,
                    initialDescending = false,
                )
                advanceUntilIdle()

                val item = viewModel.uiState.value.items[0]
                assertEquals(null, item.infoUrl)
            }
        }

    @Test
    fun `given failed installer info and store URL, when package manager field is selected, then failure text is not linked`() =
        runTest {
            val storeUrl = "https://play.google.com/store/apps/details?id=com.test.app"
            val app =
                createTestApp("com.test.app", "Test App")
                    .copy(storeUrl = storeUrl, failedFields = setOf(AppInfoField.PACKAGE_MANAGER))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.PACKAGE_MANAGER,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("⚠ Failed to load", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given store URL, when another field is selected, then its value is not linked`() =
        runTest {
            val storeUrl = "https://play.google.com/store/apps/details?id=com.test.app"
            val app = createTestApp("com.test.app", "Test App").copy(storeUrl = storeUrl)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("1.0.0", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given unknown store URL, when store URL field is selected, then unknown text is not a link`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(storeUrl = null)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.STORE_URL,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("Unknown", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given blank store URL, when store URL field is selected, then no store links are exposed`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(storeUrl = "")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.STORE_URL,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val item = viewModel.uiState.value.items[0]
            assertEquals("Unknown", item.infoText)
            assertEquals(null, item.infoUrl)
        }

    @Test
    fun `given app has launch intent, when mapped, then item is launchable`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(hasLaunchIntent = true)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.items[0]
                    .isLaunchable,
            )
        }

    @Test
    fun `given app has no launch intent, when mapped, then item is not launchable`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(hasLaunchIntent = false)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = true,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertFalse(
                viewModel.uiState.value.items[0]
                    .isLaunchable,
            )
        }

    @Test
    fun `given size field, when mapToItem called, then sizeFormatter is used`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(sizes = StorageUsage(apkBytes = 1024))
            val mockSizeFormatter: (Long) -> String = { "formatted $it" }
            val viewModelWithSizeFormatter =
                AppListViewModel(repository, dispatcherProvider, summaryCalculator, mockSizeFormatter, "Unknown", "⚠ Failed to load")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModelWithSizeFormatter.init(
                AppInfoField.APK_SIZE,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModelWithSizeFormatter.uiState.value
            assertEquals("formatted 1024", state.items[0].infoText)
        }

    @Test
    fun `given apps loaded, when query matches package name, then app is included in filtered results`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.test.myapp", "My Application"),
                    createTestApp("com.example.other", "Other App"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setQuery("myapp")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.items.size)
            assertEquals("com.test.myapp", state.items[0].packageName)
        }

    @Test
    fun `given loading apps, when successful, then isLoading updates to false`() =
        runTest {
            val mockApps =
                listOf(createTestApp("com.test.app1", "Test App 1", isDetailed = true))
            // Use MutableSharedFlow to control emission timing
            val flow = kotlinx.coroutines.flow.MutableSharedFlow<List<App>>()
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flow

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()

            // Should be loading initially
            assertTrue(viewModel.uiState.value.isLoading)

            // Emit apps
            flow.emit(mockApps)
            advanceUntilIdle()

            // Should be done loading
            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertEquals(1, state.items.size)
            assertFalse(state.items[0].isLoading)
        }

    @Test
    fun `given basic apps emitted, then items show loading state`() =
        runTest {
            val basicApps = listOf(createTestApp("com.test.app", "Test App", isDetailed = false))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(basicApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.items.size)
            assertTrue(state.items[0].isLoading)
        }

    @Test
    fun `given detailed apps emitted, then items do not show loading state`() =
        runTest {
            val detailedApps = listOf(createTestApp("com.test.app", "Test App", isDetailed = true))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(detailedApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.items.size)
            assertFalse(state.items[0].isLoading)
        }

    @Test
    fun `given sync state changes, then uiState is updated`() =
        runTest {
            val syncStateFlow = kotlinx.coroutines.flow.MutableStateFlow<SyncState>(SyncState.Idle)
            every { repository.getSyncState() } returns syncStateFlow
            val viewModel =
                AppListViewModel(repository, dispatcherProvider, summaryCalculator, { it.toString() }, "Unknown", "⚠ Failed to load")

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertEquals(SyncState.Idle, viewModel.uiState.value.syncState)

            syncStateFlow.value = SyncState.BuildingInitial(5, 10)
            advanceUntilIdle()

            assertEquals(SyncState.BuildingInitial(5, 10), viewModel.uiState.value.syncState)
        }

    @Test
    fun `given detailed apps loaded, when successful, then summary is calculated`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1", isDetailed = true))
            val mockSummary = SummaryItem(AppInfoField.ENABLED, mapOf("Enabled" to 1))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)
            coEvery { summaryCalculator.calculate(any(), any()) } returns mockSummary

            viewModel.init(
                AppInfoField.ENABLED,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isFullyLoaded)
            assertEquals(mockSummary, state.summary)
            coVerify { summaryCalculator.calculate(mockApps, AppInfoField.ENABLED) }
        }

    @Test
    fun `given basic apps loaded, when successful, then summary is not calculated`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1", isDetailed = false))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.ENABLED,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isFullyLoaded)
            assertEquals(null, state.summary)
            coVerify(exactly = 0) { summaryCalculator.calculate(any(), any()) }
        }

    @Test
    fun `given apps loaded, when query changes, then summary is recalculated based on filtered apps`() =
        runTest {
            val app1 = createTestApp("com.test.app1", "Test App 1")
            val app2 = createTestApp("com.other.app2", "Other App 2")
            val mockApps = listOf(app1, app2)
            val mockSummaryFull = SummaryItem(AppInfoField.ENABLED, mapOf("Enabled" to 2))
            val mockSummaryFiltered = SummaryItem(AppInfoField.ENABLED, mapOf("Enabled" to 1))

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)
            // Initial calculation
            coEvery { summaryCalculator.calculate(mockApps, any()) } returns mockSummaryFull
            // Filtered calculation
            coEvery { summaryCalculator.calculate(listOf(app1), any()) } returns mockSummaryFiltered

            viewModel.init(
                AppInfoField.ENABLED,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setQuery("Test App 1")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(mockSummaryFiltered, state.summary)
            coVerify { summaryCalculator.calculate(listOf(app1), AppInfoField.ENABLED) }
        }

    @Test
    fun `given apps loaded, when query matches info text, then app is included in filtered results`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.test.app1", "App One", versionName = "1.2.3"),
                    createTestApp("com.test.app2", "App Two", versionName = "2.0.0"),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setQuery("1.2.3")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.items.size)
            assertEquals("com.test.app1", state.items[0].packageName)
            assertEquals("1.2.3", state.items[0].infoText)
        }

    @Test
    fun `given apps loaded, when query matches, then filteredApps is populated`() =
        runTest {
            val app1 = createTestApp("com.test.app1", "App One")
            val app2 = createTestApp("com.test.app2", "App Two")
            val mockApps = listOf(app1, app2)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setQuery("One")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.filteredApps.size)
            assertEquals("com.test.app1", state.filteredApps[0].packageName)
        }

    @Test
    fun `given apps with all fields, when mapToItem called, then correct info text is generated for each field`() =
        runTest {
            val app =
                App(
                    packageName = "com.test",
                    name = "Test App",
                    versionName = "1.2.3",
                    archived = true,
                    minSdk = 21,
                    targetSdk = 33,
                    firstInstalled = 1000000L,
                    lastUpdated = 2000000L,
                    lastUsed = 3000000L,
                    sizes =
                        StorageUsage(
                            apkBytes = 100L,
                            appBytes = 200L,
                            cacheBytes = 300L,
                            dataBytes = 400L,
                            externalCacheBytes = 500L,
                        ),
                    installerName = "Test Installer",
                    existsInStore = true,
                    grantedPermissionsCount = 5,
                    requestedPermissionsCount = 10,
                    enabled = true,
                )

            val expectedMap =
                mapOf(
                    AppInfoField.APK_SIZE to "100",
                    AppInfoField.APP_SIZE to "200",
                    AppInfoField.CACHE_SIZE to "300",
                    AppInfoField.DATA_SIZE to "400",
                    AppInfoField.ENABLED to "true",
                    AppInfoField.ARCHIVED to "true",
                    AppInfoField.EXISTS_IN_APP_STORE to "true",
                    AppInfoField.EXTERNAL_CACHE_SIZE to "500",
                    AppInfoField.FIRST_INSTALLED to DateFormat.getDateTimeInstance().format(Date(1000000L)),
                    AppInfoField.LAST_UPDATED to DateFormat.getDateTimeInstance().format(Date(2000000L)),
                    AppInfoField.LAST_USED to DateFormat.getDateTimeInstance().format(Date(3000000L)),
                    AppInfoField.MIN_SDK to "21",
                    AppInfoField.PACKAGE_MANAGER to "Test Installer",
                    AppInfoField.GRANTED_PERMISSIONS to "5",
                    AppInfoField.REQUESTED_PERMISSIONS to "10",
                    AppInfoField.TARGET_SDK to "33",
                    AppInfoField.TOTAL_SIZE to (200L + 300L + 400L + 500L).toString(),
                    AppInfoField.VERSION to "1.2.3",
                )

            //noinspection DestructingShortFormNameMismatch
            for ((field, expectedInfo) in expectedMap) {
                coEvery { repository.loadApps(field, any(), any(), any(), any()) } returns flowOf(listOf(app))
                viewModel.init(
                    field,
                    initialSystemAppsOnly = false,
                    initialShowArchived = false,
                    initialDescending = false,
                )
                advanceUntilIdle()
                val state = viewModel.uiState.value
                val item = state.items.single()
                assertEquals("Failed for field $field", expectedInfo, item.infoText)
                assertEquals(
                    "Unexpected scrollbar timestamp for $field",
                    field.getValue(app).takeIf { field.isDate },
                    item.scrollbarTimestamp,
                )
            }
        }

    @Test
    fun `scrollbar ignores zero dates and dates from failed fields`() =
        runTest {
            val unused = createTestApp("com.test.unused", "Unused").copy(lastUsed = 0L)
            val failed =
                createTestApp("com.test.failed", "Failed").copy(
                    lastUsed = 1000000L,
                    failedFields = setOf(AppInfoField.LAST_USED),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(unused, failed))
            viewModel.init(
                AppInfoField.LAST_USED,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val items = viewModel.uiState.value.items
            assertEquals(listOf("Unknown", "⚠ Failed to load"), items.map { it.infoText })
            assertEquals(listOf(null, null), items.map { it.scrollbarTimestamp })
        }

    @Test
    fun `given apps with null fields, when mapToItem called, then correct default info text is generated`() =
        runTest {
            val app =
                App(
                    packageName = "com.test",
                    name = "Test App",
                    versionName = null,
                    archived = null,
                    minSdk = null,
                    targetSdk = null,
                    firstInstalled = null,
                    lastUpdated = null,
                    lastUsed = null,
                    sizes = StorageUsage(),
                    installerName = null,
                    existsInStore = null,
                    grantedPermissionsCount = null,
                    requestedPermissionsCount = null,
                    enabled = false,
                )

            val expectedMap =
                mapOf(
                    AppInfoField.APK_SIZE to "Unknown",
                    AppInfoField.APP_SIZE to "Unknown",
                    AppInfoField.CACHE_SIZE to "Unknown",
                    AppInfoField.DATA_SIZE to "Unknown",
                    AppInfoField.ENABLED to "false",
                    AppInfoField.ARCHIVED to "Unknown",
                    AppInfoField.EXISTS_IN_APP_STORE to "Unknown",
                    AppInfoField.EXTERNAL_CACHE_SIZE to "Unknown",
                    AppInfoField.FIRST_INSTALLED to "Unknown",
                    AppInfoField.LAST_UPDATED to "Unknown",
                    AppInfoField.LAST_USED to "Unknown",
                    AppInfoField.MIN_SDK to "Unknown",
                    AppInfoField.PACKAGE_MANAGER to "Unknown",
                    AppInfoField.GRANTED_PERMISSIONS to "Unknown",
                    AppInfoField.REQUESTED_PERMISSIONS to "Unknown",
                    AppInfoField.TARGET_SDK to "Unknown",
                    AppInfoField.TOTAL_SIZE to "Unknown",
                    AppInfoField.VERSION to "Unknown",
                )

            //noinspection DestructingShortFormNameMismatch
            for ((field, expectedInfo) in expectedMap) {
                coEvery { repository.loadApps(field, any(), any(), any(), any()) } returns flowOf(listOf(app))
                viewModel.init(
                    field,
                    initialSystemAppsOnly = false,
                    initialShowArchived = false,
                    initialDescending = false,
                )
                advanceUntilIdle()
                assertEquals(
                    "Failed for field $field",
                    expectedInfo,
                    viewModel.uiState.value.items[0]
                        .infoText,
                )
            }
        }

    private fun createTestApp(
        packageName: String,
        name: String,
        versionName: String = "1.0.0",
        enabled: Boolean = true,
        isDetailed: Boolean = true,
    ): App =
        App(
            packageName = packageName,
            name = name,
            versionName = versionName,
            archived = false,
            minSdk = 24,
            targetSdk = 33,
            firstInstalled = System.currentTimeMillis(),
            lastUpdated = System.currentTimeMillis(),
            lastUsed = System.currentTimeMillis(),
            sizes = StorageUsage(),
            installerName = "Google Play",
            existsInStore = true,
            grantedPermissionsCount = 5,
            requestedPermissionsCount = 10,
            enabled = enabled,
            isDetailed = isDetailed,
        )

    @Test
    fun `given apps loaded, when field changes and search query set, then cache is rebuilt for new field`() =
        runTest {
            val app = createTestApp("com.test", "App One", versionName = "1.2.3")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            // Change field without query
            viewModel.updateSelectedField(AppInfoField.ENABLED)
            advanceUntilIdle()

            // Set query - should trigger cache rebuild because cachedMappedItemsField != state.selectedField
            viewModel.setQuery("test")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.items.size)
            assertEquals("true", state.items[0].infoText)
        }

    @Test
    fun `given apps not fully loaded, when applyFilterAndEmit called, then summary is null`() =
        runTest {
            val app = createTestApp("com.test", "App", isDetailed = false)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isFullyLoaded)
            assertNull(viewModel.uiState.value.summary)

            viewModel.setQuery("test")
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.summary)
        }

    @Test
    fun `given size field with zero value, when mapToItem called, then field getFormattedValue is used`() =
        runTest {
            val app = createTestApp("com.test", "App").copy(sizes = StorageUsage(apkBytes = 0))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.APK_SIZE,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            // If rawValue is 0L, it falls to else: field.getFormattedValue(app, unknownValue)
            // Long.getFormattedValue for size field returns "Unknown" if it's 0 or null (usually)
            assertEquals("Unknown", state.items[0].infoText)
        }

    @Test
    fun `given app name field, when mapToItem called, then info text is empty`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.APP_NAME,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.items[0].infoText)
        }

    @Test
    fun `given package name field, when mapToItem called, then info text is empty`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.PACKAGE_NAME,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.items[0].infoText)
        }

    @Test
    fun `given field in failedFields, when mapToItem called, then loadingFailedValue is used`() =
        runTest {
            val app = createTestApp("com.test.app", "Test App").copy(failedFields = setOf(AppInfoField.VERSION))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("⚠ Failed to load", state.items[0].infoText)
        }

    @Test
    fun `given query set before load finishes, when field changes, then cache is rebuilt with new field`() =
        runTest {
            val app = createTestApp("com.test", "App One", versionName = "1.2.3")
            val flow = kotlinx.coroutines.flow.MutableSharedFlow<List<App>>()
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flow

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()

            flow.emit(listOf(app))
            advanceUntilIdle()

            assertEquals(
                "1.2.3",
                viewModel.uiState.value.items[0]
                    .infoText,
            )

            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()

            viewModel.setQuery("App")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("true", state.items[0].infoText)
        }

    @Test
    fun `given no apps, when loadApps completes, then isFullyLoaded is true`() =
        runTest {
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(emptyList())

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(true, state.isFullyLoaded)
        }

    @Test
    fun `given multiple loads, when new load started, then previous load job is cancelled`() =
        runTest {
            val flow = kotlinx.coroutines.flow.MutableSharedFlow<List<App>>()
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flow

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()

            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()

            coVerify(exactly = 2) {
                @Suppress("UnusedFlow")
                repository.loadApps(any(), any(), any(), any(), any())
            }
        }

    @Test
    fun `given load fails before emitting apps, when initialized, then failure is exposed`() =
        runTest {
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("load failed") }

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertFalse(state.isFullyLoaded)
            assertTrue(state.loadFailed)
            assertTrue(state.items.isEmpty())
        }

    @Test
    fun `given cached apps, when changed options fail before emitting, then old results are cleared`() =
        runTest {
            val cachedApp = createTestApp("com.cached.app", "Cached App", versionName = "1.2.3")
            val changes =
                listOf(
                    "field" to { viewModel.updateSelectedField(AppInfoField.ENABLED) },
                    "sort" to { viewModel.setDescending(true) },
                    "system apps" to { viewModel.setSystemAppsOnly(true) },
                    "archived apps" to { viewModel.setShowArchived(true) },
                    "initial options" to {
                        viewModel.init(
                            AppInfoField.ARCHIVED,
                            initialSystemAppsOnly = true,
                            initialShowArchived = true,
                            initialDescending = true,
                        )
                    },
                )

            //noinspection DestructingShortFormNameMismatch
            for ((name, change) in changes) {
                coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(cachedApp))
                viewModel.init(
                    AppInfoField.VERSION,
                    initialSystemAppsOnly = false,
                    initialShowArchived = false,
                    initialDescending = false,
                )
                advanceUntilIdle()
                assertEquals(
                    listOf("1.2.3"),
                    viewModel.uiState.value.items
                        .map { it.infoText },
                )

                coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                    flow { throw IllegalStateException("replacement failed") }
                change()
                advanceUntilIdle()

                val state = viewModel.uiState.value
                assertTrue(name, state.loadFailed)
                assertFalse(name, state.isLoading)
                assertTrue(name, state.items.isEmpty())
                assertTrue(name, state.filteredApps.isEmpty())
                assertNull(name, state.summary)

                viewModel.setQuery("Cached")
                advanceUntilIdle()
                assertTrue(
                    name,
                    viewModel.uiState.value.items
                        .isEmpty(),
                )
                assertTrue(
                    name,
                    viewModel.uiState.value.filteredApps
                        .isEmpty(),
                )
                viewModel.setQuery("")
                advanceUntilIdle()
                assertTrue(
                    name,
                    viewModel.uiState.value.items
                        .isEmpty(),
                )
            }
        }

    @Test
    fun `given field change still loading, when refresh replaces it and fails, then original rows are cleared`() =
        runTest {
            val app = createTestApp("com.cached.app", "Cached App", versionName = "1.2.3")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))
            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flow { awaitCancellation() }
            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("replacement refresh failed") }
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(AppInfoField.ENABLED, viewModel.uiState.value.selectedField)
            assertTrue(viewModel.uiState.value.loadFailed)
            assertTrue(
                viewModel.uiState.value.items
                    .isEmpty(),
            )
            assertTrue(
                viewModel.uiState.value.filteredApps
                    .isEmpty(),
            )
        }

    @Test
    fun `given cached rows remapped during loading, when returning to original field fails, then remapped rows are cleared`() =
        runTest {
            val app = createTestApp("com.cached.app", "Cached App", versionName = "1.2.3")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))
            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flow { awaitCancellation() }
            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()
            viewModel.setQuery("Cached")
            advanceUntilIdle()
            assertEquals(
                listOf("true"),
                viewModel.uiState.value.items
                    .map { it.infoText },
            )

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("replacement failed") }
            viewModel.updateSelectedField(AppInfoField.VERSION)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(AppInfoField.VERSION, state.selectedField)
            assertTrue(state.loadFailed)
            assertTrue(state.items.isEmpty())
            assertTrue(state.filteredApps.isEmpty())
        }

    @Test
    fun `given cached apps, when unchanged refresh fails before emitting, then cached results remain`() =
        runTest {
            val cachedApp = createTestApp("com.cached.app", "Cached App")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(cachedApp))
            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()
            val cachedItems = viewModel.uiState.value.items

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("refresh failed") }
            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.loadFailed)
            assertEquals(cachedItems, viewModel.uiState.value.items)
            assertEquals(listOf(cachedApp), viewModel.uiState.value.filteredApps)
        }

    @Test
    fun `given changed field failed, when retry emits then fails, then only replacement results remain`() =
        runTest {
            val cachedApp = createTestApp("com.cached.app", "Cached App", versionName = "1.2.3")
            val replacementApp = createTestApp("com.replacement.app", "Replacement App")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(cachedApp))
            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("replacement failed") }
            viewModel.updateSelectedField(AppInfoField.ENABLED)
            advanceUntilIdle()
            assertEquals(AppInfoField.ENABLED, viewModel.uiState.value.selectedField)
            assertTrue(
                viewModel.uiState.value.items
                    .isEmpty(),
            )

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow {
                    emit(listOf(replacementApp))
                    throw IllegalStateException("sync failed")
                }
            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.loadFailed)
            assertEquals(
                listOf("com.replacement.app"),
                viewModel.uiState.value.items
                    .map { it.packageName },
            )
            assertEquals(
                listOf("true"),
                viewModel.uiState.value.items
                    .map { it.infoText },
            )
        }

    @Test
    fun `given pending summary, when option change fails, then stale summary cannot restore cleared results`() =
        runTest {
            val summaryScheduler = TestCoroutineScheduler()
            val provider =
                object : DispatcherProvider {
                    override val io = testDispatcher
                    override val main = testDispatcher
                    override val default = StandardTestDispatcher(summaryScheduler)
                }
            viewModel = AppListViewModel(repository, provider, summaryCalculator, { it.toString() }, "Unknown", "Failed")
            val app = createTestApp("com.cached.app", "Cached App", isDetailed = true)
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(listOf(app))
            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()
            assertEquals(1, viewModel.uiState.value.items.size)

            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow { throw IllegalStateException("replacement failed") }
            viewModel.setDescending(true)
            runCurrent()
            summaryScheduler.runCurrent()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.loadFailed)
            assertNull(viewModel.uiState.value.summary)
            assertTrue(
                viewModel.uiState.value.filteredApps
                    .isEmpty(),
            )
        }

    @Test
    fun `given canceled producer throws, when replacement awaits results, then loading state belongs to replacement`() =
        runTest {
            val replacementResult = CompletableDeferred<List<App>>()
            var loadCount = 0
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } answers {
                loadCount++
                if (loadCount == 1) {
                    channelFlow {
                        try {
                            awaitCancellation()
                        } finally {
                            throw IllegalStateException("canceled producer failed")
                        }
                    }
                } else {
                    flow { emit(replacementResult.await()) }
                }
            }

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()

            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()
            val pendingState = viewModel.uiState.value

            replacementResult.complete(listOf(createTestApp("com.replacement.app", "Replacement")))
            advanceUntilIdle()

            assertEquals(2, loadCount)
            assertTrue(pendingState.isLoading)
            assertFalse(pendingState.loadFailed)
            val completedState = viewModel.uiState.value
            assertFalse(completedState.loadFailed)
            assertEquals(listOf("com.replacement.app"), completedState.items.map { it.packageName })
        }

    @Test
    fun `given load fails after emitting cached apps, when initialized, then apps remain visible with failure`() =
        runTest {
            val cachedApp = createTestApp("com.cached.app", "Cached App")
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns
                flow {
                    emit(listOf(cachedApp))
                    throw IllegalStateException("refresh failed")
                }

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertFalse(state.isFullyLoaded)
            assertTrue(state.loadFailed)
            assertEquals(listOf("com.cached.app"), state.items.map { it.packageName })
        }

    @Test
    fun `given canceled load is still cleaning up, when load is replaced, then replacement waits`() =
        runTest {
            val cleanupStarted = CompletableDeferred<Unit>()
            val allowCleanup = CompletableDeferred<Unit>()
            val replacementStarted = CompletableDeferred<Unit>()
            var loadCount = 0
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } answers {
                loadCount++
                if (loadCount == 1) {
                    flow {
                        try {
                            awaitCancellation()
                        } finally {
                            withContext(NonCancellable) {
                                cleanupStarted.complete(Unit)
                                allowCleanup.await()
                            }
                        }
                    }
                } else {
                    flow {
                        replacementStarted.complete(Unit)
                        emit(emptyList())
                    }
                }
            }

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            runCurrent()

            viewModel.updateSelectedField(AppInfoField.ENABLED)
            runCurrent()

            assertTrue(cleanupStarted.isCompleted)
            assertFalse(replacementStarted.isCompleted)

            allowCleanup.complete(Unit)
            advanceUntilIdle()

            assertTrue(replacementStarted.isCompleted)
        }

    @Test
    fun `given apps loaded, when setShowArchived called with true, then archived apps are shown`() =
        runTest {
            val mockApps =
                listOf(
                    createTestApp("com.test.app1", "Test App 1"),
                    createTestApp("com.test.archived", "Archived App").copy(archived = true),
                )
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            viewModel.setShowArchived(true)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.showArchived)
            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.VERSION,
                    systemAppsOnly = false,
                    showArchivedApps = true,
                    descending = false,
                    reload = true,
                )
            }
        }

    @Test
    fun `given archived apps hidden, when selectedField is ARCHIVED, then archived apps are shown`() =
        runTest {
            val mockApps = listOf(createTestApp("com.test.app1", "Test App 1"))
            coEvery { repository.loadApps(any(), any(), any(), any(), any()) } returns flowOf(mockApps)

            viewModel.init(
                AppInfoField.VERSION,
                initialSystemAppsOnly = false,
                initialShowArchived = false,
                initialDescending = false,
            )
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.showArchived)

            viewModel.updateSelectedField(AppInfoField.ARCHIVED)
            advanceUntilIdle()

            coVerify {
                @Suppress("UnusedFlow")
                repository.loadApps(
                    AppInfoField.ARCHIVED,
                    systemAppsOnly = false,
                    showArchivedApps = true,
                    descending = false,
                    reload = false,
                )
            }
        }
}
