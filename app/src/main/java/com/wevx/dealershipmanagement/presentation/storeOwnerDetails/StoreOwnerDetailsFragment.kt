package com.wevx.dealershipmanagement.presentation.storeOwnerDetails

import android.annotation.SuppressLint
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.bumptech.glide.Glide
import com.wevx.dealershipmanagement.R
import com.wevx.dealershipmanagement.core.common.BaseFragment
import com.wevx.dealershipmanagement.databinding.FragmentStoreOwnerDetailsBinding
import com.wevx.dealershipmanagement.presentation.adapter.CompleteOrderAdapter
import com.wevx.dealershipmanagement.presentation.adapter.PendingOrderAdapter
import com.wevx.dealershipmanagement.presentation.order.completeOrder.CompleteOrderViewModel
import com.wevx.dealershipmanagement.presentation.order.pendingOrder.PendingOrderViewModel
import com.wevx.dealershipmanagement.presentation.orderDetails.OrderDetailsViewModel
import com.wevx.dealershipmanagement.utils.InvoiceDialogHelper
import com.wevx.dealershipmanagement.utils.collectInLifecycle
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class StoreOwnerDetailsFragment : BaseFragment<FragmentStoreOwnerDetailsBinding>(
    FragmentStoreOwnerDetailsBinding::inflate
), PendingOrderAdapter.PendingHandleClickListener,
    CompleteOrderAdapter.CompleteHandleClickListener {
    private val pendingOrderViewModel: PendingOrderViewModel by viewModels()
    private val completeOrderViewModel: CompleteOrderViewModel by viewModels()
    private lateinit var pendingOrderAdapter: PendingOrderAdapter
    private lateinit var completeOrderAdapter: CompleteOrderAdapter
    private val storeOwnerByIdViewModel: GetStoreByIdViewModel by viewModels()
    private val orderDetailsViewModel: OrderDetailsViewModel by viewModels()
    private var pendingInvoiceOrderId: String? = null
    private var currentStoreName: String = ""
    lateinit var customerId: String
    private val args: StoreOwnerDetailsFragmentArgs by navArgs()

    override fun setAllClickListener() {
        val userId = args.id
        customerId = args.id
        Log.d("TAG", "customerId: $customerId")
        pendingOrderViewModel.getPendingAndCompleteOder(userId, "Pending")
        completeOrderViewModel.getPendingAndCompleteOder(userId, "Paid")
        Log.d("complete", "setAllClickListener: $userId")

        allButtonClickListener()
    }

    override fun onResume() {
        super.onResume()
        if (::customerId.isInitialized && customerId.isNotBlank()) {
            pendingOrderViewModel.getPendingAndCompleteOder(customerId, "Pending")
            completeOrderViewModel.getPendingAndCompleteOder(customerId, "Paid")
        }
    }

    private fun allButtonClickListener() {
        val userId = args.id
        binding.btnCreateOrder.setOnClickListener {
            val action =
                StoreOwnerDetailsFragmentDirections.actionStoreOwnerDetailsFragmentToProductsFragment(
                    userId
                )
            findNavController().navigate(action)
        }
        storeOwnerByIdViewModel.getStoreById(userId)
    }

    override fun allObserver() {
        pendingOderObserver()
        completeOderObserver()
        storeOwnerByIdObserver()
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
                Toast.makeText(requireContext(), "Unable to load invoice: $it", Toast.LENGTH_SHORT).show()
            }
            state.data?.data?.let { orderData ->
                if (orderData.id == targetId || orderData.invoiceNumber != null) {
                    pendingInvoiceOrderId = null
                    InvoiceDialogHelper.showInvoiceDialog(
                        context = requireContext(),
                        order = orderData,
                        storeDisplayName = currentStoreName
                    ) {
                        selectPendingOrder(targetId)
                    }
                }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun completeOderObserver() {
        completeOrderViewModel.completeOrderState.collectInLifecycle(viewLifecycleOwner) { completeOrderState ->

            if (completeOrderState.loading) {
                loading.show()
                return@collectInLifecycle
            }

            completeOrderState.error?.let {
                loading.dismiss()
                binding.rvCompleteOrder.visibility = View.INVISIBLE
                binding.tvNoCompleteOrder.visibility = View.VISIBLE
            }

            completeOrderState.data?.let { completeOrderList ->
                loading.dismiss()
                if (completeOrderList.isNotEmpty()) {
                    binding.rvCompleteOrder.visibility = View.VISIBLE
                    binding.tvNoCompleteOrder.visibility = View.GONE
                    completeOrderAdapter = CompleteOrderAdapter(completeOrderList, this)
                    binding.rvCompleteOrder.adapter = completeOrderAdapter
                } else {
                    binding.rvCompleteOrder.visibility = View.INVISIBLE
                    binding.tvNoCompleteOrder.visibility = View.VISIBLE
                }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun pendingOderObserver() {
        pendingOrderViewModel.pendingOrderState.collectInLifecycle(viewLifecycleOwner) { pendingOrderState ->
            if (pendingOrderState.loading) {
                loading.show()
                return@collectInLifecycle
            }

            pendingOrderState.error?.let {
                loading.dismiss()
                binding.rvPendingOrder.visibility = View.INVISIBLE
                binding.tvNoPendingOrder.visibility = View.VISIBLE
            }
            pendingOrderState.data?.let { pendingOrderList ->
                loading.dismiss()
                if (pendingOrderList.isNotEmpty()) {
                    binding.rvPendingOrder.visibility = View.VISIBLE
                    binding.tvNoPendingOrder.visibility = View.GONE
                    pendingOrderAdapter = PendingOrderAdapter(pendingOrderList, this)
                    binding.rvPendingOrder.adapter = pendingOrderAdapter
                } else {
                    binding.rvPendingOrder.visibility = View.INVISIBLE
                    binding.tvNoPendingOrder.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun storeOwnerByIdObserver() {
        storeOwnerByIdViewModel.getStoreByIdState.collectInLifecycle(viewLifecycleOwner) { storeOwnerByIdState ->
            if (storeOwnerByIdState.loading) return@collectInLifecycle
            storeOwnerByIdState.error?.let {
                Toast.makeText(requireContext(), "Error: $it", Toast.LENGTH_SHORT).show()
            }

            storeOwnerByIdState.data?.let {
                currentStoreName = it.storeName.uppercase()
                binding.apply {
                    tvStoreName.text = it.storeName.uppercase()
                    tvOwnerName.text = it.storeOwnerName
                    tvStorePhone.text = if (it.phone.isNotBlank()) "📞 ${it.phone}" else "📞 N/A"
                    tvAddress.text = it.address
                    val imageUrl = it.storeImg.ifBlank { it.storeOwnerAvatar }
                    Glide.with(requireContext())
                        .load(imageUrl.replace("http://", "https://"))
                        .placeholder(R.drawable.ic_store_24)
                        .error(R.drawable.ic_store_24)
                        .into(ivStoreOwner)
                }
            }
        }
    }

    override fun selectPendingOrder(pendingOderId: String) {
        val action =
            StoreOwnerDetailsFragmentDirections.actionStoreOwnerDetailsFragmentToOrderDetailsFragment(
                pendingOderId, customerId
            )
        findNavController().navigate(action)
    }

    override fun viewPendingOrderInvoice(pendingOrderId: String) {
        pendingInvoiceOrderId = pendingOrderId
        orderDetailsViewModel.getOderDetailsDEMO(pendingOrderId)
    }

    override fun selectCompleteOrder(completeOrderid: String) {
        val action =
            StoreOwnerDetailsFragmentDirections.actionStoreOwnerDetailsFragmentToOrderDetailsFragment(
                completeOrderid, customerId
            )
        findNavController().navigate(action)
    }

    override fun viewCompleteOrderInvoice(completeOrderId: String) {
        pendingInvoiceOrderId = completeOrderId
        orderDetailsViewModel.getOderDetailsDEMO(completeOrderId)
    }
}
