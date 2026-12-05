package com.example.ui.components

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppMessageTest {

    @Test
    fun toggleMessagesAreNeverShown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val controller = AppMessageController(TestScope(dispatcher))

        controller.show(MessageType.TOGGLE, "Dark reading mode enabled")
        advanceTimeBy(10)
        runCurrent()

        assertNull(controller.current.value)
    }

    @Test
    fun infoMessageAutoDismissesAfterVisibleDuration() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val controller = AppMessageController(TestScope(dispatcher))

        controller.show(MessageType.INFO, "Saved copy")
        runCurrent()
        assertEquals("Saved copy", controller.current.value?.text)

        advanceTimeBy(AppMessageController.INFO_VISIBLE_DURATION_MS - 10)
        runCurrent()
        assertEquals("Saved copy", controller.current.value?.text)

        advanceTimeBy(20)
        runCurrent()
        assertNull(controller.current.value)
    }

    @Test
    fun newMessageReplacesAndCancelsPreviousTimer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val controller = AppMessageController(TestScope(dispatcher))

        controller.show(MessageType.INFO, "First message")
        runCurrent()
        advanceTimeBy(200)
        runCurrent()

        controller.show(MessageType.INFO, "Second message")
        runCurrent()
        assertEquals("Second message", controller.current.value?.text)

        // Past first message expiry (300ms), second message must remain visible
        advanceTimeBy(200)
        runCurrent()
        assertEquals("Second message", controller.current.value?.text)

        // Past second message expiry
        advanceTimeBy(150)
        runCurrent()
        assertNull(controller.current.value)
    }

    @Test
    fun errorMessageStaysLongerThanInfoAndActionInvokesCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val controller = AppMessageController(TestScope(dispatcher))

        controller.show(MessageType.ERROR, "Unable to open file")
        runCurrent()
        advanceTimeBy(1000)
        runCurrent()
        assertEquals("Unable to open file", controller.current.value?.text)

        advanceTimeBy(AppMessageController.ERROR_DURATION_MS)
        runCurrent()
        assertNull(controller.current.value)

        var invoked = false
        controller.show(MessageType.ACTION, "Removed item", actionLabel = "Undo") {
            invoked = true
        }
        runCurrent()
        controller.triggerAction()
        assertEquals(true, invoked)
        assertNull(controller.current.value)
    }
}
