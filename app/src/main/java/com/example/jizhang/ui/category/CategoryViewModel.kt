package com.example.jizhang.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jizhang.data.db.entity.CategoryEntity
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.data.repo.CategoryRepo
import com.example.jizhang.di.ServiceLocator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

    private val _selectedType = MutableStateFlow(RecordType.EXPENSE)
    private val _uiState = MutableStateFlow(CategoryUiState())
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    private val _message = MutableSharedFlow<String>()
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        observeCategories()
    }

    fun selectType(type: Int) {
        _selectedType.value = type
    }

    private fun observeCategories() {
        viewModelScope.launch {
            combine(_selectedType, categoryRepo.allActiveCategories) { type, allCats ->
                val comparator = compareBy<CategoryEntity> { it.sortOrder }.thenBy { it.id }
                val filtered = allCats.filter { it.type == type }
                val primaries = filtered.filter { it.parentId == null }.sortedWith(comparator)
                val childrenMap = filtered
                    .filter { it.parentId != null }
                    .groupBy { it.parentId }
                    .mapValues { (_, list) -> list.sortedWith(comparator) }

                val tree = primaries.map { primary ->
                    PrimaryCategoryWithChildren(
                        primary = primary,
                        children = childrenMap[primary.id] ?: emptyList()
                    )
                }
                CategoryUiState(selectedType = type, categoryTree = tree)
            }.collect { state ->
                _uiState.value = state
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
                type = _selectedType.value
            )
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            categoryRepo.updateCategory(category)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun moveSubCategory(parentId: Long, fromIndex: Int, toIndex: Int) {
        val group = _uiState.value.categoryTree.find { it.primary.id == parentId } ?: return
        val list = group.children.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        viewModelScope.launch {
            categoryRepo.updateCategoryOrders(list)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun reorderSubCategories(parentId: Long, orderedChildren: List<CategoryEntity>) {
        if (orderedChildren.size < 2) return
        val valid = orderedChildren.filter { it.parentId == parentId }
        if (valid.size != orderedChildren.size) return
        viewModelScope.launch {
            categoryRepo.updateCategoryOrders(valid)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun movePrimaryCategory(fromIndex: Int, toIndex: Int) {
        val primaries = _uiState.value.categoryTree.map { it.primary }.toMutableList()
        if (fromIndex !in primaries.indices || toIndex !in primaries.indices || fromIndex == toIndex) return
        val item = primaries.removeAt(fromIndex)
        primaries.add(toIndex, item)
        viewModelScope.launch {
            categoryRepo.updateCategoryOrders(primaries)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    fun reorderPrimaryCategories(orderedPrimaries: List<CategoryEntity>) {
        if (orderedPrimaries.size < 2) return
        val valid = orderedPrimaries.filter { it.parentId == null }
        if (valid.size != orderedPrimaries.size) return
        viewModelScope.launch {
            categoryRepo.updateCategoryOrders(valid)
            ServiceLocator.notifyCloudDataChangedIfInitialized()
        }
    }

    suspend fun countRecordsForCategory(categoryId: Long): Int {
        return categoryRepo.countRecordsForCategory(categoryId)
    }

    // 软删除（仅隐藏，保留原记录）
    fun hideCategory(id: Long, categoryName: String? = null) {
        viewModelScope.launch {
            try {
                categoryRepo.hideCategory(id)
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                if (!categoryName.isNullOrBlank()) {
                    _message.emit("已隐藏「$categoryName」（历史流水已保留）")
                }
            } catch (e: Exception) {
                _message.emit("隐藏失败: ${e.message}")
            }
        }
    }

    // 将二级分类的历史流水原子转移至目标二级分类，然后隐藏原二级分类
    fun migrateAndHideSubCategory(source: CategoryEntity, target: CategoryEntity) {
        viewModelScope.launch {
            try {
                val migrated = categoryRepo.migrateRecordsAndHideSubCategory(
                    sourceCategoryId = source.id,
                    targetCategoryId = target.id
                )
                ServiceLocator.notifyCloudDataChangedIfInitialized()
                val msg = if (migrated > 0) {
                    "已将 $migrated 条记录转移至「${target.name}」并隐藏「${source.name}」"
                } else {
                    "已隐藏「${source.name}」（原分类暂无历史记录）"
                }
                _message.emit(msg)
            } catch (e: Exception) {
                _message.emit("转移记录失败: ${e.message}")
            }
        }
    }
}
