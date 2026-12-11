package com.atel.data

import kotlin.math.pow

/**
 * WHO Child Growth Standards (0-5 years)
 * LMS method for percentile calculation
 * Simplified data - gerçek uygulamada tüm aylar için veri olmalı
 */
object WHOGrowthStandards {
    
    /**
     * Percentile hesapla (WHO LMS method)
     * @param value ölçülen değer (kg veya cm)
     * @param L Box-Cox transformation
     * @param M median
     * @param S coefficient of variation
     */
    fun calculatePercentile(value: Float, L: Float, M: Float, S: Float): Float {
        val zScore = if (L != 0f) {
            ((value / M).pow(L) - 1) / (L * S)
        } else {
            kotlin.math.ln(value / M) / S
        }
        
        // Z-score'u percentile'a çevir (yaklaşık)
        return when {
            zScore <= -3.0 -> 0.1f
            zScore <= -2.0 -> 2.3f
            zScore <= -1.0 -> 15.9f
            zScore <= 0.0 -> 50.0f
            zScore <= 1.0 -> 84.1f
            zScore <= 2.0 -> 97.7f
            zScore <= 3.0 -> 99.9f
            else -> 99.9f
        }
    }
    
    /**
     * Boy percentile (kız bebekler, basitleştirilmiş)
     * Gerçek uygulamada 0-60 ay için detaylı LMS tabloları olmalı
     */
    fun getHeightPercentile(heightCm: Float, ageInMonths: Int, isMale: Boolean): Float {
        // Basitleştirilmiş örnek - sadece birkaç ay
        val (L, M, S) = when {
            ageInMonths <= 1 -> if (isMale) Triple(1f, 54.7f, 0.04f) else Triple(1f, 53.7f, 0.04f)
            ageInMonths <= 3 -> if (isMale) Triple(1f, 61.4f, 0.04f) else Triple(1f, 60.0f, 0.04f)
            ageInMonths <= 6 -> if (isMale) Triple(1f, 67.6f, 0.04f) else Triple(1f, 65.7f, 0.04f)
            ageInMonths <= 12 -> if (isMale) Triple(1f, 75.7f, 0.04f) else Triple(1f, 74.0f, 0.04f)
            ageInMonths <= 24 -> if (isMale) Triple(1f, 86.8f, 0.04f) else Triple(1f, 85.7f, 0.04f)
            ageInMonths <= 36 -> if (isMale) Triple(1f, 95.0f, 0.04f) else Triple(1f, 94.1f, 0.04f)
            else -> if (isMale) Triple(1f, 102.0f, 0.04f) else Triple(1f, 101.0f, 0.04f)
        }
        return calculatePercentile(heightCm, L, M, S)
    }
    
    /**
     * Kilo percentile (basitleştirilmiş)
     */
    fun getWeightPercentile(weightKg: Float, ageInMonths: Int, isMale: Boolean): Float {
        val (L, M, S) = when {
            ageInMonths <= 1 -> if (isMale) Triple(0.3f, 4.5f, 0.14f) else Triple(0.3f, 4.2f, 0.14f)
            ageInMonths <= 3 -> if (isMale) Triple(0.2f, 6.4f, 0.14f) else Triple(0.2f, 5.8f, 0.14f)
            ageInMonths <= 6 -> if (isMale) Triple(0.2f, 7.9f, 0.13f) else Triple(0.2f, 7.3f, 0.13f)
            ageInMonths <= 12 -> if (isMale) Triple(0.2f, 9.6f, 0.13f) else Triple(0.2f, 9.0f, 0.13f)
            ageInMonths <= 24 -> if (isMale) Triple(0.2f, 12.2f, 0.12f) else Triple(0.2f, 11.5f, 0.12f)
            ageInMonths <= 36 -> if (isMale) Triple(0.2f, 14.3f, 0.11f) else Triple(0.2f, 13.9f, 0.11f)
            else -> if (isMale) Triple(0.2f, 16.2f, 0.11f) else Triple(0.2f, 15.8f, 0.11f)
        }
        return calculatePercentile(weightKg, L, M, S)
    }
    
    /**
     * Percentile'a göre durum açıklaması
     */
    fun getPercentileDescription(percentile: Float): String {
        return when {
            percentile < 3 -> "Düşük"
            percentile < 15 -> "Ortalamanın altında"
            percentile < 85 -> "Normal"
            percentile < 97 -> "Ortalamanın üstünde"
            else -> "Yüksek"
        }
    }
    
    /**
     * Percentile'a göre renk
     */
    fun getPercentileColor(percentile: Float): String {
        return when {
            percentile < 3 || percentile > 97 -> "#EF5350" // Kırmızı - dikkat
            percentile < 15 || percentile > 85 -> "#FFA726" // Turuncu - takip
            else -> "#66BB6A" // Yeşil - normal
        }
    }
}
