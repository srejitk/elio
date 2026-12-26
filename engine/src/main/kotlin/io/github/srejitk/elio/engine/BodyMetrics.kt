package io.github.srejitk.elio.engine

object BodyMetrics {
    private fun meters(heightCm: Double): Double {
        require(heightCm > 0.0) { "heightCm must be positive" }
        return heightCm / 100.0
    }

    fun bmi(weightKg: Double, heightCm: Double): Double {
        val m = meters(heightCm)
        return weightKg / (m * m)
    }

    fun healthyWeightKg(heightCm: Double): ClosedFloatingPointRange<Double> {
        val m = meters(heightCm)
        return (18.5 * m * m)..(24.9 * m * m)
    }

    fun waistToHeight(waistCm: Double, heightCm: Double): Double {
        meters(heightCm)
        return waistCm / heightCm
    }
}
