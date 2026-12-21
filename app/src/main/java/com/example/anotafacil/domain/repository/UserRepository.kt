package com.example.anotafacil.domain.repository

import com.example.anotafacil.domain.response.HomeResponse
import com.example.anotafacil.domain.response.SellerConnectionState
import com.example.anotafacil.domain.model.User
import com.example.anotafacil.domain.model.WhichScreenToGo
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    suspend fun observeOwnerInfo(ownerUid: String? = null): Flow<HomeResponse>
    fun observeRemoteUser(): Flow<Result<User>>
    suspend fun getCurrentUser(uid: String? = null): Result<User>

    fun observeCurrentUser(): Flow<Result<User?>>

    fun loadSellerAndOwnerInfo(): Flow<HomeResponse>

    fun observeSellerConnectionWithOwner(): Flow<SellerConnectionState>

    fun getCurrentUserUid(): String?

    suspend fun becomeOwner(): Result<Boolean>

    suspend fun becomeSeller(): Result<Boolean>

    suspend fun verifyingAndDeletingOwnerFromSeller(): Result<Boolean>

    suspend fun unlinkSellerAfterSubscriptionExpiration(): Result<Boolean>

    suspend fun clearData(): Result<Boolean>

    suspend fun saveChanges(userWithNewName: User? = null, userWithNewEmail: User? = null): Result<String?>

    suspend fun removeOwnerRole(uid: String)

    suspend fun checkEmailChange(): Result<Boolean>

    suspend fun signOut(): Result<Boolean>

    suspend fun resolveInitialDestination(): Result<WhichScreenToGo>

    suspend fun clearRemoteSellerDisconnectionReason(): Result<Boolean>

    suspend fun acknowledgeSellerDisconnection()
}
