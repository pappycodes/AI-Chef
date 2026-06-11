package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile

@Composable
fun OnboardingFlowView(
    viewModel: PantryChefViewModel,
    onComplete: () -> Unit
) {
    var currentStep by remember { mutableStateOf(0) }
    
    // Form and profile fields
    var chefName by remember { mutableStateOf("") }
    var selectedDiet by remember { mutableStateOf("") }
    val selectedAllergies = remember { mutableStateListOf<String>() }
    var customAllergyInput by remember { mutableStateOf("") }
    val selectedIngredients = remember { mutableStateListOf<String>() }
    var customIngredientInput by remember { mutableStateOf("") }
    val selectedCuisines = remember { mutableStateListOf<String>() }
    var customCuisineInput by remember { mutableStateOf("") }
    var cookingSkill by remember { mutableStateOf("Intermediate") }

    val totalSteps = 4 // Welcome (0), App Tour (1), Profile Info Form (2), Complete (3)

    Scaffold(
        containerColor = Color.White
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.White)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top header progress indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until totalSteps) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (i <= currentStep) Color.Black else Color(0xFFE2E2E2))
                        )
                    }
                }

                // Middle section: Scrollable content per step
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (currentStep) {
                        0 -> WelcomeStepView()
                        1 -> AppTourStepView()
                        2 -> ProfileFormStepView(
                            chefName = chefName,
                            onNameChange = { chefName = it },
                            selectedDiet = selectedDiet,
                            onDietSelected = { selectedDiet = it },
                            selectedAllergies = selectedAllergies,
                            customAllergyInput = customAllergyInput,
                            onCustomAllergyChange = { customAllergyInput = it },
                            selectedIngredients = selectedIngredients,
                            customIngredientInput = customIngredientInput,
                            onCustomIngredientChange = { customIngredientInput = it },
                            selectedCuisines = selectedCuisines,
                            customCuisineInput = customCuisineInput,
                            onCustomCuisineChange = { customCuisineInput = it },
                            cookingSkill = cookingSkill,
                            onCookingSkillSelected = { cookingSkill = it }
                        )
                        3 -> CompletionStepView(
                            chefName = chefName,
                            allergies = selectedAllergies,
                            favouriteIngredients = selectedIngredients,
                            favouriteFood = selectedCuisines,
                            cookingLevel = cookingSkill
                        )
                    }
                }

                // Bottom control actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Back button
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep -= 1 },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, Color.Black),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Black),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                                .height(50.dp)
                        ) {
                            Text("Back", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // Next/Complete button
                    val isFormValid = currentStep != 2 || chefName.isNotBlank()
                    Button(
                        onClick = {
                            if (currentStep < totalSteps - 1) {
                                currentStep += 1
                            } else {
                                // Save profile details to database
                                val finalProfile = UserProfile(
                                    name = chefName.takeIf { it.isNotBlank() } ?: "Chef",
                                    allergies = selectedAllergies.joinToString(", "),
                                    favouriteIngredients = selectedIngredients.joinToString(", "),
                                    favouriteFood = selectedCuisines.joinToString(", "),
                                    cookingLevel = cookingSkill,
                                    completedOnboarding = true
                                )
                                viewModel.saveUserProfile(finalProfile)
                                onComplete()
                            }
                        },
                        enabled = isFormValid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFormValid) Color.Black else Color(0xFF666666),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(50.dp)
                            .testTag("onboarding_next_button")
                    ) {
                        Text(
                            text = if (currentStep == totalSteps - 1) "Let's Cook! 🚀" else "Continue",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomeStepView() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // High-fidelity custom boy chef stylized icon representation
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(CircleShape)
                .background(Color(0xFFEFEFEF)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(3.dp, Color.Black, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Restaurant,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(45.dp)
                    )
                    Text(
                        "AI CHEF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Welcome to Kitchen AI",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            textAlign = TextAlign.Center,
            lineHeight = 38.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Your intelligent companion for pantry intelligence, smart meal planning, and allergy-safe home cooking powered by generative food science.",
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = Color(0xFF333333),
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Small key feature pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            AssistChip(
                onClick = {},
                label = { Text("Allergy-safe", fontWeight = FontWeight.Bold, color = Color.Black) },
                colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFFEFEFEF))
            )
            AssistChip(
                onClick = {},
                label = { Text("Calorie Tracking", fontWeight = FontWeight.Bold, color = Color.Black) },
                colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFFEFEFEF))
            )
        }
    }
}

data class TourFeature(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val colorTag: String
)

