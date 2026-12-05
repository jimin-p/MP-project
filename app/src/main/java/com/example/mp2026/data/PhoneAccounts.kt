package com.example.mp2026.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

object PhoneAccounts {
    fun number(input: String): String? {
        val value = input.replace(Regex("[\\s()-]"), "")
        return when {
            value.matches(Regex("010[0-9]{8}")) -> "+82" + value.drop(1)
            value.matches(Regex("\\+[1-9][0-9]{7,14}")) -> value
            else -> null
        }
    }

    fun find(number: String) = FirebaseFirestore.getInstance().collection("phoneContacts")
        .whereEqualTo("phoneNumber", number).limit(2).get(Source.CACHE)
}
