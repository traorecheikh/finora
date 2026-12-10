package com.finora.app.features.categories

import com.finora.app.core.ui.frTypo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.repository.CategoryRemoval
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.usecase.category.DeleteCategoryUseCase
import com.finora.app.domain.usecase.category.MergeCategoriesUseCase
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shown in the confirm dialog before deleting/merging. */
data class CategoryDeletionPreview(
    val category: Category,
    /** Transactions that will move to the other category. */
    val affectedTransactions: Int,
    /** The fallback category ("Sans catégorie") cannot be deleted. */
    val isProtected: Boolean
)

sealed interface CategoryEvent {
    /** Show [message] with an "Annuler" action calling [CategoriesViewModel.undoRemoval]. */
    data class Removed(val removal: CategoryRemoval, val message: String) : CategoryEvent
    data class Message(val text: String) : CategoryEvent
}

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val repository: CategoryRepository,
    private val deleteCategoryUseCase: DeleteCategoryUseCase,
    private val mergeCategoriesUseCase: MergeCategoriesUseCase,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) : ViewModel() {
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()


    val categories: StateFlow<List<Category>> = repository.getAllCategories()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _pendingDeletion = MutableStateFlow<CategoryDeletionPreview?>(null)
    /** Set by [requestDelete]; the UI shows a confirm dialog while non-null. */
    val pendingDeletion: StateFlow<CategoryDeletionPreview?> = _pendingDeletion.asStateFlow()

    private val _lastRemoval = MutableStateFlow<CategoryRemoval?>(null)
    val lastRemoval: StateFlow<CategoryRemoval?> = _lastRemoval.asStateFlow()

    private val _events = MutableSharedFlow<CategoryEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<CategoryEvent> = _events.asSharedFlow()

    private val busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = busy.asStateFlow()

    fun addCategory(name: String, icon: String) {
        viewModelScope.launch {
            repository.insertCategory(Category(name = name, icon = icon))
            saveSignal.saved()
        }
    }

    /** Number of transactions that a delete/merge of [categoryId] would move. */
    suspend fun affectedTransactionCount(categoryId: Long): Int =
        deleteCategoryUseCase.affectedTransactionCount(categoryId)

    /** Step 1: compute the preview (count of affected transactions) for the dialog. */
    fun requestDelete(category: Category) {
        viewModelScope.launch {
            _pendingDeletion.value = CategoryDeletionPreview(
                category = category,
                affectedTransactions = deleteCategoryUseCase.affectedTransactionCount(category.id),
                isProtected = category.id == resolveDefaultCategoryIdUseCase()
            )
        }
    }

    fun cancelDelete() {
        _pendingDeletion.value = null
    }

    /**
     * Step 2: deletes in one DB transaction. Transactions, rules, templates and debts
     * move to [moveTransactionsToId] (or "Sans catégorie"); with an explicit target,
     * budgets and merchant learning follow, otherwise they are removed.
     */
    fun deleteCategory(category: Category, moveTransactionsToId: Long? = null) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        _pendingDeletion.value = null
        viewModelScope.launch {
            try {
                val removal = deleteCategoryUseCase(category.id, moveTransactionsToId)
                if (removal == null) {
                    _events.emit(CategoryEvent.Message("Cette catégorie sert par défaut : elle ne peut pas être supprimée.".frTypo()))
                } else {
                    _lastRemoval.value = removal
                    // Name it and say where its operations went: the undo is then an informed choice.
                    val moved = removal.transactionIds.size
                    val tail = when (moved) {
                        0 -> ""
                        1 -> " · 1 opération déplacée"
                        else -> " · $moved opérations déplacées"
                    }
                    _events.emit(CategoryEvent.Removed(removal, "« ${removal.category.name} » supprimée$tail".frTypo()))
                }
            } finally {
                busy.value = false
            }
        }
    }

    /** Moves everything from [sourceId] into [targetId] and deletes the source. */
    fun mergeCategories(sourceId: Long, targetId: Long) {
        if (sourceId == targetId) return
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                val removal = if (sourceId == resolveDefaultCategoryIdUseCase()) null
                else mergeCategoriesUseCase(sourceId, targetId)
                if (removal == null) {
                    _events.emit(CategoryEvent.Message("Impossible de fusionner avec la catégorie par défaut."))
                } else {
                    _lastRemoval.value = removal
                    _events.emit(CategoryEvent.Removed(removal, "Catégories fusionnées"))
                }
            } finally {
                busy.value = false
            }
        }
    }

    /** Restores the last deleted/merged category (same id) and all its references. */
    fun undoRemoval(removal: CategoryRemoval? = _lastRemoval.value) {
        val toRestore = removal ?: return
        _lastRemoval.value = null
        viewModelScope.launch { deleteCategoryUseCase.undo(toRestore) }
    }

    fun updateCategory(category: Category) {
        viewModelScope.launch {
            // insertCategory uses IGNORE: an edit must replace the row.
            repository.updateCategory(category)
            saveSignal.saved()
        }
    }
}
