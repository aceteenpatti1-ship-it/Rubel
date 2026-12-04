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
  fun `browser agent dom bridge builds valid scripts with shadow dom and rects`() {
    val observe = BrowserAgentDomBridge.buildObserveDomScript()
    assertTrue(observe.contains("data-popup-agent-id"))
    assertTrue(observe.contains("detectedEmails"))
    assertTrue(observe.contains("collectTextWithShadow"))
    assertTrue(observe.contains("visible"))
    assertTrue(observe.contains("iframe"))
    assertTrue(observe.contains("shadowRoot"))
    assertTrue(observe.contains("viewportWidth"))
    val typeScript = BrowserAgentDomBridge.buildTypeElementScript(3, "hello \"world\"", true)
    assertTrue(typeScript.contains("data-popup-agent-id"))
    assertTrue(typeScript.contains("requestSubmit"))
    val selectScript = BrowserAgentDomBridge.buildSelectOptionScript(2, "January")
    assertTrue(selectScript.contains("selectedIndex"))
    val keyScript = BrowserAgentDomBridge.buildPressKeyScript("Enter")
    assertTrue(keyScript.contains("KeyboardEvent"))
  }

  @Test
  fun `browser agent state defaults to unlimited steps and supports multi-action chaining and http tool`() {
    val state = com.example.ai.BrowserAgentRunState()
    assertEquals(0, state.maxSteps)
    assertEquals("", state.activePlan)
    assertEquals("", state.customInstructions)
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "SWITCH_TAB" })
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "SAVE_MEMORY" })
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "CLICK_COORDINATE" })
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "HTTP_REQUEST" })
    assertTrue(com.example.ai.BrowserAgentActionType.entries.any { it.name == "RUN_APP_STEP" })
    assertTrue(com.example.ai.AiActionType.entries.any { it.name == "LAUNCH_BROWSER_AGENT" })
    assertTrue(com.example.ai.AiActionType.entries.any { it.name == "SET_USER_MEMORY" })

    val action1 = com.example.ai.BrowserAgentAction(
      actionType = com.example.ai.BrowserAgentActionType.TYPE_TEXT,
      intArg = 2,
      arg1 = "alice@mail.tm"
    )
    val action2 = com.example.ai.BrowserAgentAction(
      actionType = com.example.ai.BrowserAgentActionType.SAVE_MEMORY,
      arg1 = "email",
      arg2 = "alice@mail.tm"
    )
    val decision = com.example.ai.BrowserAgentDecision(
      thought = "Fill form and remember email",
      plan = "1. Fill email\n2. Save memory",
      actions = listOf(action1, action2)
    )
    assertEquals(2, decision.actions.size)
    assertEquals(com.example.ai.BrowserAgentActionType.TYPE_TEXT, decision.primaryAction.actionType)

    val httpError = kotlinx.coroutines.runBlocking {
      com.example.ai.AgentHttpTool.execute("ftp://bad")
    }
    assertEquals(false, httpError.ok)
    assertTrue(httpError.error.isNotBlank())
  }

  @Test
  fun `workspace store persists partner custom instructions and agent working memory`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = AiWorkspaceStore(context)

    store.saveCustomInstructions("Always reply in Banglish and prefer mail.tm")
    assertEquals("Always reply in Banglish and prefer mail.tm", store.loadCustomInstructions())

    val savedMem = linkedMapOf(
      "tempmail" to "test_user@mail.tm",
      "preferred_profile" to "iPhone 16 Pro"
    )
    store.saveAgentMemory(savedMem)
    val loadedMem = store.loadAgentMemory()
    assertEquals("test_user@mail.tm", loadedMem["tempmail"])
    assertEquals("iPhone 16 Pro", loadedMem["preferred_profile"])
  }

  @Test
  fun `browser vision annotator draws bounding overlays onto webview bitmap`() {
    val source = android.graphics.Bitmap.createBitmap(200, 400, android.graphics.Bitmap.Config.ARGB_8888)
    source.eraseColor(android.graphics.Color.WHITE)
    val domJson = """
      {
        "viewportWidth": 400,
        "viewportHeight": 800,
        "elements": [
          { "i": 0, "tag": "button", "rect": [40, 100, 360, 180], "text": "Continue" }
        ]
      }
    """.trimIndent()

    val annotated = com.example.ai.BrowserVisionAnnotator.annotateBitmap(source, domJson)
    assertEquals(200, annotated.width)
    assertEquals(400, annotated.height)
    // Scaled box left is at x=20, top=50 -> overlay stroke/badge should alter pixels from pure white
    var hasColoredPixel = false
    for (y in 35..95) {
      for (x in 15..185) {
        if (annotated.getPixel(x, y) != android.graphics.Color.WHITE) {
          hasColoredPixel = true
          break
        }
      }
      if (hasColoredPixel) break
    }
    assertTrue("Expected Set-of-Mark overlay to draw colored pixels onto annotated bitmap", hasColoredPixel)
    if (annotated !== source) source.recycle()
    annotated.recycle()
  }
}
