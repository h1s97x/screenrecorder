package com.zenkit.screenrecorder.recorder

import android.content.IntentSender
import com.zenkit.screenrecorder.data.RecordingLibraryAdmin
import com.zenkit.screenrecorder.domain.recording.BitratePreset
import com.zenkit.screenrecorder.domain.recording.CountdownPreset
import com.zenkit.screenrecorder.domain.recording.FrameRatePreset
import com.zenkit.screenrecorder.domain.recording.LibraryDeleteResult
import com.zenkit.screenrecorder.domain.recording.LibraryLoadError
import com.zenkit.screenrecorder.domain.recording.LibraryLoadResult
import com.zenkit.screenrecorder.domain.recording.LibraryRecording
import com.zenkit.screenrecorder.domain.recording.LibraryRenameResult
import com.zenkit.screenrecorder.domain.recording.LibrarySortOrder
import com.zenkit.screenrecorder.domain.recording.LibraryTrimResult
import com.zenkit.screenrecorder.domain.recording.RecordingLibrary
import com.zenkit.screenrecorder.domain.recording.RecordingSettings
import com.zenkit.screenrecorder.domain.recording.RecordingSettingsRepository
import com.zenkit.screenrecorder.domain.recording.ResolutionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecorderViewModelTest {

    private lateinit var dispatcher: TestDispatcher

    @Before
    fun setUp() {
        ScreenRecorderController.reset()
        dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        ScreenRecorderController.reset()
    }

    private fun record(id: String, fileName: String) = LibraryRecording(
        id = id,
        fileName = fileName,
        sizeBytes = 1024L,
        durationMs = 5_000L,
        savedAtMs = 1_700_000_000_000L,
    )

    @Test
    fun initPersistsNormalizedSettingsOnOldSdk() {
        val repository = FakeSettingsRepository(RecordingSettings(systemAudio = true, microphone = true))

        val viewModel = RecorderViewModel(repository, FakeLibrary(), sdkInt = 28)

        assertFalse(viewModel.settings.value.systemAudio)
        assertTrue(viewModel.settings.value.microphone)
        assertEquals(1, repository.saved.size)
        assertFalse(repository.saved.single().systemAudio)
        assertTrue(repository.saved.single().microphone)
    }

    @Test
    fun initKeepsSupportedSettings() {
        val systemRepo = FakeSettingsRepository(RecordingSettings(systemAudio = true, microphone = false))
        val systemVm = RecorderViewModel(systemRepo, FakeLibrary(), sdkInt = 29)
        assertTrue(systemVm.settings.value.systemAudio)
        assertEquals(systemRepo.stored, systemRepo.saved.single())

        val micRepo = FakeSettingsRepository(RecordingSettings(systemAudio = false, microphone = true))
        val micVm = RecorderViewModel(micRepo, FakeLibrary(), sdkInt = 28)
        assertTrue(micVm.settings.value.microphone)
        assertFalse(micVm.settings.value.systemAudio)
    }

    @Test
    fun settersUpdateSettingsAndPersist() {
        val repository = FakeSettingsRepository(RecordingSettings(systemAudio = false, microphone = false))
        val viewModel = RecorderViewModel(repository, FakeLibrary(), sdkInt = 30)

        viewModel.setResolution(ResolutionPreset.P720)
        viewModel.setFrameRate(FrameRatePreset.F60)
        viewModel.setBitrate(BitratePreset.HIGH)
        assertFalse(viewModel.settings.value.systemAudio)
        viewModel.setSystemAudio(true)
        viewModel.setMicrophone(true)
        viewModel.setScreenOffPause(false)
        viewModel.setFloatingControls(false)
        viewModel.setCountdown(CountdownPreset.TEN)
        viewModel.dismissProjectionGuide()

        val settings = viewModel.settings.value
        assertEquals(ResolutionPreset.P720, settings.resolution)
        assertEquals(FrameRatePreset.F60, settings.frameRate)
        assertEquals(BitratePreset.HIGH, settings.bitrate)
        assertTrue(settings.systemAudio)
        assertTrue(settings.microphone)
        assertFalse(settings.screenOffPause)
        assertFalse(settings.floatingControls)
        assertEquals(CountdownPreset.TEN, settings.countdown)
        assertTrue(settings.projectionGuideDismissed)
        assertEquals(settings, repository.saved.last())
        assertEquals(settings, repository.stored)
        assertEquals(10, repository.saved.size)
    }

    @Test
    fun interruptionPauseSetterUpdatesAndPersists() {
        val repository = FakeSettingsRepository(RecordingSettings())
        val viewModel = RecorderViewModel(repository, FakeLibrary(), sdkInt = 30)

        assertTrue(viewModel.settings.value.interruptionPause)
        viewModel.setInterruptionPause(false)

        assertFalse(viewModel.settings.value.interruptionPause)
        assertFalse(repository.stored.interruptionPause)
        assertEquals(2, repository.saved.size)
    }

    @Test
    fun stateReflectsControllerAndConsumesSavedAndError() {
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), FakeLibrary(), sdkInt = 30)
        assertSame(ScreenRecorderController.state, viewModel.state)

        val saved = SavedRecording("a.mp4", "content://1", 10L, 20L, 30L)
        ScreenRecorderController.update {
            it.copy(saved = saved, error = RecordingError.SAVE_FAILED, elapsedMs = 5L)
        }

        viewModel.consumeSaved()
        assertNull(viewModel.state.value.saved)
        assertEquals(RecordingError.SAVE_FAILED, viewModel.state.value.error)

        viewModel.consumeError()
        assertNull(viewModel.state.value.error)
        assertEquals(5L, viewModel.state.value.elapsedMs)
    }

    @Test
    fun refreshLibraryShowsLoadingThenItems() = runTest(dispatcher) {
        val items = listOf(record("1", "a.mp4"))
        val library = FakeLibrary(loadResult = LibraryLoadResult(items = items))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), library, sdkInt = 30)

        viewModel.refreshLibrary()

        assertTrue(viewModel.library.value.loading)
        assertFalse(viewModel.library.value.loaded)
        assertNull(viewModel.library.value.error)

        advanceUntilIdle()

        val state = viewModel.library.value
        assertFalse(state.loading)
        assertTrue(state.loaded)
        assertEquals(items, state.items)
        assertNull(state.error)
    }

    @Test
    fun refreshLibraryPublishesQueryFailedError() = runTest(dispatcher) {
        val library = FakeLibrary(loadResult = LibraryLoadResult(error = LibraryLoadError.QUERY_FAILED))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), library, sdkInt = 30)

        viewModel.refreshLibrary()
        advanceUntilIdle()

        val state = viewModel.library.value
        assertTrue(state.loaded)
        assertFalse(state.loading)
        assertEquals(LibraryLoadError.QUERY_FAILED, state.error)
        assertTrue(state.items.isEmpty())
    }

    @Test
    fun refreshLibraryMapsExceptionToQueryFailed() = runTest(dispatcher) {
        val library = FakeLibrary(loadFailure = IllegalStateException("boom"))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), library, sdkInt = 30)

        viewModel.refreshLibrary()
        advanceUntilIdle()

        assertEquals(LibraryLoadError.QUERY_FAILED, viewModel.library.value.error)
        assertTrue(viewModel.library.value.loaded)
    }

    @Test
    fun refreshLibraryCancelsPreviousJob() = runTest(dispatcher) {
        val library = FakeLibrary(
            loadResult = LibraryLoadResult(items = listOf(record("1", "a.mp4"))),
            loadDelayMs = 1_000L,
        )
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), library, sdkInt = 30)

        viewModel.refreshLibrary()
        runCurrent()
        viewModel.refreshLibrary()
        advanceUntilIdle()

        assertEquals(2, library.loadCalls)
        assertEquals(listOf(record("1", "a.mp4")), viewModel.library.value.items)
        assertFalse(viewModel.library.value.loading)
    }

    @Test
    fun deleteConfirmationDelegatesToAdmin() {
        val admin = FakeLibrary(confirmation = null)
        val adminVm = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        assertNull(adminVm.deleteConfirmation(listOf(record("1", "a.mp4"))))
        assertEquals(1, admin.confirmationRequests)

        val plainVm = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), PlainLibrary(), sdkInt = 30)
        assertNull(plainVm.deleteConfirmation(listOf(record("1", "a.mp4"))))
    }

    @Test
    fun deleteRecordingsIgnoresEmptySelection() = runTest(dispatcher) {
        val admin = FakeLibrary()
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        var callback: LibraryDeleteResult? = null
        viewModel.deleteRecordings(emptyList()) { callback = it }
        advanceUntilIdle()

        assertNull(callback)
        assertTrue(admin.deleted.isEmpty())
    }

    @Test
    fun deleteRecordingsDeletesAndRefreshesLibrary() = runTest(dispatcher) {
        val admin = FakeLibrary(deleteResult = LibraryDeleteResult(deletedCount = 2))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        val records = listOf(record("1", "a.mp4"), record("2", "b.mp4"))

        val results = mutableListOf<LibraryDeleteResult>()
        viewModel.deleteRecordings(records) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(records), admin.deleted)
        assertEquals(listOf(LibraryDeleteResult(deletedCount = 2)), results)
        assertEquals(1, admin.loadCalls)
        assertTrue(viewModel.library.value.loaded)
    }

    @Test
    fun deleteRecordingsMapsExceptionToFailure() = runTest(dispatcher) {
        val admin = FakeLibrary(deleteFailure = IllegalStateException("boom"))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryDeleteResult>()
        viewModel.deleteRecordings(listOf(record("1", "a.mp4"))) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryDeleteResult(failed = true)), results)
        assertEquals(1, admin.loadCalls)
    }

    @Test
    fun deleteRecordingsWithoutAdminFails() = runTest(dispatcher) {
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), PlainLibrary(), sdkInt = 30)

        val results = mutableListOf<LibraryDeleteResult>()
        viewModel.deleteRecordings(listOf(record("1", "a.mp4"))) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryDeleteResult(failed = true)), results)
    }

    @Test
    fun renameRecordingRejectsInvalidInputSynchronously() = runTest(dispatcher) {
        val admin = FakeLibrary()
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(record("1", "a.mp4"), "   ") { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryRenameResult(failed = true)), results)
        assertTrue(admin.renames.isEmpty())
    }

    @Test
    fun renameRecordingReturnsSameFileNameWithoutCallingAdmin() = runTest(dispatcher) {
        val admin = FakeLibrary()
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(record("1", "a.mp4"), "a") { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryRenameResult(fileName = "a.mp4")), results)
        assertTrue(admin.renames.isEmpty())
    }

    @Test
    fun renameRecordingAddsSuffixOnCollisionAndRefreshes() = runTest(dispatcher) {
        val existing = record("2", "new.mp4")
        val admin = FakeLibrary(loadResult = LibraryLoadResult(items = listOf(record("1", "old.mp4"), existing)))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        viewModel.refreshLibrary()
        advanceUntilIdle()

        val target = record("1", "old.mp4")
        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(target, "new") { results += it }
        advanceUntilIdle()

        assertEquals(listOf("1" to "new (2).mp4"), admin.renames)
        assertEquals(listOf(LibraryRenameResult(fileName = "new (2).mp4")), results)
        assertEquals(2, admin.loadCalls)
    }

    @Test
    fun renameRecordingIgnoresOwnFileNameWhenCheckingCollisions() = runTest(dispatcher) {
        val target = record("1", "same.mp4")
        val admin = FakeLibrary(loadResult = LibraryLoadResult(items = listOf(target)))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        viewModel.refreshLibrary()
        advanceUntilIdle()

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(target, "other") { results += it }
        advanceUntilIdle()

        assertEquals(listOf("1" to "other.mp4"), admin.renames)
        assertEquals(listOf(LibraryRenameResult(fileName = "other.mp4")), results)
    }

    @Test
    fun renameRecordingReportsFailureWhenAdminRejects() = runTest(dispatcher) {
        val admin = FakeLibrary(renameResult = false)
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(record("1", "a.mp4"), "b") { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryRenameResult(failed = true)), results)
        assertEquals(0, admin.loadCalls)
    }

    @Test
    fun renameRecordingMapsExceptionToFailure() = runTest(dispatcher) {
        val admin = FakeLibrary(renameFailure = IllegalStateException("boom"))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(record("1", "a.mp4"), "b") { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryRenameResult(failed = true)), results)
    }

    @Test
    fun renameRecordingWithoutAdminFails() = runTest(dispatcher) {
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), PlainLibrary(), sdkInt = 30)

        val results = mutableListOf<LibraryRenameResult>()
        viewModel.renameRecording(record("1", "a.mp4"), "b") { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryRenameResult(failed = true)), results)
    }

    @Test
    fun libraryQuerySettersUpdateStateAndSurviveRefresh() = runTest(dispatcher) {
        val library = FakeLibrary(loadResult = LibraryLoadResult(items = listOf(record("1", "a.mp4"))))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), library, sdkInt = 30)

        viewModel.setLibraryKeyword("demo")
        viewModel.setLibrarySort(LibrarySortOrder.OLDEST)
        assertEquals("demo", viewModel.library.value.queryKeyword)
        assertEquals(LibrarySortOrder.OLDEST, viewModel.library.value.sortOrder)
        assertEquals(LibrarySortOrder.OLDEST, viewModel.library.value.query.sort)

        viewModel.refreshLibrary()
        advanceUntilIdle()

        assertEquals("demo", viewModel.library.value.queryKeyword)
        assertEquals(LibrarySortOrder.OLDEST, viewModel.library.value.sortOrder)
        assertEquals(1, viewModel.library.value.items.size)

        viewModel.setLibraryKeyword("")
        viewModel.setLibrarySort(LibrarySortOrder.NEWEST)
        assertEquals("", viewModel.library.value.queryKeyword)
        assertEquals(LibrarySortOrder.NEWEST, viewModel.library.value.sortOrder)
    }

    @Test
    fun trimRecordingRejectsInvalidRangeSynchronously() = runTest(dispatcher) {
        val admin = FakeLibrary()
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(record("1", "a.mp4"), 1_000L, 1_500L) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryTrimResult(failed = true)), results)
        assertTrue(admin.trims.isEmpty())
        assertEquals(0, admin.loadCalls)
    }

    @Test
    fun trimRecordingRejectsUnknownDurationSynchronously() = runTest(dispatcher) {
        val admin = FakeLibrary()
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        val legacy = LibraryRecording(id = "u", fileName = "legacy.mp4", sizeBytes = 10L, durationMs = 0L, savedAtMs = 1L)

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(legacy, 0L, 1_000L) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryTrimResult(failed = true)), results)
        assertTrue(admin.trims.isEmpty())
    }

    @Test
    fun trimRecordingSavesCopyWithUniqueNameAndRefreshes() = runTest(dispatcher) {
        val source = record("1", "a.mp4")
        val existing = record("2", "a_裁剪.mp4")
        val admin = FakeLibrary(loadResult = LibraryLoadResult(items = listOf(source, existing)))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)
        viewModel.refreshLibrary()
        advanceUntilIdle()

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(source, 1_000L, 4_000L) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(TrimCall("1", 1_000L, 4_000L, "a_裁剪 (2).mp4")), admin.trims)
        assertEquals(listOf(LibraryTrimResult(fileName = "a_裁剪 (2).mp4")), results)
        assertEquals(2, admin.loadCalls)
    }

    @Test
    fun trimRecordingReportsFailureWhenAdminReturnsNull() = runTest(dispatcher) {
        val admin = FakeLibrary(trimReturnsNull = true)
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(record("1", "a.mp4"), 1_000L, 4_000L) { results += it }
        advanceUntilIdle()

        assertEquals(1, admin.trims.size)
        assertEquals(listOf(LibraryTrimResult(failed = true)), results)
        assertEquals(0, admin.loadCalls)
    }

    @Test
    fun trimRecordingMapsExceptionToFailure() = runTest(dispatcher) {
        val admin = FakeLibrary(trimFailure = IllegalStateException("boom"))
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), admin, sdkInt = 30)

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(record("1", "a.mp4"), 1_000L, 4_000L) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryTrimResult(failed = true)), results)
    }

    @Test
    fun trimRecordingWithoutAdminFails() = runTest(dispatcher) {
        val viewModel = RecorderViewModel(FakeSettingsRepository(RecordingSettings()), PlainLibrary(), sdkInt = 30)

        val results = mutableListOf<LibraryTrimResult>()
        viewModel.trimRecording(record("1", "a.mp4"), 1_000L, 4_000L) { results += it }
        advanceUntilIdle()

        assertEquals(listOf(LibraryTrimResult(failed = true)), results)
    }

    private data class TrimCall(
        val id: String,
        val startMs: Long,
        val endMs: Long,
        val newFileName: String,
    )

    private class FakeSettingsRepository(
        initial: RecordingSettings,
    ) : RecordingSettingsRepository {
        var stored: RecordingSettings = initial
        val saved = mutableListOf<RecordingSettings>()

        override fun load(): RecordingSettings = stored

        override fun save(settings: RecordingSettings) {
            stored = settings
            saved += settings
        }
    }

    private class PlainLibrary : RecordingLibrary {
        override suspend fun load(): LibraryLoadResult = LibraryLoadResult()
    }

    private class FakeLibrary(
        var loadResult: LibraryLoadResult = LibraryLoadResult(),
        private val loadDelayMs: Long = 0L,
        var loadFailure: Throwable? = null,
        var deleteResult: LibraryDeleteResult = LibraryDeleteResult(),
        var deleteFailure: Throwable? = null,
        var renameResult: Boolean = true,
        var renameFailure: Throwable? = null,
        var trimResult: String? = null,
        var trimReturnsNull: Boolean = false,
        var trimFailure: Throwable? = null,
        var confirmation: IntentSender? = null,
    ) : RecordingLibrary, RecordingLibraryAdmin {
        var loadCalls = 0
        var confirmationRequests = 0
        val deleted = mutableListOf<List<LibraryRecording>>()
        val renames = mutableListOf<Pair<String, String>>()
        val trims = mutableListOf<TrimCall>()

        override suspend fun load(): LibraryLoadResult {
            loadCalls++
            if (loadDelayMs > 0L) delay(loadDelayMs)
            loadFailure?.let { throw it }
            return loadResult
        }

        override fun deleteConfirmation(records: List<LibraryRecording>): IntentSender? {
            confirmationRequests++
            return confirmation
        }

        override suspend fun delete(records: List<LibraryRecording>): LibraryDeleteResult {
            deleted += records
            deleteFailure?.let { throw it }
            return deleteResult
        }

        override suspend fun rename(record: LibraryRecording, newFileName: String): Boolean {
            renames += record.id to newFileName
            renameFailure?.let { throw it }
            return renameResult
        }

        override suspend fun trim(
            record: LibraryRecording,
            startMs: Long,
            endMs: Long,
            newFileName: String,
        ): String? {
            trims += TrimCall(record.id, startMs, endMs, newFileName)
            trimFailure?.let { throw it }
            if (trimReturnsNull) return null
            return trimResult ?: newFileName
        }
    }
}
