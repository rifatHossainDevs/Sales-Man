package com.wevx.dealershipmanagement.presentation.order.sellerPendingOrder

import android.view.View
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.wevx.dealershipmanagement.core.common.BaseFragment
import com.wevx.dealershipmanagement.databinding.FragmentTodaysDeliveryBinding
import com.wevx.dealershipmanagement.presentation.adapter.PendingOrderOfSellerAdapter
import com.wevx.dealershipmanagement.presentation.auth.profile.GetProfileViewModel
import com.wevx.dealershipmanagement.presentation.orderDetails.OrderDetailsViewModel
import com.wevx.dealershipmanagement.utils.InvoiceDialogHelper
import com.wevx.dealershipmanagement.utils.TokenManager
import com.wevx.dealershipmanagement.utils.collectInLifecycle
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class TodaysDeliveryFragment : BaseFragment<FragmentTodaysDeliveryBinding>(
    FragmentTodaysDeliveryBinding::inflate
), PendingOrderOfSellerAdapter.SellerPendingOrderHandleClickListener {
    private val pendingOderViewModel: SellerPendingOrderViewModel by viewModels()
    private val profileViewModel: GetProfileViewModel by viewModels()
    private val orderDetailsViewModel: OrderDetailsViewModel by viewModels()
    lateinit var pendingOrderAdapter: PendingOrderOfSellerAdapter
    private var sellerId: String = ""
    private var pendingInvoiceOrderId: String? = null
    private var pendingInvoiceCustomerId: String = ""

    override fun setAllClickListener() {
        val tokenManager = TokenManager(requireContext())
        val token = tokenManager.getAccessToken().orEmpty()
        profileViewModel.getProfile("Bearer $token")
    }

    override fun onResume() {
        super.onResume()
        if (sellerId.isNotBlank()) {
            pendingOderViewModel.sellerPendingOrder(sellerId, "Pending")
        }
    }

    override fun allObserver() {
        profileObserver()
        pendingOrderObserver()
        invoiceDetailsObserver()
    }

    private fun invoiceDetailsObserver() {
        orderDetailsViewModel.orderDetailsStateDemo.collectInLifecycle(viewLifecycleOwner) { state ->
            val targetId = pendingInvoiceOrderId ?: return@collectInLifecycle
            if (state.loading) {
                loading.show()
                return@collectInLifecycle
            }
            loading.dismiss()
            state.error?.let {
                pendingInvoiceOrderId = null
                android.widget.Toast.makeText(
                    requireContext(),
                    "Unable to load invoice: $it",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            state.data?.data?.let { orderData ->
                pendingInvoiceOrderId = null
                InvoiceDialogHelper.showInvoiceDialog(
                    context = requireContext(),
                    order = orderData
                ) {
                    selectPendingOrder(targetId, pendingInvoiceCustomerId)
                }
            }
        }
    }

    private fun pendingOrderObserver() {
        pendingOderViewModel.sellerPendingState.collectInLifecycle(viewLifecycleOwner) { sellerPendingState ->
            if (sellerPendingState.loading) {
                loading.show()
                return@collectInLifecycle
            }

            sellerPendingState.error?.let {
                loading.dismiss()
                binding.rvTodaysDelivery.visibility = View.INVISIBLE
                binding.tvNoPendingOrder.visibility = View.VISIBLE
            }

            sellerPendingState.data?.let { order ->
                loading.dismiss()
                if (order.isNotEmpty()) {
                    binding.rvTodaysDelivery.visibility = View.VISIBLE
                    binding.tvNoPendingOrder.visibility = View.GONE
                    pendingOrderAdapter = PendingOrderOfSellerAdapter(order, this)
                    binding.rvTodaysDelivery.adapter = pendingOrderAdapter
                } else {
                    binding.rvTodaysDelivery.visibility = View.INVISIBLE
                    binding.tvNoPendingOrder.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun profileObserver() {
        profileViewModel.profileState.collectInLifecycle(viewLifecycleOwner) { profileState ->
            if (profileState.loading) return@collectInLifecycle

            profileState.error?.let {
                binding.rvTodaysDelivery.visibility = View.INVISIBLE
                binding.tvNoPendingOrder.visibility = View.VISIBLE
            }

            profileState.data?.let {
                sellerId = it.id
                pendingOderViewModel.sellerPendingOrder(sellerId, "Pending")
            }
        }
    }

    override fun selectPendingOrder(pendingOderId: String, customerId: String) {
        val action =
            TodaysDeliveryFragmentDirections.actionTodaysDeliveryFragmentToOrderDetailsFragment(
                pendingOderId,
                customerId
            )
        findNavController().navigate(action)
    }

    override fun viewSellerOrderInvoice(orderId: String, customerId: String) {
        pendingInvoiceOrderId = orderId
        pendingInvoiceCustomerId = customerId
        orderDetailsViewModel.getOderDetailsDEMO(orderId)
    }
}
