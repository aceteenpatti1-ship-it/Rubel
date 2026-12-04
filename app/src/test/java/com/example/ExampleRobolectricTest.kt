package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiStudioMode
import com.example.ai.AiWorkspaceStore
import com.example.ai.BrowserAgentDomBridge
import com.example.ai.ensureFirebaseAppInitialized
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("PopUp", appName)
  }

  @Test
  fun `firebase app initializes from context and helper`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = ensureFirebaseAppInitialized(context)
    assertNotNull("ensureFirebaseAppInitialized should return a FirebaseApp", app)
    assertTrue("FirebaseApp.getApps should not be empty", FirebaseApp.getApps(context).isNotEmpty())

    assertTrue(context.getString(R.string.popup_firebase_app_id).isNotBlank())
    assertTrue(context.getString(R.string.popup_firebase_api_key).isNotBlank())
    assertTrue(context.getString(R.string.recaptcha_site_key).isNotBlank())
  }

  @Test
  fun `workspace store persists ai studio and browser agent modes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = AiWorkspaceStore(context)
    store.saveMode(AiStudioMode.BROWSER_AGENT)
    assertEquals(AiStudioMode.BROWSER_AGENT, store.loadMode())
    store.saveMode(AiStudioMode.ASSISTANT)
    assertEquals(AiStudioMode.ASSISTANT, store.loadMode())
  }

  @Test
  fun `browser agent dom bridge builds valid scripts`() {
    val observe = BrowserAgentDomBridge.buildObserveDomScript()
    assertTrue(observe.contains("data-popup-agent-id"))
    assertTrue(observe.contains("detectedEmails"))
    assertTrue(observe.contains("iframe"))
    val typeScript = BrowserAgentDomBridge.buildTypeElementScript(3, "hello \"world\"", true)
    assertTrue(typeScript.contains("data-popup-agent-id"))
    assertTrue(typeScript.contains("requestSubmit"))
    val selectScript = BrowserAgentDomBridge.buildSelectOptionScript(2, "January")
    assertTrue(selectScript.contains("selectedIndex"))
    val keyScript = BrowserAgentDomBridge.buildPressKeyScript("Enter")
    assertTrue(keyScript.contains("KeyboardEvent"))
  }

  @Test
  fun `browser agent state defaults to unlimited steps`() {
    val state = com.example.ai.BrowserAgentRunState()
    assertEquals(0, state.maxSteps)
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "SWITCH_TAB" })
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "SAVE_MEMORY" })
  }
}
