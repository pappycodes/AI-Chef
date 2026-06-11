package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "meal_plans")
data class MealPlan(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateString: String, // e.g. "2026-06-10"
    val mealType: String, // "Breakfast", "Lunch", "Dinner", "Snack"
    val recipeTitle: String,
    val recipeIngredients: String, // comma separated / newline separated
    val recipeInstructions: String, // steps mapping
    val assignedMembers: String = "" // comma separated names of participating family members
)
