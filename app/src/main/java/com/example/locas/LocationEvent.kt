package com.example.locas

data class LocationEvent(
    val latitude:Double?,
    val longitude:Double?,
    val busNo:Int?=null,
    val terminal:String?=null,
    val startedAt: Long // new field
)
