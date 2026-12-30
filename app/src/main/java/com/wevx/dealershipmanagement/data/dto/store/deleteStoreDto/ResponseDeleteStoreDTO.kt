package com.wevx.dealershipmanagement.data.dto.store.deleteStoreDto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
data class ResponseDeleteStoreDTO(
    @SerializedName("data")
    val data: Data? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("statusCode")
    val statusCode: Int? = null,
    @SerializedName("success")
    val success: Boolean? = null
) {
    @Keep
    class Data
}
