package com.example.anotafacil.data.repository

import android.util.Log
import com.example.anotafacil.data.firestore.FirestoreSchema
import com.example.anotafacil.data.firestore.model.FirestoreUser
import com.example.anotafacil.data.util.NetworkChecker
import com.example.anotafacil.domain.model.OwnerCode
import com.example.anotafacil.domain.model.User
import com.example.anotafacil.domain.model.UserRole
import com.example.anotafacil.domain.repository.OwnerCodeRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.java

class OwnerCodeRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val networkChecker: NetworkChecker
) : OwnerCodeRepository {


    override suspend fun generateCode(): Result<OwnerCode> {
        if (!networkChecker.hasInternetConnection()) {
            return Result.failure(Exception("Sem conexão com a internet"))
        }

        val firebaseUserUid = auth.currentUser?.uid
            ?: return Result.failure(Exception("Usuário não autenticado"))

        val random = SecureRandom()

        repeat(5) {
            val code = random.nextInt(1_000_000)
                .toString()
                .padStart(6, '0')

            val now = System.currentTimeMillis()

            val ownerCode = OwnerCode(
                ownerId = firebaseUserUid,
                code = code,
                createdAt = now,
                expiresAt = now + 2 * 60 * 1000
            )

            try {
                firestore
                    .collection(FirestoreSchema.Collections.OWNER_CODES)
                    .document(code)
                    .set(ownerCode)
                    .await()

                return Result.success(ownerCode)

            } catch (e: CancellationException) {
                throw e

            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.UNAVAILABLE -> {
                        return Result.failure(
                            Exception("Sem conexão com o servidor. Verifique sua internet.")
                        )
                    }

                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                        // Pode ser colisão com um código existente.
                        // Tenta gerar outro código.
                        Log.w("OwnerCodeRepository", "Criação do código não permitida", e)
                    }

                    else -> return Result.failure(e)
                }

            } catch (e: Exception) {
                return Result.failure(e)
            }
        }

        return Result.failure(
            Exception("Não foi possível gerar o código de vinculação.")
        )
    }


    override suspend fun getActiveCode(): Result<OwnerCode> {
        if (!networkChecker.hasInternetConnection()) {
            return Result.failure(Exception("Sem conexão com a internet"))
        }

        return try {
            val firebaseUserUid = auth.currentUser?.uid ?: return Result.failure(Exception("Usuário não autenticado"))
            Log.d("OwnerCodeRepository", "Generating code for user: $firebaseUserUid")

            val now = System.currentTimeMillis()

            val snapshot = firestore
                .collection(FirestoreSchema.Collections.OWNER_CODES)
                .whereEqualTo(FirestoreSchema.OwnerCodesFields.OWNER_ID, firebaseUserUid)
                .whereGreaterThan(FirestoreSchema.OwnerCodesFields.EXPIRES_AT, now)
                .limit(1)
                .get()
                .await()

            val document = snapshot.documents.firstOrNull()
            val ownerCode = document?.toObject(OwnerCode::class.java) ?: return Result.failure(Exception())

            Result.success(ownerCode)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun verifyCode(code: String): Result<Boolean> {
        return try {

            val result = FirebaseFunctions
                .getInstance("southamerica-east1")
                .getHttpsCallable("linkSellerByCode")
                .call(mapOf("code" to code.trim()))
                .await()

            val response = result.data as? Map<*, *>
                ?: throw Exception("Resposta inválida do servidor")

            val linked = response["linked"] as? Boolean
                ?: throw Exception("Resposta inválida do servidor")

            Result.success(linked)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }



    override fun getSellersConnected(): Flow<Result<List<User>>> {
        val firebaseUserUid = auth.currentUser?.uid ?: return emptyFlow()

        return firestore
            .collection(FirestoreSchema.Collections.USERS)
            .whereEqualTo(FirestoreSchema.UsersFields.OWNER_ID, firebaseUserUid)
            .snapshots()
            .map { snapshot ->
                Result.success(
                    snapshot.documents.mapNotNull { document ->
                        snapshot.toObjects(User::class.java)

                        val remoteUser = document.toObject(FirestoreUser::class.java)
                            ?: throw IllegalStateException("Erro ao recuperar os dados do vendedor")

                        User(
                            uid = document.id,
                            name = remoteUser.name,
                            email = remoteUser.email,
                            ownerId = remoteUser.ownerId,
                            role = UserRole.SELLER
                        )
                    }
                )
            }
            .catch { e ->
                emit(Result.failure(e))
            }
    }


    override suspend fun disconnectOwnerFromSeller(
        sellerUid: String
    ): Result<Boolean> {
        return try {
            firestore
                .collection(FirestoreSchema.Collections.USERS)
                .document(sellerUid)
                .update(
                    mapOf(
                        FirestoreSchema.UsersFields.OWNER_ID to null,
                        FirestoreSchema.UsersFields.DISCONNECTION_REASON to "OWNER_REMOVED_SELLER"
                    )
                )
                .await()

            Result.success(true)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}