package com.sierracode.norte.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Loaded<T>(val data: T) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val message: String, val canRetry: Boolean = true) : UiState<Nothing>
}

fun <T> Flow<T>.asUiState(
    errorMessage: String,
    isEmpty: (T) -> Boolean = { false },
    emitLoading: () -> Boolean = { true }
): Flow<UiState<T>> = map { value ->
    if (isEmpty(value)) UiState.Empty else UiState.Loaded(value)
}.onStart {
    if (emitLoading()) emit(UiState.Loading)
}.catch { cause ->
    if (cause is CancellationException) throw cause
    emit(UiState.Error(errorMessage))
}