@Composable
fun AppTourStepView() {
    val features = listOf(
        TourFeature(
            title = "Pantry Smart Scan",
            description = "Quickly log fridge items. Take a snapshot of ingredients or talk to the hands-free voice assistant to update your pantry stock.",
            icon = Icons.Default.Kitchen,
            colorTag = "INVENTORY"
        ),
        TourFeature(
            title = "AI Chef Generator",
            description = "Gemini builds culinary recipes tailored specifically from your present stocks. Supports custom instruction inputs instantly.",
            icon = Icons.Default.Restaurant,
            colorTag = "GEMINI CREATIONS"
        ),
        TourFeature(
            title = "Weekly Meal Planner",
            description = "Create full weekly schedules matching your calorie, protein, and healthy guidelines with offline SQLite local database tracking.",
            icon = Icons.Default.CalendarMonth,
            colorTag = "NUTRITION GUIDE"
        ),
        TourFeature(
            title = "Auto Grocery List",
            description = "No more missing ingredients. If recipes require items you don't have, they are added to your smart shopping list.",
            icon = Icons.Default.ShoppingCart,
            colorTag = "SHOPPING ASSIST"
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = "App Features Tour",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            textAlign = TextAlign.Start,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Text(
            text = "Explore the pillars of your intelligent kitchen companion:",
            fontSize = 14.sp,
            color = Color(0xFF666666),
            textAlign = TextAlign.Start,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            features.forEach { feat ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, Color.Black),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = feat.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = feat.colorTag,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF666666)
                            )
                            Text(
                                text = feat.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.Black
                            )
                            Text(
                                text = feat.description,
                                fontSize = 12.sp,
                                color = Color(0xFF333333),
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileFormStepView(
    chefName: String,
    onNameChange: (String) -> Unit,
    selectedDiet: String,
    onDietSelected: (String) -> Unit,
    selectedAllergies: MutableList<String>,
    customAllergyInput: String,
    onCustomAllergyChange: (String) -> Unit,
    selectedIngredients: MutableList<String>,
    customIngredientInput: String,
    onCustomIngredientChange: (String) -> Unit,
    selectedCuisines: MutableList<String>,
    customCuisineInput: String,
    onCustomCuisineChange: (String) -> Unit,
    cookingSkill: String,
    onCookingSkillSelected: (String) -> Unit
) {
    val diets = listOf("None", "Vegetarian", "Vegan", "Keto", "Gluten-Free", "Low-Carb")
    val defaultAllergies = listOf("Nuts 🥜", "Dairy 🥛", "Shellfish 🍤", "Soy 🫘", "Gluten 🌾", "Eggs 🥚")
    val defaultIngredients = listOf("Garlic 🧄", "Tomatoes 🍅", "Olive Oil 🫒", "Chicken 🍗", "Cheese 🧀", "Basil 🌿")
    val defaultCuisines = listOf("Italian 🍝", "Mexican 🌮", "Asian 🥢", "Indian 🍛", "French 🥐")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = "Create Your Chef Profile",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Text(
            text = "This profile directly guides recipe and meal suggestions, ensuring they are allergy-free and exactly to your style.",
            fontSize = 13.sp,
            color = Color(0xFF555555),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Chef Name Input
        Text(
            "Chef Name *",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        OutlinedTextField(
            value = chefName,
            onValueChange = onNameChange,
            placeholder = { Text("e.g. Chef John", color = Color.Gray) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                focusedBorderColor = Color.Black,
                unfocusedBorderColor = Color.LightGray,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .testTag("chef_name_input")
        )

        // Dietary Type Selector
        Text(
            "Dietary Preferences",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            diets.forEach { diet ->
                val isSelected = selectedDiet == diet || (selectedDiet.isBlank() && diet == "None")
                FilterChip(
                    selected = isSelected,
                    onClick = { onDietSelected(if (diet == "None") "" else diet) },
                    label = { Text(diet, color = if (isSelected) Color.White else Color.Black) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.Black,
                        containerColor = Color(0xFFEFEFEF)
                    )
                )
            }
        }

        // Allergies (Taller visibility list)
        Text(
            "Allergies (Health boundaries)",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            defaultAllergies.forEach { allergy ->
                val nameOnly = allergy.substringBefore(" ").trim()
                val isSelected = selectedAllergies.contains(nameOnly)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected) selectedAllergies.remove(nameOnly)
                        else selectedAllergies.add(nameOnly)
                    },
                    label = { Text(allergy, color = if (isSelected) Color.White else Color.Black) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.Black,
                        containerColor = Color(0xFFEFEFEF)
                    )
                )
            }
        }
        
        // Custom Allergy Text Input
        OutlinedTextField(
            value = customAllergyInput,
            onValueChange = onCustomAllergyChange,
            placeholder = { Text("Add custom allergy/restrictions (press Enter)...", color = Color.Gray, fontSize = 12.sp) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    if (customAllergyInput.isNotBlank()) {
                        selectedAllergies.add(customAllergyInput.trim())
                        onCustomAllergyChange("")
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add custom allergy", tint = Color.Black)
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                focusedBorderColor = Color.Black,
                unfocusedBorderColor = Color.LightGray,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        )

        // Favorite Ingredients
        Text(
            "Favorite Kitchen Ingredients",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            defaultIngredients.forEach { ing ->
                val nameOnly = ing.substringBefore(" ").trim()
                val isSelected = selectedIngredients.contains(nameOnly)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected) selectedIngredients.remove(nameOnly)
                        else selectedIngredients.add(nameOnly)
                    },
                    label = { Text(ing, color = if (isSelected) Color.White else Color.Black) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.Black,
                        containerColor = Color(0xFFEFEFEF)
                    )
                )
            }
        }
        OutlinedTextField(
            value = customIngredientInput,
            onValueChange = onCustomIngredientChange,
            placeholder = { Text("Add favorite ingredients...", color = Color.Gray, fontSize = 12.sp) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    if (customIngredientInput.isNotBlank()) {
                        selectedIngredients.add(customIngredientInput.trim())
                        onCustomIngredientChange("")
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add ingredient", tint = Color.Black)
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                focusedBorderColor = Color.Black,
                unfocusedBorderColor = Color.LightGray,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        )

        // Favorite Food/Cuisine types
        Text(
            "Favorite Cuisines / Food styles",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            defaultCuisines.forEach { cui ->
                val nameOnly = cui.substringBefore(" ").trim()
                val isSelected = selectedCuisines.contains(nameOnly)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected) selectedCuisines.remove(nameOnly)
                        else selectedCuisines.add(nameOnly)
                    },
                    label = { Text(cui, color = if (isSelected) Color.White else Color.Black) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.Black,
                        containerColor = Color(0xFFEFEFEF)
                    )
                )
            }
        }
        OutlinedTextField(
            value = customCuisineInput,
            onValueChange = onCustomCuisineChange,
            placeholder = { Text("Add favorite foods/cuisines...", color = Color.Gray, fontSize = 12.sp) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    if (customCuisineInput.isNotBlank()) {
                        selectedCuisines.add(customCuisineInput.trim())
                        onCustomCuisineChange("")
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add custom food style", tint = Color.Black)
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                focusedBorderColor = Color.Black,
                unfocusedBorderColor = Color.LightGray,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        )

        // Cooking Skill Selectable row
        Text(
            "Cooking Skill Level",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.Black,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        val skills = listOf("Beginner", "Intermediate", "Master Chef")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            skills.forEach { skill ->
                val isSelected = cookingSkill == skill
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color.Black else Color(0xFFEFEFEF))
                        .clickable { onCookingSkillSelected(skill) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = skill,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else Color.Black
                    )
                }
            }
        }
    }
}

