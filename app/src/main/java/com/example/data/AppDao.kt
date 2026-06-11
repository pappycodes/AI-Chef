package com.example.data

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- Pantry Items ---
    @Query("SELECT * FROM pantry_items ORDER BY id DESC")
    fun getAllPantryItems(): Flow<List<PantryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPantryItem(item: PantryItem)

    @Delete
    suspend fun deletePantryItem(item: PantryItem)

    @Query("DELETE FROM pantry_items")
    suspend fun clearPantry()


    // --- Meal Plans ---
    @Query("SELECT * FROM meal_plans ORDER BY dateString ASC")
    fun getAllMealPlans(): Flow<List<MealPlan>>

    @Query("SELECT * FROM meal_plans WHERE dateString = :dateString")
    fun getMealPlansForDate(dateString: String): Flow<List<MealPlan>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMealPlan(plan: MealPlan)

    @Delete
    suspend fun deleteMealPlan(plan: MealPlan)

    @Query("DELETE FROM meal_plans WHERE id = :id")
    suspend fun deleteMealPlanById(id: Int)


    // --- Nutrition Logs ---
    @Query("SELECT * FROM nutrition_logs ORDER BY dateString DESC, timestamp DESC")
    fun getAllNutritionLogs(): Flow<List<NutritionLog>>

    @Query("SELECT * FROM nutrition_logs WHERE dateString = :dateString")
    fun getNutritionLogsForDate(dateString: String): Flow<List<NutritionLog>>

    @Query("SELECT SUM(calories) FROM nutrition_logs WHERE dateString = :dateStr")
    fun getTotalCaloriesForDate(dateStr: String): Flow<Int?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNutritionLog(log: NutritionLog)

    @Delete
    suspend fun deleteNutritionLog(log: NutritionLog)

    @Query("DELETE FROM nutrition_logs")
    suspend fun clearNutritionLogs()


    // --- Grocery Items ---
    @Query("SELECT * FROM grocery_items ORDER BY isPurchased ASC, id DESC")
    fun getAllGroceryItems(): Flow<List<GroceryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroceryItem(item: GroceryItem)

    @Update
    suspend fun updateGroceryItem(item: GroceryItem)

    @Delete
    suspend fun deleteGroceryItem(item: GroceryItem)

    @Query("DELETE FROM grocery_items WHERE isPurchased = 1")
    suspend fun clearPurchasedGroceryItems()

    @Query("DELETE FROM grocery_items")
    suspend fun clearAllGroceryItems()


    // --- Saved Recipes ---
    @Query("SELECT * FROM saved_recipes ORDER BY timestamp DESC")
    fun getAllSavedRecipes(): Flow<List<SavedRecipe>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedRecipe(recipe: SavedRecipe): Long

    @Delete
    suspend fun deleteSavedRecipe(recipe: SavedRecipe)

    @Query("UPDATE saved_recipes SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateSavedRecipeFavorite(id: Int, isFavorite: Boolean)

    // --- Family Members ---
    @Query("SELECT * FROM family_members ORDER BY name ASC")
    fun getAllFamilyMembers(): Flow<List<FamilyMember>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFamilyMember(member: FamilyMember)

    @Delete
    suspend fun deleteFamilyMember(member: FamilyMember)

    @Query("DELETE FROM family_members")
    suspend fun clearFamilyMembers()

    // --- User Profile ---
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun getUserProfile(): Flow<UserProfile?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserProfile(profile: UserProfile)

    @Query("DELETE FROM user_profile WHERE id = 1")
    suspend fun deleteUserProfile()
}
