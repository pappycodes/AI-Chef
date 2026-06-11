package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.data.GeneratedMealPlanItemJson
import com.example.data.GeneratedRecipeJson
import com.example.data.model.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

sealed class RecipeUiState {
    object Idle : RecipeUiState()
    object Loading : RecipeUiState()
    data class Success(val recipe: GeneratedRecipeJson) : RecipeUiState()
    data class Error(val message: String) : RecipeUiState()
}

sealed class MealPlanUiState {
    object Idle : MealPlanUiState()
    object Loading : MealPlanUiState()
    data class Success(val days: List<GeneratedMealPlanItemJson>) : MealPlanUiState()
    data class Error(val message: String) : MealPlanUiState()
}

sealed class SubstitutionUiState {
    object Idle : SubstitutionUiState()
    object Loading : SubstitutionUiState()
    data class Success(val suggestions: String) : SubstitutionUiState()
    data class Error(val message: String) : SubstitutionUiState()
}

class PantryChefViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val repository: AppRepository
    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false

    // --- State Observables ---
    val pantryItems: StateFlow<List<PantryItem>>
    val savedRecipes: StateFlow<List<SavedRecipe>>
    val mealPlans: StateFlow<List<MealPlan>>
    val nutritionLogs: StateFlow<List<NutritionLog>>
    val groceryItems: StateFlow<List<GroceryItem>>
    val familyMembers: StateFlow<List<FamilyMember>>
    val userProfile: StateFlow<UserProfile?>

    // Active state
    private val _recipeUiState = MutableStateFlow<RecipeUiState>(RecipeUiState.Idle)
    val recipeUiState: StateFlow<RecipeUiState> = _recipeUiState.asStateFlow()

    private val _mealPlanUiState = MutableStateFlow<MealPlanUiState>(MealPlanUiState.Idle)
    val mealPlanUiState: StateFlow<MealPlanUiState> = _mealPlanUiState.asStateFlow()

    private val _substitutionState = MutableStateFlow<SubstitutionUiState>(SubstitutionUiState.Idle)
    val substitutionState: StateFlow<SubstitutionUiState> = _substitutionState.asStateFlow()

    // Cooking view assistant state
    private val _activeCookingRecipe = MutableStateFlow<SavedRecipe?>(null)
    val activeCookingRecipe: StateFlow<SavedRecipe?> = _activeCookingRecipe.asStateFlow()

    private val _activeStepIndex = MutableStateFlow(0)
    val activeStepIndex: StateFlow<Int> = _activeStepIndex.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow("Voice commands: 'next', 'previous', 'repeat', 'read'")
    val voiceStatusMessage: StateFlow<String> = _voiceStatusMessage.asStateFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = AppRepository(database.dao())

        pantryItems = repository.allPantryItems.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        savedRecipes = repository.allSavedRecipes.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        mealPlans = repository.allMealPlans.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        nutritionLogs = repository.allNutritionLogs.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        groceryItems = repository.allGroceryItems.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        familyMembers = repository.allFamilyMembers.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        userProfile = repository.userProfile.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), null
        )

        // Initialize Text-To-Speech
        try {
            tts = TextToSpeech(application, this)
        } catch (e: Exception) {
            Log.e("PantryChefViewModel", "Could not initialize TTS: ${e.message}")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            isTtsInitialized = true
        } else {
            Log.e("PantryChefViewModel", "TTS initialization failed")
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.e("PantryChefViewModel", "Error shutting down TTS: ${e.message}")
        }
    }

    // Speak aloud helper
    fun speak(text: String) {
        if (isTtsInitialized) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "PantryChefStep")
        }
    }

    // --- Profile actions ---
    fun saveUserProfile(profile: UserProfile) {
        viewModelScope.launch {
            repository.insertUserProfile(profile)
        }
    }

    fun deleteUserProfile() {
        viewModelScope.launch {
            repository.deleteUserProfile()
        }
    }

    // --- Pantry actions ---
    fun addPantryItem(name: String, quantity: String, imagePath: String? = null) {
        viewModelScope.launch {
            repository.insertPantryItem(PantryItem(name = name, quantity = quantity, imagePath = imagePath))
        }
    }

    fun deletePantryItem(item: PantryItem) {
        viewModelScope.launch {
            repository.deletePantryItem(item)
        }
    }

    fun clearPantry() {
        viewModelScope.launch {
            repository.clearPantry()
        }
    }

    // --- Saved Recipes ---
    fun insertSavedRecipe(savedRecipe: SavedRecipe) {
        viewModelScope.launch {
            repository.insertSavedRecipe(savedRecipe)
        }
    }

    fun saveGeneratedRecipe(recipe: GeneratedRecipeJson) {
        viewModelScope.launch {
            val saved = SavedRecipe(
                title = recipe.title,
                ingredients = recipe.ingredients.joinToString("\n"),
                instructions = recipe.instructions.joinToString("\n"),
                calories = recipe.calories,
                proteinG = recipe.proteinG,
                carbsG = recipe.carbsG,
                fatG = recipe.fatG
            )
            repository.insertSavedRecipe(saved)
        }
    }

    fun deleteSavedRecipe(recipe: SavedRecipe) {
        viewModelScope.launch {
            repository.deleteSavedRecipe(recipe)
            if (_activeCookingRecipe.value?.id == recipe.id) {
                _activeCookingRecipe.value = null
            }
        }
    }

    fun toggleFavoriteRecipe(recipe: SavedRecipe) {
        viewModelScope.launch {
            repository.updateSavedRecipeFavorite(recipe.id, !recipe.isFavorite)
        }
    }

    // --- Cooking mode actions ---
    fun startCooking(recipe: SavedRecipe) {
        _activeCookingRecipe.value = recipe
        _activeStepIndex.value = 0
        readCurrentStep(recipe, 0)
    }

    fun stopCooking() {
        _activeCookingRecipe.value = null
        tts?.stop()
    }

    fun nextStep() {
        val recipe = _activeCookingRecipe.value ?: return
        val steps = recipe.instructions.split("\n")
        if (_activeStepIndex.value < steps.size - 1) {
            _activeStepIndex.value += 1
            readCurrentStep(recipe, _activeStepIndex.value)
        } else {
            speak("You have reached the final step. Bon appétit!")
            _voiceStatusMessage.value = "Finished cooking!"
        }
    }

    fun previousStep() {
        if (_activeStepIndex.value > 0) {
            _activeStepIndex.value -= 1
            readCurrentStep(_activeCookingRecipe.value ?: return, _activeStepIndex.value)
        }
    }

    fun setActiveStepIndex(index: Int) {
        _activeStepIndex.value = index
    }

    fun repeatStep() {
        val recipe = _activeCookingRecipe.value ?: return
        readCurrentStep(recipe, _activeStepIndex.value)
    }

    private fun readCurrentStep(recipe: SavedRecipe, index: Int) {
        val steps = recipe.instructions.split("\n")
        if (index in steps.indices) {
            val stepText = steps[index]
            _voiceStatusMessage.value = "Reading step ${index + 1}: $stepText"
            speak("Step ${index + 1}: $stepText")
        }
    }

    fun setSpeechRecognitionState(listening: Boolean) {
        _isListening.value = listening
    }

    fun handleVoiceCommand(spokenText: String) {
        val command = spokenText.lowercase(Locale.getDefault())
        Log.d("VoiceAssistant", "Received spoken text: $command")
        _voiceStatusMessage.value = "Heard: \"$command\""

        when {
            command.contains("next") || command.contains("forward") || command.contains("skip") -> {
                viewModelScope.launch { nextStep() }
            }
            command.contains("previous") || command.contains("back") || command.contains("prev") -> {
                viewModelScope.launch { previousStep() }
            }
            command.contains("repeat") || command.contains("again") || command.contains("read") || command.contains("say") -> {
                viewModelScope.launch { repeatStep() }
            }
            command.contains("finish") || command.contains("stop") || command.contains("quit") -> {
                viewModelScope.launch { stopCooking() }
            }
            command.contains("ingredient") || command.contains("details") -> {
                val recipe = _activeCookingRecipe.value
                if (recipe != null) {
                    val list = recipe.ingredients.replace("\n", ", ")
                    speak("The ingredients are: $list")
                    _voiceStatusMessage.value = "Ingredients: $list"
                }
            }
            else -> {
                _voiceStatusMessage.value = "Unrecognized command \"$command\". Try: 'next', 'previous', 'repeat'"
            }
        }
    }


    // --- Recipe Generation ---
    fun generateRecipe(additionalPrompt: String, selectedImage: Bitmap? = null) {
        _recipeUiState.value = RecipeUiState.Loading
        viewModelScope.launch {
            val profile = userProfile.value
            val profileModifiers = if (profile != null) {
                listOfNotNull(
                    if (profile.allergies.isNotBlank()) "ALLERGIES: DO NOT INCLUDE ANY OF THESE INGREDIENTS OR RELATED SUBSTANCES: ${profile.allergies}." else null,
                    if (profile.favouriteIngredients.isNotBlank()) "PREFER INCORPORATING THESE FAVORITE INGREDIENTS: ${profile.favouriteIngredients}." else null,
                    if (profile.favouriteFood.isNotBlank()) "PREFER RECIPES INFLUENCED BY THESE FAVORITES: ${profile.favouriteFood}." else null,
                    "SUITABILITY: Suitable for a ${profile.cookingLevel} cooker."
                ).joinToString(" ")
            } else ""

            val combinedPrompt = if (profileModifiers.isNotBlank()) {
                "$additionalPrompt\n\n(IMPORTANT health and cuisine constraints from user profile: $profileModifiers)"
            } else {
                additionalPrompt
            }

            val response = repository.generateRecipeFromAI(
                pantryItems = pantryItems.value,
                additionalPrompt = combinedPrompt,
                bitmap = selectedImage
            )
            if (response != null) {
                _recipeUiState.value = RecipeUiState.Success(response)
                // Auto-save generated recipes to history!
                val savedId = repository.insertSavedRecipe(
                    SavedRecipe(
                        title = response.title,
                        ingredients = response.ingredients.joinToString("\n"),
                        instructions = response.instructions.joinToString("\n"),
                        calories = response.calories,
                        proteinG = response.proteinG,
                        carbsG = response.carbsG,
                        fatG = response.fatG
                    )
                )
            } else {
                _recipeUiState.value = RecipeUiState.Error("Could not generate recipe. Please verify your GEMINI_API_KEY is configured in AI Studio.")
            }
        }
    }

    fun clearRecipeState() {
        _recipeUiState.value = RecipeUiState.Idle
    }

    // --- Ingredient Substitutions ---
    fun getSubstitutions(
        recipeTitle: String,
        ingredients: List<String>,
        dietaryRestrictions: String,
        missingIngredients: List<String>
    ) {
        _substitutionState.value = SubstitutionUiState.Loading
        viewModelScope.launch {
            val response = repository.getIngredientSubstitutionsFromAI(
                recipeTitle = recipeTitle,
                ingredients = ingredients,
                dietaryRestrictions = dietaryRestrictions,
                missingIngredients = missingIngredients
            )
            if (response != null) {
                _substitutionState.value = SubstitutionUiState.Success(response)
            } else {
                _substitutionState.value = SubstitutionUiState.Error("Could not retrieve AI substitutions. Verify internet connection or GEMINI_API_KEY in AI Studio.")
            }
        }
    }

    fun clearSubstitutionState() {
        _substitutionState.value = SubstitutionUiState.Idle
    }

    // --- Meal Planner ---
    fun generateWeeklyMealPlan(dietaryRestrictions: String, userPreferences: String, additionalInfo: String) {
        _mealPlanUiState.value = MealPlanUiState.Loading
        viewModelScope.launch {
            val profile = userProfile.value
            val resolvedRestrictions = if (profile != null && profile.allergies.isNotBlank()) {
                if (dietaryRestrictions.isBlank()) "Allergies: ${profile.allergies}" else "$dietaryRestrictions, Allergies: ${profile.allergies}"
            } else {
                dietaryRestrictions
            }

            val resolvedPreferences = if (profile != null && (profile.favouriteFood.isNotBlank() || profile.favouriteIngredients.isNotBlank())) {
                var pref = userPreferences
                if (profile.favouriteFood.isNotBlank()) {
                    pref = if (pref.isBlank()) "Favorite foods/cuisines: ${profile.favouriteFood}" else "$pref, Favorite foods/cuisines: ${profile.favouriteFood}"
                }
                if (profile.favouriteIngredients.isNotBlank()) {
                    pref = if (pref.isBlank()) "Favorite ingredients: ${profile.favouriteIngredients}" else "$pref, Favorite ingredients: ${profile.favouriteIngredients}"
                }
                pref
            } else {
                userPreferences
            }

            val itemsList = repository.generateMealPlanFromAI(
                dietaryRestrictions = resolvedRestrictions,
                userPreferences = resolvedPreferences,
                additionalInfo = additionalInfo
            )
            if (itemsList != null) {
                _mealPlanUiState.value = MealPlanUiState.Success(itemsList)
                // Save these meal plans directly into Room database! This keeps them locally persisted.
                // Format of dateString: We can use modern days like "Monday", "Tuesday", etc. or date string formatted.
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val today = Calendar.getInstance()
                
                itemsList.forEachIndexed { index, dayPlan ->
                    val mealCalendar = today.clone() as Calendar
                    // Align plan to day of week offsets or just increment from today
                    mealCalendar.add(Calendar.DAY_OF_YEAR, index)
                    val dateFormatted = sdf.format(mealCalendar.time)

                    // Insert Breakfast
                    repository.insertMealPlan(
                        MealPlan(
                            dateString = dateFormatted,
                            mealType = "Breakfast (${dayPlan.day})",
                            recipeTitle = dayPlan.breakfast.title,
                            recipeIngredients = dayPlan.breakfast.ingredients,
                            recipeInstructions = dayPlan.breakfast.instructions
                        )
                    )
                    // Insert Lunch
                    repository.insertMealPlan(
                        MealPlan(
                            dateString = dateFormatted,
                            mealType = "Lunch (${dayPlan.day})",
                            recipeTitle = dayPlan.lunch.title,
                            recipeIngredients = dayPlan.lunch.ingredients,
                            recipeInstructions = dayPlan.lunch.instructions
                        )
                    )
                    // Insert Dinner
                    repository.insertMealPlan(
                        MealPlan(
                            dateString = dateFormatted,
                            mealType = "Dinner (${dayPlan.day})",
                            recipeTitle = dayPlan.dinner.title,
                            recipeIngredients = dayPlan.dinner.ingredients,
                            recipeInstructions = dayPlan.dinner.instructions
                        )
                    )
                }
            } else {
                _mealPlanUiState.value = MealPlanUiState.Error("Failed to generate meal plan. Please check your credentials.")
            }
        }
    }

    fun deleteMealPlan(mealPlan: MealPlan) {
        viewModelScope.launch {
            repository.deleteMealPlan(mealPlan)
        }
    }

    fun addMealPlan(mealPlan: MealPlan) {
        viewModelScope.launch {
            repository.insertMealPlan(mealPlan)
        }
    }

    fun clearMealPlanState() {
        _mealPlanUiState.value = MealPlanUiState.Idle
    }


    // --- Nutrition Logging ---
    fun logNutrition(mealName: String, calories: Int, protein: Float, carbs: Float, fat: Float) {
        viewModelScope.launch {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val dateStr = sdf.format(Date())
            repository.insertNutritionLog(
                NutritionLog(
                    dateString = dateStr,
                    mealName = mealName,
                    calories = calories,
                    proteinG = protein,
                    carbsG = carbs,
                    fatG = fat
                )
            )
        }
    }

    fun logNutritionForDate(dateString: String, mealName: String, calories: Int, protein: Float, carbs: Float, fat: Float) {
        viewModelScope.launch {
            repository.insertNutritionLog(
                NutritionLog(
                    dateString = dateString,
                    mealName = mealName,
                    calories = calories,
                    proteinG = protein,
                    carbsG = carbs,
                    fatG = fat
                )
            )
        }
    }

    fun deleteNutritionLog(log: NutritionLog) {
        viewModelScope.launch {
            repository.deleteNutritionLog(log)
        }
    }

    fun clearNutritionLogs() {
        viewModelScope.launch {
            repository.clearNutritionLogs()
        }
    }


    // --- Grocery List ---
    fun addGroceryItem(name: String, quantity: String) {
        viewModelScope.launch {
            repository.insertGroceryItem(GroceryItem(name = name, quantity = quantity))
        }
    }

    fun toggleGroceryItemPurchased(item: GroceryItem) {
        viewModelScope.launch {
            repository.updateGroceryItem(item.copy(isPurchased = !item.isPurchased))
        }
    }

    fun deleteGroceryItem(item: GroceryItem) {
        viewModelScope.launch {
            repository.deleteGroceryItem(item)
        }
    }

    fun clearAllGroceryItems() {
        viewModelScope.launch {
            repository.clearAllGroceryItems()
        }
    }

    fun clearOldPurchasedGroceryItems() {
        viewModelScope.launch {
            repository.clearPurchasedGroceryItems()
        }
    }

    // --- Family Member actions ---
    fun addFamilyMember(name: String, role: String, avatarEmoji: String) {
        viewModelScope.launch {
            repository.insertFamilyMember(FamilyMember(name = name, role = role, avatarEmoji = avatarEmoji))
        }
    }

    fun deleteFamilyMember(member: FamilyMember) {
        viewModelScope.launch {
            repository.deleteFamilyMember(member)
        }
    }

    fun seedDefaultFamily() {
        viewModelScope.launch {
            val defaults = listOf(
                FamilyMember(name = "Mom", role = "Spouse / Chef", avatarEmoji = "👩‍🍳"),
                FamilyMember(name = "Emily", role = "Daughter", avatarEmoji = "👧"),
                FamilyMember(name = "Leo", role = "Son", avatarEmoji = "👦")
            )
            defaults.forEach { repository.insertFamilyMember(it) }
        }
    }
}
