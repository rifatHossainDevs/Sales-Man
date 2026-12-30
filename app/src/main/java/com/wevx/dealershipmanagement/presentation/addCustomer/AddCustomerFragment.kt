package com.wevx.dealershipmanagement.presentation.addCustomer

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.bumptech.glide.Glide
import com.github.dhaval2404.imagepicker.ImagePicker
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.wevx.dealershipmanagement.R
import com.wevx.dealershipmanagement.core.common.BaseFragment
import com.wevx.dealershipmanagement.databinding.FragmentAddCustomerBinding
import com.wevx.dealershipmanagement.domain.models.AreaModel
import com.wevx.dealershipmanagement.domain.models.DistrictModel
import com.wevx.dealershipmanagement.domain.models.Divisions
import com.wevx.dealershipmanagement.domain.models.StoreOwnerModel
import com.wevx.dealershipmanagement.domain.models.SubDistrictModel
import com.wevx.dealershipmanagement.presentation.adapter.CustomSpinnerAdapter
import com.wevx.dealershipmanagement.presentation.auth.profile.GetProfileViewModel
import com.wevx.dealershipmanagement.presentation.createStoreOwner.CreateStoreViewModel
import com.wevx.dealershipmanagement.presentation.home.getArea.AreaViewModel
import com.wevx.dealershipmanagement.presentation.home.getDistrict.DistrictViewModel
import com.wevx.dealershipmanagement.presentation.home.getDivision.DivisionViewModel
import com.wevx.dealershipmanagement.presentation.home.getStoreOwnerByArea.StoreOwnerViewModel
import com.wevx.dealershipmanagement.presentation.home.getSubDistrict.SubDistrictViewModel
import com.wevx.dealershipmanagement.utils.LocalDatabase.divisions
import com.wevx.dealershipmanagement.utils.TokenManager
import com.wevx.dealershipmanagement.utils.areAllPermissionGranted
import com.wevx.dealershipmanagement.utils.collectInLifecycle
import com.wevx.dealershipmanagement.utils.extract
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class AddCustomerFragment :
    BaseFragment<FragmentAddCustomerBinding>(FragmentAddCustomerBinding::inflate) {

    private val args: AddCustomerFragmentArgs by navArgs()
    private val editingStore: StoreOwnerModel? get() = args.storeToEdit
    private val isEditMode: Boolean get() = editingStore != null

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLatitude: Double? = null
    private var currentLongitude: Double? = null

    private val divisionViewModel: DivisionViewModel by viewModels()
    private val districtViewModel: DistrictViewModel by viewModels()
    private val subDistrictViewModel: SubDistrictViewModel by viewModels()
    private val areaViewModel: AreaViewModel by viewModels()
    private val createStoreViewModel: CreateStoreViewModel by viewModels()
    private val storeOwnerViewModel: StoreOwnerViewModel by viewModels()
    private val currentUserViewModel: GetProfileViewModel by viewModels()

    private var selectedDivisionId: Int? = null
    private var selectedDistrictId: Int? = null
    private var selectedSubDistrictId: Int? = null
    private var selectedAreaId: Int? = null

    private var pendingDivisionId: Int? = null
    private var pendingDistrictId: Int? = null
    private var pendingSubDistrictId: Int? = null
    private var pendingAreaNo: Int? = null

    private var storeOwnerImageUri: Uri? = null
    private var storeImageUri: Uri? = null
    lateinit var currentUser: String
    lateinit var token: String
    lateinit var tokenManager: TokenManager

    var hasStoreUri: Boolean = false
    var hasStoreOwnerUri: Boolean = false

    private enum class ImageType {
        STORE_OWNER, STORE
    }

    private var currentImageType: ImageType? = null
    private var currentDivisions: List<Divisions> = emptyList()
    private var currentDistricts: List<DistrictModel> = emptyList()
    private var currentSubdistricts: List<SubDistrictModel> = emptyList()
    private var currentAreaList: List<AreaModel> = emptyList()

    private val permissionRequest: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions.all { it.value }) {
                if (!isEditMode || currentLatitude == null || currentLongitude == null) {
                    getCurrentLocation(forceFresh = false)
                }
            } else {
                var permanentlyDenied = false
                permissionList.forEach { permission ->
                    if (ActivityCompat.checkSelfPermission(
                            requireContext(), permission
                        ) != PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(
                            permission
                        )
                    ) {
                        permanentlyDenied = true
                    }
                }

                if (permanentlyDenied) {
                    showOpenSettingsDialog()
                } else {
                    Toast.makeText(requireContext(), "Permissions denied", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (!isEditMode || currentLatitude == null || currentLongitude == null) {
            permissionRequest.launch(permissionList)
        }
        divisionViewModel.getDivisions()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun setAllClickListener() {
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())
        tokenManager = TokenManager(requireContext())
        token = tokenManager.getAccessToken().toString()

        prefillIfEditMode()
        toggleSpinners()
        allButtonClickListener()

        if (!isEditMode) {
            currentUserViewModel.getProfile(token)
        }
    }

    private fun prefillIfEditMode() {
        val store = editingStore ?: return

        binding.tvTitle.text = "Update Store"
        binding.btnCreateCustomer.text = "Update Store"
        binding.btnUploadImageStoreOwner.text = "Change Owner Photo"
        binding.btnUploadImageStore.text = "Change Store Photo"

        binding.etUserName.setText(store.storeOwnerName)
        binding.etPhoneNumber.setText(store.phone)
        binding.etStoreName.setText(store.storeName)
        binding.etStoreAddress.setText(store.address)

        if (store.storeOwnerAvatar.isNotBlank()) {
            Glide.with(this)
                .load(store.storeOwnerAvatar.replace("http://", "https://"))
                .placeholder(R.drawable.ic_profile_image_24)
                .error(R.drawable.ic_profile_image_24)
                .into(binding.ivStoreOwner)
        }

        if (store.storeImg.isNotBlank()) {
            Glide.with(this)
                .load(store.storeImg.replace("http://", "https://"))
                .placeholder(R.drawable.ic_store_24)
                .error(R.drawable.ic_store_24)
                .into(binding.ivUserStore)
        }

        // Existing store already has images; allow immediate editing of all fields & spinners
        hasStoreOwnerUri = true
        hasStoreUri = true

        currentLatitude = store.coordinates?.getOrNull(0)?.toDoubleOrNull()
        currentLongitude = store.coordinates?.getOrNull(1)?.toDoubleOrNull()
        renderGpsCoordinates()

        pendingDivisionId = args.divisionId.takeIf { it > 0 }
        pendingDistrictId = args.districtId.takeIf { it > 0 }
        pendingSubDistrictId = args.subDistrictId.takeIf { it > 0 }
            ?: store.subDisNo.takeIf { it > 0 }
        pendingAreaNo = store.areaNo.takeIf { it > 0 }
    }

    private fun renderGpsCoordinates() {
        val lat = currentLatitude
        val lng = currentLongitude
        binding.tvGpsCoordinates.text = if (lat != null && lng != null) {
            "GPS: %.5f, %.5f".format(lat, lng)
        } else {
            "GPS: Not set yet"
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun toggleSpinners() {
        val spinners = listOf(
            binding.spinnerDivision,
            binding.spinnerDistrict,
            binding.spinnerSubdistrict,
            binding.spinnerArea
        )

        if (isEditMode || (hasStoreUri && hasStoreOwnerUri)) {
            spinners.forEach {
                it.isEnabled = true
                it.setOnTouchListener(null)
                it.alpha = 1f
            }
        } else {
            val toastMessage = "First set images"
            val blockTouchListener = View.OnTouchListener { _, _ ->
                Toast.makeText(requireContext(), toastMessage, Toast.LENGTH_SHORT).show()
                true
            }

            spinners.forEach {
                it.isEnabled = false
                it.alpha = 0.5f
                it.setOnTouchListener(blockTouchListener)
            }
        }
    }

    override fun allObserver() {
        observeDivisions()
        observeDistricts()
        observeSubDistricts()
        observeAreas()
        createStoreObserver()
        updateStoreObserver()
        currentUserObserver()
    }

    private fun currentUserObserver() {
        currentUserViewModel.profileState.collectInLifecycle(viewLifecycleOwner) { profileState ->
            if (profileState.loading) return@collectInLifecycle
            profileState.data?.let { user ->
                currentUser = user.id
            }
        }
    }

    fun allButtonClickListener() {
        binding.btnRefreshGps.setOnClickListener {
            if (areLocationPermissionsGranted()) {
                getCurrentLocation(forceFresh = true)
            } else {
                permissionRequest.launch(permissionList)
            }
        }

        binding.btnCreateCustomer.setOnClickListener {
            binding.apply {
                val name = etUserName.extract().trim()
                val phone = etPhoneNumber.extract().trim()
                val storeName = etStoreName.extract().trim().uppercase()
                val storeAddress = etStoreAddress.extract().trim()

                if (name.isEmpty()) {
                    etUserName.error = "Owner name is required"
                    return@setOnClickListener
                }
                if (phone.isEmpty()) {
                    etPhoneNumber.error = "Phone number is required"
                    return@setOnClickListener
                }
                if (storeName.isEmpty()) {
                    etStoreName.error = "Store name is required"
                    return@setOnClickListener
                }
                if (storeAddress.isEmpty()) {
                    etStoreAddress.error = "Store address is required"
                    return@setOnClickListener
                }

                val subDisPos = spinnerSubdistrict.selectedItemPosition - 1
                val areaPos = spinnerArea.selectedItemPosition - 1
                if (subDisPos !in currentSubdistricts.indices || areaPos !in currentAreaList.indices) {
                    Toast.makeText(
                        requireContext(),
                        "Please select Division, District, Subdistrict, and Area",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                val subDistrictIdToSend = currentSubdistricts[subDisPos].subDisNo
                val areaIdToSend = currentAreaList[areaPos].areaNo

                val storeImageFile = storeImageUri?.let { uriToFile(it, requireContext()) }
                val storeOwnerImageFile = storeOwnerImageUri?.let { uriToFile(it, requireContext()) }

                if (isEditMode) {
                    val store = editingStore ?: return@setOnClickListener
                    storeOwnerViewModel.updateStore(
                        storeId = store.id,
                        storeName = storeName,
                        storeOwnerName = name,
                        phone = phone,
                        address = storeAddress,
                        areaNo = areaIdToSend.toString(),
                        subDisNo = subDistrictIdToSend.toString(),
                        coordinate1 = currentLatitude?.toString(),
                        coordinate2 = currentLongitude?.toString(),
                        avatarFile = storeOwnerImageFile,
                        storePictureFile = storeImageFile
                    )
                    return@setOnClickListener
                }

                if (storeImageFile == null || storeOwnerImageFile == null) {
                    Toast.makeText(requireContext(), "Please select images", Toast.LENGTH_SHORT)
                        .show()
                    return@setOnClickListener
                }

                if (!::currentUser.isInitialized || currentUser.isBlank()) {
                    Toast.makeText(
                        requireContext(),
                        "Loading user profile, please try again",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }

                val bearerToken = "Bearer ${tokenManager.getAccessToken()}"
                Log.d("TAG", "areaIdToSend: $areaIdToSend")
                Log.d("TAG", "subDistrictIdToSend: $subDistrictIdToSend")
                createStoreViewModel.createStore(
                    currentUser,
                    storeName,
                    storeImageFile,
                    currentLatitude.toString(),
                    currentLongitude.toString(),
                    areaIdToSend.toString(),
                    storeAddress,
                    name,
                    phone,
                    storeOwnerImageFile,
                    subDistrictIdToSend.toString(),
                    bearerToken
                )
            }
        }

        binding.btnUploadImageStoreOwner.setOnClickListener {
            currentImageType = ImageType.STORE_OWNER
            if (areAllPermissionGranted(permissionList)) {
                launchImagePicker()
            } else {
                permissionRequest.launch(permissionList)
            }
        }

        binding.btnUploadImageStore.setOnClickListener {
            currentImageType = ImageType.STORE
            if (areAllPermissionGranted(permissionList)) {
                launchImagePicker()
            } else {
                permissionRequest.launch(permissionList)
            }
        }
    }

    private fun createStoreObserver() {
        createStoreViewModel.createStoreState.collectInLifecycle(viewLifecycleOwner) { createStoreState ->
            if (createStoreState.loading) {
                loading.show()
                return@collectInLifecycle
            }
            createStoreState.error?.let { err ->
                loading.dismiss()
                Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
            }

            createStoreState.data?.let {
                loading.dismiss()
                Toast.makeText(requireContext(), "Store Created Successfully", Toast.LENGTH_SHORT)
                    .show()
                findNavController().navigate(R.id.action_addCustomerFragment_to_homeFragment)
            }
        }
    }

    private fun updateStoreObserver() {
        storeOwnerViewModel.updateStoreState.collectInLifecycle(viewLifecycleOwner) { state ->
            if (state.loading) {
                loading.show()
                return@collectInLifecycle
            }
            state.error?.let { err ->
                loading.dismiss()
                Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
                storeOwnerViewModel.resetUpdateState()
            }
            state.successMessage?.let { msg ->
                loading.dismiss()
                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                storeOwnerViewModel.resetUpdateState()
                findNavController().previousBackStackEntry
                    ?.savedStateHandle
                    ?.set("store_updated", true)
                findNavController().popBackStack()
            }
        }
    }

    private fun observeDivisions() {
        divisionViewModel.divisionState.collectInLifecycle(viewLifecycleOwner) { response ->
            if (response.loading) return@collectInLifecycle

            val list = if (!response.data.isNullOrEmpty()) {
                response.data
            } else if (response.error != null) {
                divisions
            } else {
                return@collectInLifecycle
            }

            currentDivisions = list
            setupDivisionSpinner(currentDivisions)
        }
    }

    private fun setupDivisionSpinner(list: List<Divisions>) {
        val divisionNames = listOf("Select Division") + list.map { it.divisionName }
        binding.spinnerDivision.adapter =
            CustomSpinnerAdapter(requireContext(), divisionNames, setOf("Select Division"))

        binding.spinnerDivision.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>, view: View?, position: Int, id: Long
                ) {
                    if (position == 0) {
                        resetSpinner(binding.spinnerDistrict, "Select District")
                        resetSpinner(binding.spinnerSubdistrict, "Select Subdistrict")
                        resetSpinner(binding.spinnerArea, "Select Area")
                        return
                    }

                    val divisionId = currentDivisions[position - 1].divisionId
                    selectedDivisionId = divisionId

                    resetSpinner(binding.spinnerDistrict, "Select District")
                    resetSpinner(binding.spinnerSubdistrict, "Select Subdistrict")
                    resetSpinner(binding.spinnerArea, "Select Area")

                    disableSpinner(binding.spinnerDistrict)
                    disableSpinner(binding.spinnerSubdistrict)
                    disableSpinner(binding.spinnerArea)

                    districtViewModel.getDistrict(divisionId)
                }

                override fun onNothingSelected(parent: AdapterView<*>) {}
            }

        if (list.isNotEmpty()) {
            val targetIdx = pendingDivisionId?.let { targetId ->
                list.indexOfFirst { it.divisionId == targetId }.takeIf { it >= 0 }
            } ?: 0
            pendingDivisionId = null
            binding.spinnerDivision.setSelection(targetIdx + 1)
        }
    }

    private fun observeDistricts() {
        districtViewModel.districtState.collectInLifecycle(viewLifecycleOwner) {
            if (it.loading) return@collectInLifecycle
            it.data?.let { list ->
                currentDistricts = list
                val names = listOf("Select District") + list.map { d -> d.disName }
                binding.spinnerDistrict.adapter =
                    CustomSpinnerAdapter(requireContext(), names, setOf("Select District"))

                if (isEditMode || (hasStoreUri && hasStoreOwnerUri)) {
                    enableSpinner(binding.spinnerDistrict)
                }

                binding.spinnerDistrict.onItemSelectedListener =
                    object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(
                            parent: AdapterView<*>, view: View?, position: Int, id: Long
                        ) {
                            if (position == 0) {
                                resetSpinner(binding.spinnerSubdistrict, "Select Subdistrict")
                                resetSpinner(binding.spinnerArea, "Select Area")
                                return
                            }

                            val districtId = currentDistricts[position - 1].disNo
                            selectedDistrictId = districtId

                            resetSpinner(binding.spinnerSubdistrict, "Select Subdistrict")
                            resetSpinner(binding.spinnerArea, "Select Area")

                            disableSpinner(binding.spinnerSubdistrict)
                            disableSpinner(binding.spinnerArea)

                            subDistrictViewModel.getSubDistrict(districtId)
                        }

                        override fun onNothingSelected(parent: AdapterView<*>) {}
                    }

                if (list.isNotEmpty()) {
                    val targetIdx = pendingDistrictId?.let { targetId ->
                        list.indexOfFirst { d -> d.disNo == targetId }.takeIf { idx -> idx >= 0 }
                    } ?: 0
                    pendingDistrictId = null
                    binding.spinnerDistrict.setSelection(targetIdx + 1)
                }
            }
        }
    }

    private fun observeSubDistricts() {
        subDistrictViewModel.subDistrictState.collectInLifecycle(viewLifecycleOwner) {
            if (it.loading) return@collectInLifecycle
            it.data?.let { list ->
                currentSubdistricts = list
                val names = listOf("Select Subdistrict") + list.map { s -> s.subDisName }
                binding.spinnerSubdistrict.adapter =
                    CustomSpinnerAdapter(requireContext(), names, setOf("Select Subdistrict"))

                if (isEditMode || (hasStoreUri && hasStoreOwnerUri)) {
                    enableSpinner(binding.spinnerSubdistrict)
                }

                binding.spinnerSubdistrict.onItemSelectedListener =
                    object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(
                            parent: AdapterView<*>, view: View?, position: Int, id: Long
                        ) {
                            if (position == 0) {
                                resetSpinner(binding.spinnerArea, "Select Area")
                                return
                            }

                            val subdistrictId = currentSubdistricts[position - 1].subDisNo
                            selectedSubDistrictId = subdistrictId

                            resetSpinner(binding.spinnerArea, "Select Area")
                            disableSpinner(binding.spinnerArea)

                            areaViewModel.getArea(subdistrictId)
                        }

                        override fun onNothingSelected(parent: AdapterView<*>) {}
                    }

                if (list.isNotEmpty()) {
                    val targetIdx = pendingSubDistrictId?.let { targetId ->
                        list.indexOfFirst { s -> s.subDisNo == targetId }.takeIf { idx -> idx >= 0 }
                    } ?: 0
                    pendingSubDistrictId = null
                    binding.spinnerSubdistrict.setSelection(targetIdx + 1)
                }
            }
        }
    }

    private fun observeAreas() {
        areaViewModel.areaState.collectInLifecycle(viewLifecycleOwner) {
            if (it.loading) return@collectInLifecycle
            it.data?.let { list ->
                currentAreaList = list
                val names = listOf("Select Area") + list.map { a -> a.areaName }
                binding.spinnerArea.adapter =
                    CustomSpinnerAdapter(requireContext(), names, setOf("Select Area"))

                if (isEditMode || (hasStoreUri && hasStoreOwnerUri)) {
                    enableSpinner(binding.spinnerArea)
                }

                binding.spinnerArea.onItemSelectedListener =
                    object : AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(
                            parent: AdapterView<*>, view: View?, position: Int, id: Long
                        ) {
                            if (position > 0) {
                                selectedAreaId = list[position - 1].areaNo
                            }
                        }

                        override fun onNothingSelected(parent: AdapterView<*>) {}
                    }

                if (list.isNotEmpty()) {
                    val targetIdx = pendingAreaNo?.let { targetId ->
                        list.indexOfFirst { a -> a.areaNo == targetId }.takeIf { idx -> idx >= 0 }
                    } ?: 0
                    pendingAreaNo = null
                    binding.spinnerArea.setSelection(targetIdx + 1)
                }
            }
        }
    }

    private fun resetSpinner(spinner: Spinner, defaultText: String) {
        val adapter = CustomSpinnerAdapter(
            requireContext(), listOf(defaultText), setOf(defaultText)
        )
        spinner.adapter = adapter
    }

    private fun disableSpinner(spinner: Spinner) {
        spinner.isEnabled = false
        spinner.alpha = 0.5f
    }

    private fun enableSpinner(spinner: Spinner) {
        spinner.isEnabled = true
        spinner.alpha = 1f
    }

    private fun areLocationPermissionsGranted(): Boolean {
        return ActivityCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ActivityCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun showOpenSettingsDialog() {
        AlertDialog.Builder(requireContext()).setTitle("Permissions required")
            .setMessage("To create or update a store, you need to grant all permissions. Please open app settings to enable them.")
            .setPositiveButton("Open Settings") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                val uri = Uri.fromParts("package", requireContext().packageName, null)
                intent.data = uri
                startActivity(intent)
            }.setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }.show()
    }

    @SuppressLint("MissingPermission")
    private fun getCurrentLocation(forceFresh: Boolean) {
        if (!areLocationPermissionsGranted()) return

        if (forceFresh) {
            binding.btnRefreshGps.isEnabled = false
            binding.btnRefreshGps.text = "Fetching..."
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    if (!isAdded) return@addOnSuccessListener
                    binding.btnRefreshGps.isEnabled = true
                    binding.btnRefreshGps.text = "Refresh GPS"
                    if (location != null) {
                        currentLatitude = location.latitude
                        currentLongitude = location.longitude
                        renderGpsCoordinates()
                        Toast.makeText(requireContext(), "GPS coordinates updated", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(requireContext(), "Unable to fetch GPS location", Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener {
                    if (!isAdded) return@addOnFailureListener
                    binding.btnRefreshGps.isEnabled = true
                    binding.btnRefreshGps.text = "Refresh GPS"
                    Toast.makeText(requireContext(), "Failed to get location", Toast.LENGTH_SHORT).show()
                }
        } else {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (!isAdded) return@addOnSuccessListener
                if (location != null) {
                    currentLatitude = location.latitude
                    currentLongitude = location.longitude
                    renderGpsCoordinates()
                }
            }
        }
    }

    private val startForProfileImageResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult ->
            val resultCode = result.resultCode
            val data = result.data

            if (resultCode == Activity.RESULT_OK) {
                val fileUri = data?.data ?: return@registerForActivityResult
                when (currentImageType) {
                    ImageType.STORE_OWNER -> {
                        storeOwnerImageUri = fileUri
                        hasStoreOwnerUri = true
                        toggleSpinners()
                        binding.ivStoreOwner.setImageURI(fileUri)
                    }

                    ImageType.STORE -> {
                        storeImageUri = fileUri
                        hasStoreUri = true
                        toggleSpinners()
                        binding.ivUserStore.setImageURI(fileUri)
                    }

                    null -> {}
                }
            } else if (resultCode == ImagePicker.RESULT_ERROR) {
                Toast.makeText(
                    requireContext(), ImagePicker.getError(data), Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(requireContext(), "Task Cancelled", Toast.LENGTH_SHORT).show()
            }
        }

    fun uriToFile(uri: Uri, context: Context): File {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream")
        val tempFile = File.createTempFile("temp_image", ".jpg", context.cacheDir)
        tempFile.outputStream().use { outputStream ->
            inputStream.copyTo(outputStream)
        }
        return tempFile
    }

    private fun launchImagePicker() {
        val builder = ImagePicker.with(this)
            .cropSquare()
            .compress(1024)
            .maxResultSize(512, 512)
        if (!isEditMode) {
            builder.cameraOnly()
        }
        builder.createIntent { intent -> startForProfileImageResult.launch(intent) }
    }

    companion object {
        private val permissionList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }
}
