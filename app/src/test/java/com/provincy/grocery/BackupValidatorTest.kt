package com.provincy.grocery

import com.provincy.grocery.core.common.UnitFamily
import com.provincy.grocery.data.backup.BackupData
import com.provincy.grocery.data.backup.BackupFile
import com.provincy.grocery.data.backup.BackupValidator
import com.provincy.grocery.data.local.CookingAllocation
import com.provincy.grocery.data.local.CookingIngredient
import com.provincy.grocery.data.local.CookingSession
import com.provincy.grocery.data.local.GroceryCategory
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidatorTest {
    private val category = GroceryCategory(id = 1, name = "Grains")
    private val item = T.item(1, "Rice")
    private val batch = T.batch(1, 1, 500, original = 1000)

    private fun file(data: BackupData = BackupData(categories = listOf(category), items = listOf(item), batches = listOf(batch)), version: Int = 1, format: String = BackupFile.FORMAT) =
        BackupFile(format = format, version = version, schemaVersion = 1, createdAt = 0, appVersion = "1.0.0", settings = emptyMap(), data = data)

    @Test fun acceptsAConsistentBackup() = assertNull(BackupValidator.validate(file()))

    @Test fun acceptsAnEmptyBackup() = assertNull(BackupValidator.validate(file(BackupData())))

    @Test fun rejectsForeignFiles() = assertNotNull(BackupValidator.validate(file(format = "something-else")))

    @Test fun rejectsNewerVersions() {
        val msg = BackupValidator.validate(file(version = BackupFile.CURRENT_VERSION + 1))
        assertTrue(msg!!.contains("newer"))
    }

    @Test fun rejectsVersionZero() = assertNotNull(BackupValidator.validate(file(version = 0)))

    @Test fun rejectsDuplicateIds() {
        val d = BackupData(categories = listOf(category), items = listOf(item, item), batches = listOf(batch))
        assertTrue(BackupValidator.validate(file(d))!!.contains("duplicate"))
    }

    @Test fun rejectsBatchesWithoutAnItem() {
        val d = BackupData(categories = listOf(category), items = listOf(item), batches = listOf(T.batch(2, 99, 100)))
        assertNotNull(BackupValidator.validate(file(d)))
    }

    @Test fun rejectsItemsWithoutACategory() {
        val d = BackupData(categories = emptyList(), items = listOf(item))
        assertNotNull(BackupValidator.validate(file(d)))
    }

    @Test fun rejectsImpossibleQuantities() {
        val negative = BackupData(categories = listOf(category), items = listOf(item), batches = listOf(T.batch(1, 1, -5, original = 100)))
        assertNotNull(BackupValidator.validate(file(negative)))
        val overfull = BackupData(categories = listOf(category), items = listOf(item), batches = listOf(T.batch(1, 1, 200, original = 100)))
        assertNotNull(BackupValidator.validate(file(overfull)))
    }

    @Test fun rejectsBrokenAllocations() {
        val session = CookingSession(id = 1, title = "Dal", servings = 2)
        val ing = CookingIngredient(id = 1, sessionId = 1, itemId = 1, name = "Rice", family = UnitFamily.MASS, requestedMilli = 100, usedMilli = 100)
        val badAlloc = CookingAllocation(id = 1, ingredientId = 1, batchId = 42, itemId = 1, milli = 100)
        val d = BackupData(
            categories = listOf(category), items = listOf(item), batches = listOf(batch),
            sessions = listOf(session), cookingIngredients = listOf(ing), allocations = listOf(badAlloc)
        )
        assertNotNull(BackupValidator.validate(file(d)))
        assertNull(BackupValidator.validate(file(d.copy(allocations = listOf(badAlloc.copy(batchId = 1))))))
    }
}
