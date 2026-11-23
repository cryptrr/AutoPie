package com.autopi.autopieapp.presentation.viewModels

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.autopi.autopieapp.data.CommandModel
import com.autopi.autopieapp.data.CommandResult
import com.autopi.autopieapp.data.JobType
import com.autopi.autopieapp.data.preferences.AppPreferences
import com.autopi.autopieapp.domain.ViewModelEvent
import com.autopi.core.DispatcherProvider
import com.autopi.core.TestDispatchers
import com.autopi.use_case.AutoPieUseCases
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class RealtimeRunCompletionTest {
    private val useCases = mockk<AutoPieUseCases>(relaxed = true)
    private var viewModel: ShareReceiverViewModel? = null

    @After fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        stopKoin()
        unmockkAll()
        Dispatchers.resetMain()
    }

    private fun createViewModel(dispatchers: DispatcherProvider): ShareReceiverViewModel {
        val application = mockk<Application>()
        every { application.cacheDir } returns File("/tmp")
        val preferences = mockk<AppPreferences>()
        every { preferences.getBool(any()) } returns flowOf(false)
        every { useCases.getLatestUsedPackages(any()) } returns flowOf(emptyList())
        every { useCases.getUserTags() } returns flowOf(emptyList())
        val main = mockk<MainViewModel>(relaxed = true)
        every { main.eventFlow } returns MutableSharedFlow<ViewModelEvent>()
        coEvery { useCases.getShareCommands(any()) } returns emptyList()
        startKoin { modules(module {
            single { useCases }
            single { preferences }
            single { main }
            single<DispatcherProvider> { dispatchers }
        }) }
        return ShareReceiverViewModel(application).also { viewModel = it }
    }

    private fun run(flow: Flow<CommandResult>, onFinished: () -> Unit) {
        coEvery { useCases.runCommand(any(), any(), any(), any(), any()) } returns flow
        viewModel!!.runCommandDirectly(
            CommandModel(name = "realtime", multiStage = true), null, emptyList(),
            processId = 1, sendNotifications = false, closeExtrasOnComplete = false,
            keepShellAlive = true, onRunFinished = onFinished
        )
    }

    @Test fun `refresh waits for the entire invocation including partial receipts`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        createViewModel(TestDispatchers(testScheduler))
        val gate = CompletableDeferred<Unit>()
        var refreshes = 0
        run(flow {
            emit(CommandResult("test", 1, true, "", JobType.STANDALONE, "", partial = true))
            gate.await()
            emit(CommandResult("test", 1, true, "", JobType.STANDALONE, "", partial = true))
        }) { refreshes++ }
        runCurrent()
        assertEquals(0, refreshes)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, refreshes)
    }

    @Test fun `failed receipts and exceptions also refresh changed environment`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        createViewModel(TestDispatchers(testScheduler))
        var refreshes = 0
        run(flowOf(CommandResult("test", 1, false, "", JobType.STANDALONE, ""))) { refreshes++ }
        runCurrent()
        assertEquals(1, refreshes)
        run(flow { throw IllegalStateException("command failed") }) { refreshes++ }
        runCurrent()
        assertEquals(2, refreshes)
    }

    @Test fun `cancelled invocations do not publish a completed refresh`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        createViewModel(TestDispatchers(testScheduler))
        var refreshes = 0
        run(flow { throw CancellationException("cancelled") }) { refreshes++ }
        runCurrent()
        assertEquals(0, refreshes)
    }
}
