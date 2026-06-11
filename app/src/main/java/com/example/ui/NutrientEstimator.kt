package com.example.ui

import java.util.Locale

data class IngredientEstimation(
    val line: String,
    val name: String,
    val amount: Float,
    val unit: String,
    val calories: Int,
    val protein: Float,
    val carbs: Float,
    val fat: Float
)

object NutrientEstimator {

    fun estimateRecipeIngredients(ingredients: List<String>): List<IngredientEstimation> {
        return ingredients.map { estimateIngredient(it) }
    }

    fun estimateIngredient(line: String): IngredientEstimation {
        val trimmed = line.trim()
        val lower = trimmed.lowercase(Locale.getDefault())

        // 1. Try to extract a volume/amount
        val amount = extractAmount(lower) ?: 1.0f

        // 2. Try to extract a unit
        val unit = extractUnit(lower)

        // 3. Clean up the ingredient name from numbers and units
        val cleanName = cleanIngredientName(trimmed)

        // 4. Match key categories and calculate nutritional data
        val category = matchCategory(lower)
        val nutrientFactors = getNutrientFactors(category, unit)

        val cal = (amount * nutrientFactors.calories).toInt()
        val prot = amount * nutrientFactors.protein
        val carb = amount * nutrientFactors.carbs
        val fatVal = amount * nutrientFactors.fat

        return IngredientEstimation(
            line = trimmed,
            name = cleanName,
            amount = amount,
            unit = unit,
            calories = cal,
            protein = prot,
            carbs = carb,
            fat = fatVal
        )
    }

    private fun extractAmount(lower: String): Float? {
        // Try fractions first like "1 1/2" or "1/2"
        val fractionRegex = """(\d+)?\s*(\d+)/(\d+)""".toRegex()
        val fracMatch = fractionRegex.find(lower)
        if (fracMatch != null) {
            val wholePart = fracMatch.groupValues[1].toFloatOrNull() ?: 0f
            val num = fracMatch.groupValues[2].toFloatOrNull() ?: 0f
            val denom = fracMatch.groupValues[3].toFloatOrNull() ?: 1f
            return wholePart + (num / denom)
        }

        // Standard decimal regex
        val decimalRegex = """(\d+(\.\d+)?)""".toRegex()
        val decMatch = decimalRegex.find(lower)
        if (decMatch != null) {
            return decMatch.groupValues[1].toFloatOrNull()
        }
        return null
    }

    private fun extractUnit(lower: String): String {
        return when {
            lower.contains("tbsp") || lower.contains("tablespoon") -> "tbsp"
            lower.contains("tsp") || lower.contains("teaspoon") -> "tsp"
            lower.contains("cup") -> "cup"
            lower.contains("can") -> "can"
            lower.contains("slice") -> "slice"
            lower.contains("piece") -> "piece"
            lower.contains("clove") -> "clove"
            lower.contains("oz") || lower.contains("ounce") -> "oz"
            lower.contains("g ") || lower.endsWith("g") || lower.contains("gram") -> "g"
            lower.contains("ml") || lower.contains("milliliter") -> "ml"
            else -> "unit"
        }
    }

