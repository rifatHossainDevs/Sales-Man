package com.wevx.dealershipmanagement.domain.use_case.auth_usecase

import com.wevx.dealershipmanagement.core.common.Resource
import com.wevx.dealershipmanagement.data.dto.authDto.registrationDto.RequestRegistrationDto
import com.wevx.dealershipmanagement.data.dto.authDto.registrationDto.toRegistrationModel
import com.wevx.dealershipmanagement.domain.models.RegistrationModel
import com.wevx.dealershipmanagement.domain.repository.auth.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

class RegistrationUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    operator fun invoke(requestRegistration: RequestRegistrationDto): Flow<Resource<RegistrationModel>> = flow {
        try {
            emit(Resource.Loading())
            val enteredCode = requestRegistration.companyId.orEmpty().trim().uppercase()
            val resolvedCompanyId = resolveCompanyIdFromCode(enteredCode)
            if (resolvedCompanyId == null) {
                emit(Resource.Error("Invalid Company ID ($enteredCode). Please check with your company admin."))
                return@flow
            }

            val payload = requestRegistration.copy(companyId = resolvedCompanyId)
            val response = authRepository.registration(payload)

            if (response.isSuccessful) {
                val data = response.body()?.data?.toRegistrationModel()
                if (data != null) {
                    emit(Resource.Success(data))
                } else {
                    emit(Resource.Error("Registration failed: No data received"))
                }
            } else {
                val errorMsg = try {
                    val raw = response.errorBody()?.string()
                    if (!raw.isNullOrBlank()) {
                        val jsonMsg = try {
                            JSONObject(raw).optString("message").ifBlank { null }
                        } catch (_: Exception) {
                            null
                        }
                        jsonMsg ?: Regex("Error:\\s*([^<\\n\\r]+)").find(raw)?.groupValues?.getOrNull(1)?.trim()
                    } else null
                } catch (_: Exception) {
                    null
                } ?: response.message().ifBlank { "Registration failed" }
                emit(Resource.Error(errorMsg))
            }
        } catch (e: Exception) {
            emit(Resource.Error("An error occurred: ${e.localizedMessage}"))
        }
    }

    private suspend fun resolveCompanyIdFromCode(input: String): String? {
        if (input.isBlank()) return null
        // If already a 24-hex ObjectId, pass through
        if (input.matches(Regex("^[0-9A-FA-f]{24}$"))) {
            return input.lowercase()
        }
        try {
            val companiesRes = authRepository.getAllCompanies()
            if (companiesRes.isSuccessful) {
                val companies = companiesRes.body()?.data.orEmpty()
                for (comp in companies) {
                    val cid = comp.id.orEmpty()
                    if (cid.isBlank()) continue
                    val apiCode = comp.companyCode?.trim()?.uppercase().orEmpty()
                    val computedCode = generateDlrCode(cid, comp.createdAt)
                    if (apiCode == input || computedCode == input) {
                        return cid
                    }
                }
                return null
            }
        } catch (_: Exception) {
        }
        return input
    }

    companion object {
        fun generateDlrCode(idStr: String, createdAtRaw: String?): String {
            val ts = parseIsoMillis(createdAtRaw) ?: 1794355200000L
            val input = "$idStr:$ts"
            var hash = 2166136261L
            for (ch in input) {
                hash = (hash xor ch.code.toLong()) and 0xFFFFFFFFL
                val low = hash and 0xFFFFL
                val high = (hash shr 16) and 0xFFFFL
                hash = ((low * 16777619L) + (((high * 16777619L) and 0xFFFFL) shl 16)) and 0xFFFFFFFFL
            }
            val sixDigits = 100000L + (hash % 900000L)
            return "DLR$sixDigits"
        }

        private fun parseIsoMillis(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
            for (pattern in patterns) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                    val d = sdf.parse(raw)
                    if (d != null) return d.time
                } catch (_: Exception) {
                }
            }
            return null
        }
    }
}
