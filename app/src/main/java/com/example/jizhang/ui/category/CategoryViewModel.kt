package com.example.jizhang.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class PrimaryCategoryWithChildren(
    val primary: CategoryEntity,
    val children: List<CategoryEntity>
)

data class CategoryUiState(
    val selectedType: Int = RecordType.EXPENSE,
    val categoryTree: List<PrimaryCategoryWithChildren> = emptyList()
)

class CategoryViewModel(
    private val categoryRepo: CategoryRepo = ServiceLocator.categoryRepo
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoryUiState())
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    init {
        loadCategories()
    }

    fun selectType(type: Int) {
        _uiState.value = _uiState.value.copy(selectedType = type)
        loadCategories()
    }

    private fun loadCategories() {
        viewModelScope.launch {
            categoryRepo.allActiveCategories.collect { allCats ->
                val type = _uiState.value.selectedType
                val filtered = allCats.filter { it.type == type }
                val primaries = filtered.filter { it.parentId == null }
                val childrenMap = filtered.filter { it.parentId != null }.groupBy { it.parentId }

                val tree = primaries.map { primary ->
                    PrimaryCategoryWithChildren(
                        primary = primary,
                        children = childrenMap[primary.id] ?: emptyList()
                    )
                }

                _uiState.value = _uiState.value.copy(categoryTree = tree)
            }
        }
    }

    fun addCategory(parentId: Long?, name: String, icon: String, colorArgb: Int) {
        viewModelScope.launch {
            categoryRepo.addCategory(
                parentId = parentId,
                name = name,
                icon = icon,
                colorArgb = colorArgb,
                type = _uiState.value.selectedType
            )
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            categoryRepo.updateCategory(category)
        }
    }

    // 软删除
    fun hideCategory(id: Long) {
        viewModelScope.launch {
            categoryRepo.hideCategory(id)
        }
    }
}
