package com.example.mp2026.data

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.mp2026.Academy
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

data class AcademyUiState(
    val items: List<Academy> = emptyList(), val search: AcademySearch = AcademySearch(),
    val loading: Boolean = true, val fromCache: Boolean = false, val error: String? = null
)

class AcademyViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AcademyRepository()
    private val preferences = SearchPreferences(application)
    private var allAcademies = emptyList<Academy>()
    private var reviewRatings = emptyMap<String, List<Double>>()
    private var registration: ListenerRegistration? = null
    private var reviewRegistration: ListenerRegistration? = null
    private val mutableState = MutableLiveData(AcademyUiState(search = preferences.load()))
    val state: LiveData<AcademyUiState> = mutableState
    val search: AcademySearch get() = mutableState.value!!.search

    fun start() {
        if (registration != null) return
        updateSearch(preferences.load())
        mutableState.value = mutableState.value!!.copy(loading = true, error = null)
        registration = repository.observe { result ->
            result.onSuccess { snapshot ->
                allAcademies = snapshot.academies
                mutableState.value = AcademyUiState(search.applyTo(allAcademies, reviewRatings), search,
                    loading = false, fromCache = snapshot.fromCache)
            }.onFailure { error ->
                Log.e("AcademyBackend", "Academy query failed", error)
                allAcademies = emptyList()
                mutableState.value = mutableState.value!!.copy(items = emptyList(), loading = false,
                    error = BackendErrors.message(error))
            }
        }
        observeReviews()
    }

    private fun observeReviews() {
        reviewRegistration = FirebaseFirestore.getInstance().collection("reviews")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                reviewRatings = snapshot.documents
                    .mapNotNull { doc ->
                        val id = doc.getString("academyId") ?: return@mapNotNull null
                        val rating = (doc.get("rating") as? Number)?.toDouble()
                            ?: return@mapNotNull null
                        id to rating
                    }
                    .groupBy({ it.first }, { it.second })
                mutableState.value = mutableState.value!!.copy(
                    items = search.applyTo(allAcademies, reviewRatings)
                )
            }
    }

    fun updateSearch(value: AcademySearch) {
        preferences.save(value)
        mutableState.value = mutableState.value!!.copy(
            search = value, items = value.applyTo(allAcademies, reviewRatings)
        )
    }

    fun searchAll(keyword: String): List<Academy> =
        AcademySearch(keyword = keyword).applyTo(allAcademies, reviewRatings)

    fun retry() { stop(); start() }

    fun stop() {
        registration?.remove()
        registration = null
        reviewRegistration?.remove()
        reviewRegistration = null
    }

    override fun onCleared() { stop() }
}
