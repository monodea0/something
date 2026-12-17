package com.example.maiakotlin.rating

data class RatingPoint(
    val gameIndex: Long,
    val rating: Double,
    val rd: Double = 180.0
)