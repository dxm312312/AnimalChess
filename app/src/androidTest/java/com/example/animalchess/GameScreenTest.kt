package com.example.animalchess

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class GameScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun difficultyButtonsDisplayed() {
        composeRule.onNodeWithText("儿童模式").assertIsDisplayed()
        composeRule.onNodeWithText("青少年模式").assertIsDisplayed()
        composeRule.onNodeWithText("成人模式").assertIsDisplayed()
    }
}