    private fun cleanIngredientName(line: String): String {
        var clean = line.replace("""\d+/\d+""".toRegex(), "")
        clean = clean.replace("""\d+(\.\d+)?""".toRegex(), "")
        
        val wordsToRemove = listOf(
            "tbsp", "tbsps", "tablespoon", "tablespoons",
            "tsp", "tsps", "teaspoon", "teaspoons",
            "cup", "cups", "can", "cans", "slice", "slices",
            "clove", "cloves", "piece", "pieces", "gram", "grams", "ounce", "ounces", "oz",
            "g ", "ml", "of ", "extra virgin", "to taste"
        )
        for (word in wordsToRemove) {
            clean = clean.replace("(?i)\\b$word\\b".toRegex(), "")
        }
        
        // Remove symbols and multiple whitespaces
        clean = clean.replace("""[–\-•*]""".toRegex(), "").trim()
        clean = clean.replace("""\s+""".toRegex(), " ")
        
        return clean.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    private enum class FoodCategory {
        POULTRY,      // Chicken, Turkey
        FISH,         // Salmon, Tuna
        RED_MEAT,     // Beef, Pork, Steak
        EGGS,         // Egg
        DAIRY_FAT,    // Butter, Cream, Ghee
        DAIRY_CHEESE, // Feta, Mozzarella, Cheddar, Cheese
        OIL,          // Olive oil, Vegetable oil, Avocado oil
        NUTS_LEAFY,   // Almonds, Walnuts, Chia, Avocado
        CARBS_RICE,   // Rice, Quinoa
        CARBS_OATS,   // Oats, Oatmeal, Flour
        VEGGIE_LIGHT, // Spinach, Lettuce, Cucumber, Garlic, Onion, Lemon
        VEGGIE_STARCH,// Potato, Sweet Potato, Corn
        PROTEIN_POWDER, // Whey, Soy Protein
        SPICES_HERBS  // Salt, Pepper, Basil, Thyme, Seasoning
    }

    private fun matchCategory(lower: String): FoodCategory {
        return when {
            lower.contains("chicken") || lower.contains("turkey") || lower.contains("poultry") || lower.contains("breast") -> FoodCategory.POULTRY
            lower.contains("salmon") || lower.contains("tuna") || lower.contains("fish") || lower.contains("cod") || lower.contains("shrimp") -> FoodCategory.FISH
            lower.contains("beef") || lower.contains("pork") || lower.contains("steak") || lower.contains("bacon") || lower.contains("lamb") || lower.contains("meat") -> FoodCategory.RED_MEAT
            lower.contains("egg") -> FoodCategory.EGGS
            lower.contains("butter") || lower.contains("cream") || lower.contains("ghee") -> FoodCategory.DAIRY_FAT
            lower.contains("cheese") || lower.contains("feta") || lower.contains("mozzarella") || lower.contains("cheddar") -> FoodCategory.DAIRY_CHEESE
            lower.contains("oil") -> FoodCategory.OIL
            lower.contains("avocado") || lower.contains("almond") || lower.contains("walnut") || lower.contains("chia") || lower.contains("nut") || lower.contains("peanut") -> FoodCategory.NUTS_LEAFY
            lower.contains("rice") || lower.contains("quinoa") || lower.contains("grain") || lower.contains("pasta") -> FoodCategory.CARBS_RICE
            lower.contains("oat") || lower.contains("flour") || lower.contains("wheat") || lower.contains("bread") -> FoodCategory.CARBS_OATS
            lower.contains("potato") || lower.contains("corn") || lower.contains("yam") -> FoodCategory.VEGGIE_STARCH
            lower.contains("whey") || lower.contains("protein") || lower.contains("powder") -> FoodCategory.PROTEIN_POWDER
            lower.contains("salt") || lower.contains("pepper") || lower.contains("spice") || lower.contains("herb") || lower.contains("cinnamon") || lower.contains("powder") || lower.contains("sauce") -> FoodCategory.SPICES_HERBS
            else -> FoodCategory.VEGGIE_LIGHT
        }
    }

    private data class Nutrients(val calories: Float, val protein: Float, val carbs: Float, val fat: Float)

    private fun getNutrientFactors(category: FoodCategory, unit: String): Nutrients {
        return when (unit) {
            "g" -> getNutrientsPer100g(category).run { Nutrients(calories / 100f, protein / 100f, carbs / 100f, fat / 100f) }
            "ml" -> getNutrientsPer100g(category).run { Nutrients(calories / 100f, protein / 100f, carbs / 100f, fat / 100f) }
            "tbsp" -> getNutrientsPerTbsp(category)
            "tsp" -> getNutrientsPerTsp(category)
            "cup" -> getNutrientsPerCup(category)
            "slice" -> getNutrientsPerSlice(category)
            "piece" -> getNutrientsPerPiece(category)
            "clove" -> Nutrients(4f, 0.2f, 1f, 0f) // Garlic clove default
            "can" -> getNutrientsPerCan(category)
            "oz" -> getNutrientsPer100g(category).run { Nutrients(calories / 3.527f, protein / 3.527f, carbs / 3.527f, fat / 3.527f) }
            else -> getNutrientsPerPiece(category)
        }
    }

    private fun getNutrientsPer100g(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.POULTRY -> Nutrients(165f, 31f, 0f, 3.6f)
            FoodCategory.FISH -> Nutrients(200f, 22f, 0f, 13f)
            FoodCategory.RED_MEAT -> Nutrients(250f, 26f, 0f, 15f)
            FoodCategory.EGGS -> Nutrients(143f, 13f, 0.72f, 10f)
            FoodCategory.DAIRY_FAT -> Nutrients(717f, 0.9f, 0.1f, 81f)
            FoodCategory.DAIRY_CHEESE -> Nutrients(300f, 20f, 3f, 24f)
            FoodCategory.OIL -> Nutrients(884f, 0f, 0f, 100f)
            FoodCategory.NUTS_LEAFY -> Nutrients(579f, 21f, 22f, 50f)
            FoodCategory.CARBS_RICE -> Nutrients(130f, 2.7f, 28f, 0.3f) // cooked
            FoodCategory.CARBS_OATS -> Nutrients(389f, 16.9f, 66.3f, 6.9f) // raw dry
            FoodCategory.VEGGIE_STARCH -> Nutrients(86f, 1.6f, 20f, 0.1f)
            FoodCategory.PROTEIN_POWDER -> Nutrients(400f, 80f, 10f, 5f)
            FoodCategory.SPICES_HERBS -> Nutrients(0f, 0f, 0f, 0f)
            FoodCategory.VEGGIE_LIGHT -> Nutrients(25f, 1.5f, 5f, 0.2f)
        }
    }