@Composable
fun CompletionStepView(
    chefName: String,
    allergies: List<String>,
    favouriteIngredients: List<String>,
    favouriteFood: List<String>,
    cookingLevel: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(50.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Profile Configured!",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Congratulations Chef ${chefName.takeIf { it.isNotBlank() } ?: "User"}. Your culinary profile is locked and loaded. Chef Gemini will utilize this profile details:",
            fontSize = 14.sp,
            color = Color(0xFF555555),
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Profile summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.5.dp, Color.Black),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileSummaryRow(label = "Chef name", value = chefName.takeIf { it.isNotBlank() } ?: "Not specified")
                ProfileSummaryRow(label = "Allergies", value = allergies.joinToString(", ").takeIf { it.isNotBlank() } ?: "None")
                ProfileSummaryRow(label = "Fav Ingredients", value = favouriteIngredients.joinToString(", ").takeIf { it.isNotBlank() } ?: "None")
                ProfileSummaryRow(label = "Fav Cuisines", value = favouriteFood.joinToString(", ").takeIf { it.isNotBlank() } ?: "None")
                ProfileSummaryRow(label = "Cooking Level", value = cookingLevel)
            }
        }
    }
}

@Composable
fun ProfileSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF666666)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).padding(start = 16.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable () -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = modifier,
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = verticalArrangement
    ) {
        content()
    }
}
