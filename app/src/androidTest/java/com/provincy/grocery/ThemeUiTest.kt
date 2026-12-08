package com.provincy.grocery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.provincy.grocery.core.ui.KitchenMateTheme
import com.provincy.grocery.core.ui.StatusLabel
import com.provincy.grocery.data.repository.ThemeMode
import com.provincy.grocery.domain.inventory.StockStatus
import org.junit.Rule
import org.junit.Test

class ThemeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun everyThemeRendersEveryStockStatus() {
        for (mode in ThemeMode.entries) {
            compose.setContent { KitchenMateTheme(mode) { androidx.compose.foundation.layout.Column { StockStatus.entries.forEach { StatusLabel(it) } } } }
            StockStatus.entries.forEach { compose.onNodeWithText(it.label).assertIsDisplayed() }
        }
    }
}
