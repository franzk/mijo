package com.franzk.mijo.model

import kotlin.math.abs
import kotlin.math.roundToLong

/** Recalcule une quantité pour un nouveau nombre de portions, sans toucher à la recette d'origine. */
fun scaleQuantity(quantity: Double, baseServings: Int, targetServings: Int): Double =
    if (baseServings <= 0) quantity else quantity * targetServings / baseServings

/**
 * Affichage lisible, sans décimales excessives :
 * 3 → « 3 », 1.5 → « 1,5 », 0.333 → « 0,33 », 333.33 → « 333 ».
 */
fun formatQuantity(value: Double): String {
    val rounded = when {
        value >= 100 -> value.roundToLong().toDouble()
        value >= 10 -> (value * 10).roundToLong() / 10.0
        else -> (value * 100).roundToLong() / 100.0
    }
    if (abs(rounded - rounded.roundToLong()) < 1e-9) return rounded.roundToLong().toString()
    var text = rounded.toString()
    if (text.contains('.')) text = text.trimEnd('0').trimEnd('.')
    return text.replace('.', ',')
}

/** « 300 g de farine », « 3 œufs », « Poivre, à volonté » */
fun Ingredient.display(baseServings: Int, targetServings: Int): Pair<String, String> {
    val amount = quantity?.let { q ->
        val value = formatQuantity(scaleQuantity(q, baseServings, targetServings))
        if (unit.isNullOrBlank()) value else "$value $unit"
    }
    val label = if (note.isNullOrBlank()) name else "$name, $note"
    return (amount ?: "") to label
}

/** Rappel d'un ingrédient dans une étape : « Farine » à « 375 g », lu « farine, 375 grammes ». */
data class StepQuantity(val name: String, val amount: String, val speech: String)

/**
 * Quantités à rappeler pour une étape, adaptées au nombre de personnes.
 * Les ingrédients sans quantité (« à volonté ») ne sont pas rappelés.
 */
fun Recipe.stepQuantities(step: Step, targetServings: Int): List<StepQuantity> = step.uses.mapNotNull { use ->
    val ingredient = ingredients.firstOrNull { it.name == use.ingredient } ?: return@mapNotNull null
    val quantity = ingredient.quantity ?: return@mapNotNull null
    val part = ingredient.copy(quantity = quantity * use.share)
    val value = scaleQuantity(quantity * use.share, servings, targetServings)
    StepQuantity(
        name = ingredient.name.replaceFirstChar { it.uppercaseChar() },
        amount = part.display(servings, targetServings).first,
        speech = "${ingredient.name}, ${spokenAmount(value, ingredient.unit)}",
    )
}

/** Texte lu à voix haute : l'étape, puis les quantités nécessaires. */
fun Recipe.stepSpeech(step: Step, targetServings: Int): String {
    val quantities = stepQuantities(step, targetServings)
    if (quantities.isEmpty()) return step.text
    return step.text + " Il vous faut : " + quantities.joinToString(" ; ") { it.speech } + "."
}

private class SpokenUnit(val singular: String, val plural: String, val feminine: Boolean = false)

/** Les abréviations sont mal lues par la synthèse vocale : on les développe. */
private val spokenUnits = mapOf(
    "g" to SpokenUnit("gramme", "grammes"),
    "kg" to SpokenUnit("kilo", "kilos"),
    "mg" to SpokenUnit("milligramme", "milligrammes"),
    "l" to SpokenUnit("litre", "litres"),
    "dl" to SpokenUnit("décilitre", "décilitres"),
    "cl" to SpokenUnit("centilitre", "centilitres"),
    "ml" to SpokenUnit("millilitre", "millilitres"),
    "c. à soupe" to SpokenUnit("cuillère à soupe", "cuillères à soupe", feminine = true),
    "c. à café" to SpokenUnit("cuillère à café", "cuillères à café", feminine = true),
    "pincée" to SpokenUnit("pincée", "pincées", feminine = true),
)

private fun spokenAmount(value: Double, unit: String?): String {
    val number = formatQuantity(value)
    if (unit.isNullOrBlank()) return number
    val spoken = spokenUnits[unit.lowercase()] ?: return "$number $unit"
    // En français, le pluriel commence à 2 : « 1,5 cuillère », « 2 cuillères ».
    val word = if (value < 2) spoken.singular else spoken.plural
    return if (number == "1" && spoken.feminine) "une $word" else "$number $word"
}
