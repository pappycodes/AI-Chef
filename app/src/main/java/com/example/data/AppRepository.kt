package com.example.data

import android.graphics.Bitmap
import com.example.data.model.*
import com.example.network.GeminiClient
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.*

// Recipe JSON class for parsing
data class GeneratedRecipeJson(
    val title: String,
    val description: String,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val servings: Int,
    val calories: Int,
    val proteinG: Float,
    val carbsG: Float,
    val fatG: Float,
    val ingredients: List<String>,
    val instructions: List<String>
)

// Meal Plan JSON wrapper for parsing
data class GeneratedMealPlanItemJson(
    val day: String,
    val breakfast: MealDetailJson,
    val lunch: MealDetailJson,
    val dinner: MealDetailJson
)

data class MealDetailJson(
    val title: String,
    val ingredients: String,
    val instructions: String
)

class AppRepository(private val appDao: AppDao) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    // --- Flows ---
    val allPantryItems: Flow<List<PantryItem>> = appDao.getAllPantryItems()
    val allMealPlans: Flow<List<MealPlan>> = appDao.getAllMealPlans()
    val allNutritionLogs: Flow<List<NutritionLog>> = appDao.getAllNutritionLogs()
    val allGroceryItems: Flow<List<GroceryItem>> = appDao.getAllGroceryItems()
    val allSavedRecipes: Flow<List<SavedRecipe>> = appDao.getAllSavedRecipes()
    val allFamilyMembers: Flow<List<FamilyMember>> = appDao.getAllFamilyMembers()
    val userProfile: Flow<UserProfile?> = appDao.getUserProfile()

    fun getMealPlansForDate(dateString: String): Flow<List<MealPlan>> =
        appDao.getMealPlansForDate(dateString)

    fun getNutritionLogsForDate(dateString: String): Flow<List<NutritionLog>> =
        appDao.getNutritionLogsForDate(dateString)

    fun getTotalCaloriesForDate(dateString: String): Flow<Int?> =
        appDao.getTotalCaloriesForDate(dateString)

    // --- Pantry operations ---
    suspend fun insertPantryItem(item: PantryItem) = appDao.insertPantryItem(item)
    suspend fun deletePantryItem(item: PantryItem) = appDao.deletePantryItem(item)
    suspend fun clearPantry() = appDao.clearPantry()

    // --- Meal Plan operations ---
    suspend fun insertMealPlan(plan: MealPlan) = appDao.insertMealPlan(plan)
    suspend fun deleteMealPlan(plan: MealPlan) = appDao.deleteMealPlan(plan)
    suspend fun deleteMealPlanById(id: Int) = appDao.deleteMealPlanById(id)

    // --- Nutrition operations ---
    suspend fun insertNutritionLog(log: NutritionLog) = appDao.insertNutritionLog(log)
    suspend fun deleteNutritionLog(log: NutritionLog) = appDao.deleteNutritionLog(log)
    suspend fun clearNutritionLogs() = appDao.clearNutritionLogs()

    // --- Grocery operations ---
    suspend fun insertGroceryItem(item: GroceryItem) = appDao.insertGroceryItem(item)
    suspend fun updateGroceryItem(item: GroceryItem) = appDao.updateGroceryItem(item)
    suspend fun deleteGroceryItem(item: GroceryItem) = appDao.deleteGroceryItem(item)
    suspend fun clearPurchasedGroceryItems() = appDao.clearPurchasedGroceryItems()
    suspend fun clearAllGroceryItems() = appDao.clearAllGroceryItems()

    // --- Saved Recipe operations ---
    suspend fun insertSavedRecipe(recipe: SavedRecipe): Long = appDao.insertSavedRecipe(recipe)
    suspend fun deleteSavedRecipe(recipe: SavedRecipe) = appDao.deleteSavedRecipe(recipe)
    suspend fun updateSavedRecipeFavorite(id: Int, isFavorite: Boolean) =
        appDao.updateSavedRecipeFavorite(id, isFavorite)
        
    // --- Family Member operations ---
    suspend fun insertFamilyMember(member: FamilyMember) = appDao.insertFamilyMember(member)
    suspend fun deleteFamilyMember(member: FamilyMember) = appDao.deleteFamilyMember(member)
    suspend fun clearFamilyMembers() = appDao.clearFamilyMembers()

    // --- User Profile operations ---
    suspend fun insertUserProfile(profile: UserProfile) = appDao.insertUserProfile(profile)
    suspend fun deleteUserProfile() = appDao.deleteUserProfile()


    // --- AI Operations via GeminiClient ---

    /**
     * Generate dynamic recipe based on ingredients text list and optional picture.
     */
    suspend fun generateRecipeFromAI(
        pantryItems: List<PantryItem>,
        additionalPrompt: String,
        bitmap: Bitmap?
    ): GeneratedRecipeJson? {
        val pantryListString = pantryItems.joinToString(", ") { "${it.name} (${it.quantity})" }
        val prompt = """
            Create a custom, culinary recipe based on these ingredients currently available in my pantry:
            $pantryListString.
            
            Additional preferences or restriction requirements: $additionalPrompt
            
            If a picture is scanned, also look at the image which displays available kitchen status or ingredients, and consider its visual contents as additions or suggestions to include.
            
            Return ONLY a valid JSON object matching this exact schema:
            {
              "title": "Creative Recipe Name",
              "description": "Appealing 1-2 sentence description",
              "prepTimeMinutes": 15,
              "cookTimeMinutes": 25,
              "servings": 4,
              "calories": 420,
              "proteinG": 18.5,
              "carbsG": 45.0,
              "fatG": 10.2,
              "ingredients": [
                "1 cup of Available Ingredient",
                "2 tablespoons of Second Item",
                "salt and pepper to taste"
              ],
              "instructions": [
                "Preheat oven or prepare cooking pan",
                "Mix the main ingredients together in a clean bowl",
                "Cook on medium high for 15 minutes",
                "Serve warm and enjoy!"
              ]
            }
            Do not include any extra introductory or concluding conversational text. Return only the JSON content.
        """.trimIndent()

        val systemInstruction = "You are a professional Michelin-star culinary chef AI that creates elegant, perfectly portioned, healthy recipes in JSON format based on specific, local household ingredients."

        val jsonResponse = GeminiClient.askGemini(
            prompt = prompt,
            systemInstruction = systemInstruction,
            bitmap = bitmap,
            forceJson = true
        ) ?: return null

        return try {
            val cleaned = cleanJson(jsonResponse)
            val adapter = moshi.adapter(GeneratedRecipeJson::class.java)
            adapter.fromJson(cleaned)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun cleanJson(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```json", ignoreCase = true)) {
            cleaned = cleaned.substring(7)
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3)
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length - 3)
        }
        return cleaned.trim()
    }

    /**
     * Generate a meal plan schedule
     */
    suspend fun generateMealPlanFromAI(
        dietaryRestrictions: String,
        userPreferences: String,
        additionalInfo: String
    ): List<GeneratedMealPlanItemJson>? {
        val prompt = """
            Create a customized weekly meal plan structure (7 days) taking into account:
            - Dietary Restrictions / Preferences: $dietaryRestrictions
            - User Preferences: $userPreferences
            - Custom details: $additionalInfo
            
            Provide details for Breakfast, Lunch, and Dinner for each of the 7 days of the week starting with Monday.
            
            Return ONLY a valid JSON array of objects, with each object in the array matching this schema:
            {
              "day": "Monday",
              "breakfast": {
                "title": "Option 1 breakfast title",
                "ingredients": "Ingredient A, Ingredient B, Ingredient C",
                "instructions": "Briefly describe prep steps"
              },
              "lunch": {
                "title": "Option 2 lunch title",
                "ingredients": "Ingredient D, Ingredient E",
                "instructions": "Briefly describe prep steps"
              },
              "dinner": {
                "title": "Option 3 dinner title",
                "ingredients": "Ingredient F, Ingredient G",
                "instructions": "Briefly describe prep steps"
              }
            }
            Do not include any extra markdown formatting or text surrounding the JSON content. Return only the JSON block.
        """.trimIndent()

        val systemInstruction = "You are an expert nutritional coach, dietitian and custom chef AI specializing in customized meal planning."

        val jsonResponse = GeminiClient.askGemini(
            prompt = prompt,
            systemInstruction = systemInstruction,
            forceJson = true
        ) ?: return null

        return try {
            val cleaned = cleanJson(jsonResponse)
            val type = Types.newParameterizedType(List::class.java, GeneratedMealPlanItemJson::class.java)
            val adapter = moshi.adapter<List<GeneratedMealPlanItemJson>>(type)
            adapter.fromJson(cleaned)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Fetch custom ingredient substitutions using Gemini API
     */
    suspend fun getIngredientSubstitutionsFromAI(
        recipeTitle: String,
        ingredients: List<String>,
        dietaryRestrictions: String,
        missingIngredients: List<String>
    ): String? {
        val ingredientLines = ingredients.joinToString("\n")
        val missingLines = if (missingIngredients.isEmpty()) "None" else missingIngredients.joinToString(", ")
        val restrictionText = if (dietaryRestrictions.isBlank()) "None specified" else dietaryRestrictions

        val prompt = """
            We are cooking the recipe "$recipeTitle". Here are the full ingredients listed in the recipe:
            ${ingredientLines}
            
            We need your expert help to find custom ingredient substitutions or replacements based on the following:
            1. Dietary Restrictions/Allergies: $restrictionText
            2. Ingredients currently missing from our pantry inventory: $missingLines
            
            For each relevant ingredient from the recipe (specifically those missing or violating restrictions, or other key common items with great substitutes):
            - First line: List the original ingredient (e.g., "**Butter**" or "**Wheat Flour**")
            - Second line: Suggest 1 or 2 excellent alternative replacements
            - Third line: Give a brief 1-sentence tip on how it affects the texture or taste, and how to adjust.
            
            Keep your response incredibly clean, well-spaced, encouraging, and formatted with bold points. Avoid conversational filler at the start or end. Start directly with the substitutions.
        """.trimIndent()

        val systemInstruction = "You are a professional Michelin-star private chef and nutritional consultant who helps families easily adapt recipes for food allergies, dietary choices, and missing ingredients."

        return GeminiClient.askGemini(
            prompt = prompt,
            systemInstruction = systemInstruction,
            forceJson = false
        )
    }
}
