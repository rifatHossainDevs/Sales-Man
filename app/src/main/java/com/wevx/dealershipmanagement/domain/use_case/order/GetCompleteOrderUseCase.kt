package com.wevx.dealershipmanagement.domain.use_case.order

import com.wevx.dealershipmanagement.core.common.Resource
import com.wevx.dealershipmanagement.domain.models.PendingAndCompleteOrderModel
import com.wevx.dealershipmanagement.domain.repository.order.OrderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class GetCompleteOrderUseCase @Inject constructor(
    private val orderRepository: OrderRepository
) {
    operator fun invoke(customerId: String, paymentStatus: String): Flow<Resource<List<PendingAndCompleteOrderModel>>> = flow {
        try {
            emit(Resource.Loading())

            val response = orderRepository.getOrdersByCustomer(customerId)

            if (response.isSuccessful) {
                val allOrders = response.body()?.data.orEmpty().filterNotNull()
                // An order is complete ONLY when BOTH payment is Paid AND shipment is Delivered
                val completeOrders = allOrders
                    .filter {
                        it.paymentStatus == "Paid" && it.shipmentStatus == "Delivered"
                    }
                    .sortedByDescending { it.createdAt ?: "" }
                    .map {
                        PendingAndCompleteOrderModel(
                            id = it.id ?: "",
                            customerId = it.customerId ?: "",
                            salesmanId = it.salesmanId ?: "",
                            invoiceNumber = it.invoiceNumber ?: "",
                            shipmentDate = it.expectedShipDate ?: "",
                            paymentStatus = "${it.paymentStatus ?: "Paid"} • ${it.shipmentStatus ?: "Delivered"}",
                            shipmentAddress = it.shippingAddress ?: "",
                            totalPrice = (it.totalPrice ?: 0.0).toString(),
                            due = (it.paymentDue ?: 0.0).toString()
                        )
                    }

                emit(Resource.Success(data = completeOrders))
            } else if (response.code() == 404) {
                emit(Resource.Success(data = emptyList()))
            } else {
                emit(Resource.Error("Complete fetch failed: ${response.message()}"))
            }

        } catch (e: Exception) {
            emit(Resource.Error("An error occurred: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }
}
