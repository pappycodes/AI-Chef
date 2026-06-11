package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val allergies: String = "",
    val favouriteIngredients: String = "",
    val favouriteFood: String = "",
    val cookingLevel: String = "Intermediate",
    val completedOnboarding: Boolean = false
)
