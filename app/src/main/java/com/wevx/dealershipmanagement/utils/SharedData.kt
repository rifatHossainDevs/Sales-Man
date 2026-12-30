package com.wevx.dealershipmanagement.utils

import com.wevx.dealershipmanagement.domain.models.CartItem

object SharedData {
    var selectedProductList: List<CartItem> = emptyList()
    var companyName: String = ""
}