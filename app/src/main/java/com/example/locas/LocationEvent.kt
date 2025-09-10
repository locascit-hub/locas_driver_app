package com.example.locas

data class LocationEvent(
    val latitude:Double?,
    val longitude:Double?,
    val count:Int?,
    val bus:String?=null,
    val terminal:String?=null
)
