package com.kkgosu.reasoned

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kkgosu.reasoned.fragments.RuntimeSessionFragment
import com.kkgosu.reasoned.model.LessonDisplayItem.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** An offline learner journey, not standalone widget/style assertions. */
@RunWith(AndroidJUnit4::class)
class ClarificationJourneyTest {
    private val app get() = ApplicationProvider.getApplicationContext<ReasonedApplication>()
    private fun settle() = InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(500, 5000)
    private fun texts(view: View): List<String> = buildList {
        if (view is TextView) add(view.text.toString())
        if (view is ViewGroup) for (i in 0 until view.childCount) addAll(texts(view.getChildAt(i)))
    }

    @Test
    fun clarifyAnExplanationRestoreADraftAndReturnWithoutAnsweringTheLesson() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.showFragmentClearingBackStack(RuntimeSessionFragment().apply {
                    arguments = Bundle().apply { putBoolean("sample", true) }
                })
            }
            settle()
            val lesson = app.sampleLesson()
            val before = lesson.session()
            val calls = lesson.requests
            val anchor = before.items.first { it.role == Role.PROSE }
            val position = before.displayItems.indexOfFirst { it.id == anchor.id }
            scenario.onActivity { it.findViewById<RecyclerView>(R.id.lesson_list).scrollToPosition(position) }
            settle()
            scenario.onActivity { activity ->
                val holder = activity.findViewById<RecyclerView>(R.id.lesson_list).findViewHolderForAdapterPosition(position)!!
                holder.itemView.findViewById<View>(R.id.side_clarify).performClick()
            }
            runBlocking {
                withTimeout(5000) {
                    var ready = false
                    while (!ready) {
                        scenario.onActivity { activity ->
                            ready = activity.findViewById<EditText>(R.id.side_composer)?.isShown == true
                        }
                        if (!ready) delay(20)
                    }
                }
            }
            assertEquals(calls, lesson.requests) // Merely opening never asks a provider.
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.side_composer).setText("What does local rate mean?")
                activity.findViewById<View>(R.id.side_send).performClick()
            }
            settle()
            scenario.onActivity { activity ->
                assertTrue(texts(activity.findViewById(R.id.side_transcript)).any { it.contains("Offline authored clarification") })
                activity.findViewById<EditText>(R.id.side_composer).setText("My unsent follow-up")
            }
            settle()
            scenario.recreate()
            settle()
            scenario.onActivity { activity ->
                assertEquals("My unsent follow-up", activity.findViewById<EditText>(R.id.side_composer).text.toString())
                activity.onBackPressed()
            }
            settle()
            val after = lesson.session()
            assertEquals(calls + 1, lesson.requests)
            assertEquals(before.nativeRecord!!.raw, after.nativeRecord!!.raw)
            assertEquals(before.question, after.question)
            assertEquals(before.answers, after.answers)
            assertEquals(before.phase, after.phase)
            assertTrue(after.sideChats.single().messages.none { it.shared })
            assertEquals("My unsent follow-up", after.sideChats.single().draft)
        }
    }
}
