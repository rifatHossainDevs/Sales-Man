package com.wevx.dealershipmanagement.presentation.home.getStoreOwnerByArea

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wevx.dealershipmanagement.core.common.Resource
import com.wevx.dealershipmanagement.domain.use_case.storeOwner.DeleteStoreOwnerUseCase
import com.wevx.dealershipmanagement.domain.use_case.storeOwner.GetStoreOwnerByAreaUseCase
import com.wevx.dealershipmanagement.domain.use_case.storeOwner.UpdateStoreOwnerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class StoreOwnerViewModel @Inject constructor(
    private val storeOwnerUseCase: GetStoreOwnerByAreaUseCase,
    private val updateStoreOwnerUseCase: UpdateStoreOwnerUseCase,
    private val deleteStoreOwnerUseCase: DeleteStoreOwnerUseCase
) : ViewModel() {

    private val _storeOwnerState = MutableStateFlow(StoreOwnerDataState())
    val storeOwnerState: StateFlow<StoreOwnerDataState> = _storeOwnerState

    private val _updateStoreState = MutableStateFlow(StoreActionDataState())
    val updateStoreState: StateFlow<StoreActionDataState> = _updateStoreState

    private val _deleteStoreState = MutableStateFlow(StoreActionDataState())
    val deleteStoreState: StateFlow<StoreActionDataState> = _deleteStoreState

    fun getStoreOwnerByArea(areaId: Int) {
        viewModelScope.launch {
            _storeOwnerState.value = StoreOwnerDataState(loading = true)
            storeOwnerUseCase.invoke(areaId).collect { response ->
                when (response) {
                    is Resource.Success -> {
                        _storeOwnerState.value = StoreOwnerDataState(data = response.data)
                    }
                    is Resource.Loading -> {
                        _storeOwnerState.value = StoreOwnerDataState(loading = true)
                    }
                    is Resource.Error -> {
                        _storeOwnerState.value = StoreOwnerDataState(error = response.message)
                    }
                }
            }
        }
    }

    fun updateStore(
        storeId: String,
        storeName: String,
        storeOwnerName: String,
        phone: String,
        address: String,
        areaNo: String,
        subDisNo: String,
        coordinate1: String?,
        coordinate2: String?,
        avatarFile: File?,
        storePictureFile: File?
    ) {
        viewModelScope.launch {
            _updateStoreState.value = StoreActionDataState(loading = true)
            updateStoreOwnerUseCase(
                storeId = storeId,
                storeName = storeName,
                storeOwnerName = storeOwnerName,
                phone = phone,
                address = address,
                areaNo = areaNo,
                subDisNo = subDisNo,
                coordinate1 = coordinate1,
                coordinate2 = coordinate2,
                avatarFile = avatarFile,
                storePictureFile = storePictureFile
            ).collect { response ->
                when (response) {
                    is Resource.Loading -> {
                        _updateStoreState.value = StoreActionDataState(loading = true)
                    }
                    is Resource.Success -> {
                        _updateStoreState.value = StoreActionDataState(
                            successMessage = response.data?.message ?: "Store updated successfully"
                        )
                    }
                    is Resource.Error -> {
                        _updateStoreState.value = StoreActionDataState(
                            error = response.message ?: "Failed to update store"
                        )
                    }
                }
            }
        }
    }

    fun deleteStore(storeId: String) {
        viewModelScope.launch {
            _deleteStoreState.value = StoreActionDataState(loading = true)
            deleteStoreOwnerUseCase(storeId).collect { response ->
                when (response) {
                    is Resource.Loading -> {
                        _deleteStoreState.value = StoreActionDataState(loading = true)
                    }
                    is Resource.Success -> {
                        _deleteStoreState.value = StoreActionDataState(
                            successMessage = response.data?.message ?: "Store deleted successfully"
                        )
                    }
                    is Resource.Error -> {
                        _deleteStoreState.value = StoreActionDataState(
                            error = response.message ?: "Failed to delete store"
                        )
                    }
                }
            }
        }
    }

    fun resetUpdateState() {
        _updateStoreState.value = StoreActionDataState()
    }

    fun resetDeleteState() {
        _deleteStoreState.value = StoreActionDataState()
    }
}
