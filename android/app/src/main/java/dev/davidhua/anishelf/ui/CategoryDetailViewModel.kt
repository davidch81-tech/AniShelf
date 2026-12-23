package dev.davidhua.anishelf.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.CategoryEntity
import dev.davidhua.anishelf.data.EntryEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CategoryDetailViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = (app as AniShelfApp).container.repository
    private val categoryId: Long = state.get<Long>("categoryId") ?: 0L

    val category: StateFlow<CategoryEntity?> = repository.observeCategories()
        .map { list -> list.firstOrNull { it.id == categoryId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val entries: StateFlow<List<EntryEntity>> =
        combine(repository.observeEntries(), repository.observeCategoryRefs()) { all, refs ->
            val ids = refs.filter { it.categoryId == categoryId }.map { it.entryId }.toSet()
            all.filter { ids.contains(it.id) }.sortedBy { it.title.lowercase() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
