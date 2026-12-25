package com.example

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.Chat
import com.example.data.DirectoryEntry
import com.example.data.UiState
import com.example.ui.screens.ChatsScreen
import com.example.ui.theme.CallifyTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifyStartupTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:912760689869:android:36acd7c3b1c165ce998584")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .setProjectId("next-6ffe8")
                    .build()
            )
        }
    }

    @Test
    fun `MainActivity launches splash and transitions to AuthScreen without crashing`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Connect Beyond Limits").assertIsDisplayed()
            composeTestRule.onNodeWithText("Loading your world...").assertIsDisplayed()

            Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(1600L, TimeUnit.MILLISECONDS)
            composeTestRule.mainClock.advanceTimeBy(1600L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
            composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        }
    }

    @Test
    fun `ChatsScreen renders authenticated chats list without crashing`() {
        ActivityScenario.launch(androidx.activity.ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    CallifyTheme(
                        themeMode = "dark",
                        appTheme = "emerald",
                        fontSize = "normal",
                        language = "en"
                    ) {
                        ChatsScreen(
                            currentUserId = "uid_me",
                            selfName = "Me",
                            chatsState = UiState.Success(
                                listOf(
                                    Chat(
                                        id = "chat_1",
                                        chatType = "direct",
                                        title = "Friend",
                                        memberUids = listOf("uid_me", "uid_peer"),
                                        lastMessageText = "Hello!",
                                        lastMessageSenderId = "uid_peer"
                                    )
                                )
                            ),
                            directoryState = UiState.Success(
                                listOf(
                                    DirectoryEntry(
                                        id = "uid_peer",
                                        userId = "uid_peer",
                                        displayName = "Friend",
                                        presence = "online"
                                    )
                                )
                            ),
                            allowNewGroups = true,
                            onOpenChat = {},
                            onStartDirectChat = {},
                            onCreateGroup = { _, _, _ -> }
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Friend").assertIsDisplayed()
            composeTestRule.onNodeWithText("Hello!").assertIsDisplayed()
        }
    }
}