    private fun getNutrientsPerTbsp(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.OIL -> Nutrients(120f, 0f, 0f, 14f)
            FoodCategory.DAIRY_FAT -> Nutrients(100f, 0.1f, 0f, 11f)
            FoodCategory.DAIRY_CHEESE -> Nutrients(45f, 3f, 0.5f, 3.5f)
            FoodCategory.NUTS_LEAFY -> Nutrients(90f, 3f, 4f, 8f) // peanut butter or nuts
            FoodCategory.CARBS_RICE -> Nutrients(20f, 0.5f, 4.5f, 0.1f)
            FoodCategory.CARBS_OATS -> Nutrients(30f, 1f, 5f, 0.5f)
            FoodCategory.PROTEIN_POWDER -> Nutrients(40f, 8f, 1f, 0.5f)
            else -> Nutrients(5f, 0.1f, 1f, 0f)
        }
    }

    private fun getNutrientsPerTsp(category: FoodCategory): Nutrients {
        val tbsp = getNutrientsPerTbsp(category)
        return Nutrients(tbsp.calories / 3f, tbsp.protein / 3f, tbsp.carbs / 3f, tbsp.fat / 3f)
    }

    private fun getNutrientsPerCup(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.CARBS_RICE -> Nutrients(205f, 4.2f, 45f, 0.4f) // cooked rice
            FoodCategory.CARBS_OATS -> Nutrients(300f, 11f, 54f, 5f) // dry oats
            FoodCategory.DAIRY_FAT -> Nutrients(400f, 5f, 8f, 40f)
            FoodCategory.DAIRY_CHEESE -> Nutrients(400f, 28f, 4f, 32f)
            FoodCategory.VEGGIE_LIGHT -> Nutrients(30f, 1f, 6f, 0.2f)
            FoodCategory.VEGGIE_STARCH -> Nutrients(120f, 2.5f, 27f, 0.2f)
            FoodCategory.POULTRY -> Nutrients(250f, 35f, 0f, 10f)
            else -> Nutrients(150f, 5f, 15f, 5f)
        }
    }

    private fun getNutrientsPerSlice(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.CARBS_OATS -> Nutrients(80f, 3f, 15f, 1f) // bread slice
            FoodCategory.DAIRY_CHEESE -> Nutrients(80f, 5f, 0.5f, 6f) // cheese slice
            FoodCategory.RED_MEAT -> Nutrients(60f, 5f, 0f, 4.5f) // bacon / ham
            else -> Nutrients(15f, 0.5f, 3f, 0.1f)
        }
    }

    private fun getNutrientsPerPiece(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.EGGS -> Nutrients(70f, 6f, 0.4f, 5f)
            FoodCategory.POULTRY -> Nutrients(165f, 28f, 0f, 3.5f) // 1 breast / piece
            FoodCategory.FISH -> Nutrients(200f, 22f, 0f, 13f) // 1 fillet
            FoodCategory.RED_MEAT -> Nutrients(250f, 24f, 0f, 16f) // 1 steak/pork chop
            FoodCategory.NUTS_LEAFY -> Nutrients(240f, 3f, 12f, 22f) // 1 avocado
            FoodCategory.VEGGIE_STARCH -> Nutrients(110f, 2f, 26f, 0.1f) // 1 potato
            FoodCategory.VEGGIE_LIGHT -> Nutrients(25f, 1f, 5f, 0.2f) // 1 zucchini, 1 tomato
            else -> Nutrients(50f, 2f, 10f, 1f)
        }
    }

    private fun getNutrientsPerCan(category: FoodCategory): Nutrients {
        return when (category) {
            FoodCategory.FISH -> Nutrients(150f, 25f, 0f, 5f) // can of tuna
            FoodCategory.CARBS_RICE -> Nutrients(350f, 14f, 60f, 2f) // can of beans
            else -> Nutrients(200f, 8f, 30f, 3f)
        }
    }
}
