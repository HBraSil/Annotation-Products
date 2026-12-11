package com.example.anotafacil.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.PurchasesResponseListener
import com.android.billingclient.api.queryPurchasesAsync
import com.example.anotafacil.data.firestore.FirestoreSchema
import com.example.anotafacil.domain.datastore.UserDataStore
import com.example.anotafacil.domain.response.BillingManagerResponse
import com.example.anotafacil.domain.response.SubscriptionRestoreResponse
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


@Singleton
class BillingManager @Inject constructor(
    @ApplicationContext context: Context,
    private val userDataStore: UserDataStore,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val firebaseFunctions: FirebaseFunctions
) {

    private val observeCurrentUserUid: Flow<String?> =
        callbackFlow {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                trySend(firebaseAuth.currentUser?.uid)
            }

            auth.addAuthStateListener(listener)

            awaitClose { auth.removeAuthStateListener(listener) }
        }.distinctUntilChanged()


    private val _purchaseUpdates = MutableSharedFlow<List<Purchase>>(extraBufferCapacity = 1)
    val purchaseUpdates = _purchaseUpdates.asSharedFlow()

    private val billingScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate
    )


    private val verificationMutex = Mutex()
    private val restorationMutex = Mutex()
    private val connectionMutex = Mutex()


    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentSubscriptionState(): Flow<BillingManagerResponse> {
        return observeCurrentUserUid.flatMapLatest { uid ->
            if (uid == null) return@flatMapLatest flowOf(BillingManagerResponse.Disconnected)

            firestore
                .collection(FirestoreSchema.Collections.SUBSCRIPTION_ENTITLEMENTS)
                .document(uid)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    Log.d(
                        "PremiumDebug",
                        "Firestore: " +
                                "fromCache=${snapshot.metadata.isFromCache} | " +
                                "exists=${snapshot.exists()} | " +
                                "hasPremium=${snapshot.getBoolean(FirestoreSchema.SubscriptionFields.HAS_OWNER_ACCESS)}"
                    )
                    if (snapshot.metadata.isFromCache) {
                        return@map BillingManagerResponse.Unknown
                    }
                    if (!snapshot.exists()) return@map BillingManagerResponse.NoDocument

                    when (snapshot.getBoolean(FirestoreSchema.SubscriptionFields.HAS_OWNER_ACCESS)) {
                        true -> BillingManagerResponse.HasPremium(uid)
                        false -> BillingManagerResponse.NoPremium(uid)

                        null -> BillingManagerResponse.Error("O documento não possui o campo hasPremium.")
                    }
                }
                .onStart {
                    emit(BillingManagerResponse.Unknown)
                }
                .catch {
                    Log.e(
                        "PremiumDebug",
                        "Erro ao observar estado da assinatura",
                        it
                    )
                    emit(
                        BillingManagerResponse.Error(it.message)
                    )
                }
        }
    }



    /** O purchasesUpdatedListener armazena um listener da biblioteca Google Play Billing,
     * responsável por receber notificações sobre o resultado de uma compra
     * ou mudanças relevantes no estado dela.
     *
     * * *billingResult*: informa o resultado da operação, como sucesso, cancelamento ou erro.
     * * *purchases*: contém os objetos Purchase relacionados à operação, incluindo informações como purchaseToken e purchaseState.*/
    private val purchasesUpdatedListener =
        PurchasesUpdatedListener { billingResult, purchases ->

            Log.d(
                "BillingTest",
                "Listener chamado: ${billingResult.responseCode}"
            )

            when (billingResult.responseCode) {

                BillingClient.BillingResponseCode.OK -> {

                    val receivedPurchases = purchases.orEmpty()
                    val expectedUid = auth.currentUser?.uid

                    if (expectedUid != null) {

                        billingScope.launch {

                            receivedPurchases.forEach { purchase ->

                                try {
                                    processPurchase(
                                        purchase = purchase,
                                        expectedUid = expectedUid
                                    )

                                } catch (e: CancellationException) {
                                    throw e

                                } catch (e: Exception) {
                                    Log.e(
                                        "BillingTest",
                                        "Falha ao processar compra recebida pelo listener.",
                                        e
                                    )
                                }
                            }
                        }

                    } else {
                        Log.w(
                            "BillingTest",
                            "Compra recebida sem usuário autenticado."
                        )
                    }

                    _purchaseUpdates.tryEmit(receivedPurchases)
                }

                BillingClient.BillingResponseCode.USER_CANCELED -> {

                    val uid = auth.currentUser?.uid

                    Log.d(
                        "BillingTest",
                        "Usuário cancelou a compra. UID: $uid"
                    )

                    if (uid != null) {
                        billingScope.launch {
                            userDataStore.clearPurchaseVerificationPending(uid)

                            Log.d(
                                "BillingTest",
                                "Pendência removida do DataStore."
                            )
                        }
                    }
                }

                else -> {
                    Log.w(
                        "BillingTest",
                        "Resposta do Google Play: " +
                                "${billingResult.responseCode} | " +
                                billingResult.debugMessage
                    )
                }
            }
        }


    /**
     * Configuração do BillingClient
     * */
    private val billingClient = BillingClient.newBuilder(context)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams
                .newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()



    /**
     * Conecta ao BillingClient
     *
     * Garante que o BillingClient consiga estabelecer uma conexão com o serviço de faturamento
     * do Google Play e informar se essa conexão foi estabelecida com sucesso.
     * */
    suspend fun connect(): Boolean {

        return connectionMutex.withLock {

            // Outra operação pode ter conectado enquanto
            // esta coroutine aguardava o Mutex.
            if (billingClient.isReady) return@withLock true

            suspendCancellableCoroutine { continuation ->

                billingClient.startConnection(
                    object : BillingClientStateListener {

                        override fun onBillingSetupFinished(
                            billingResult: BillingResult
                        ) {
                            if (continuation.isActive) {
                                continuation.resume(
                                    billingResult.responseCode ==
                                            BillingClient.BillingResponseCode.OK
                                )
                            }
                        }

                        override fun onBillingServiceDisconnected() {
                            // A reconexão automática está habilitada.
                        }
                    }
                )
            }
        }
    }


    /**
     * Busca por produtos, especificamente, de tipo SUBS (BillingClient.ProductType.SUBS) criados no Play Console
     * */
    suspend fun querySubscriptionProduct(productId: String): ProductDetails? {

        if (!connect()) {
            return null
        }

        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(productId)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        return suspendCancellableCoroutine { continuation ->

            billingClient.queryProductDetailsAsync(params) {billingResult, queryResult ->

                if (continuation.isActive) {
                    val productDetails =
                        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK)
                            queryResult.productDetailsList.firstOrNull()
                        else
                            null

                    continuation.resume(productDetails)
                }
            }
        }
    }



    suspend fun launchSubscriptionPurchase(
        activity: Activity,
        productDetails: ProductDetails,
        offerToken: String
    ): BillingResult? {

        val uid = auth.currentUser?.uid ?: return null

        // 1. Preparar a associação da conta no backend.
        val callableResult = FirebaseFunctions
            .getInstance("southamerica-east1")
            .getHttpsCallable("prepareSubscriptionAccount")
            .call()
            .await()

        // 2. Obter o identificador devolvido pela Cloud Function.
        val response = callableResult.data as? Map<*, *>

        val obfuscatedAccountId =
            response?.get("obfuscatedAccountId") as? String
                ?: throw IllegalStateException(
                    "O identificador da conta não foi retornado."
                )

        // Verificar se a conta Firebase continua sendo a mesma.
        if (auth.currentUser?.uid != uid) return null

        // 3. Preparar os dados do produto.
        val productParams = BillingFlowParams.ProductDetailsParams
            .newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offerToken)
            .build()

        // 4. Criar os parâmetros da compra.
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId)
            .build()

        // 5. Registrar a tentativa antes de abrir o Google Play.
        userDataStore.markPurchaseVerificationPending(uid)

        val result = billingClient.launchBillingFlow(
            activity,
            params
        )

        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            userDataStore.clearPurchaseVerificationPending(uid)
        }

        return result
    }


    /**
     * Consulta o Google Play para recuperar
     * compras de assinaturas que o usuário ainda possui.
     * */
    suspend fun queryActiveSubscriptions(): List<Purchase> {

        if (!connect()) {
            throw IllegalStateException(
                "Não foi possível conectar ao Google Play."
            )
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        Log.d("BillingTest", "Consultando assinaturas no Google Play.")

        return suspendCancellableCoroutine { continuation ->

            billingClient.queryPurchasesAsync(
                params,
                PurchasesResponseListener { billingResult, purchases ->

                    Log.d(
                        "BillingTest",
                        """
                    Resultado da consulta:
                    responseCode: ${billingResult.responseCode}
                    mensagem: ${billingResult.debugMessage}
                    quantidade de compras: ${purchases.size}
                    """.trimIndent()
                    )

                    if (continuation.isActive) {

                        if (
                            billingResult.responseCode ==
                            BillingClient.BillingResponseCode.OK
                        ) {

                            purchases.forEachIndexed { index, purchase ->
                                Log.d(
                                    "BillingTest",
                                    """
                                Compra $index:
                                produtos: ${purchase.products}
                                estado: ${purchase.purchaseState}
                                """.trimIndent()
                                )
                            }

                            continuation.resume(purchases)

                        } else {
                            continuation.resumeWithException(
                                IllegalStateException(
                                    "Erro ao consultar assinaturas: " +
                                            billingResult.debugMessage
                                )
                            )
                        }
                    }
                }
            )
        }
    }



    private suspend fun processPurchase(purchase: Purchase, expectedUid: String): Boolean {

        Log.d("BillingTest", "1 - processPurchase foi chamada")

        if ("premium" !in purchase.products) {
            Log.d("BillingTest", "2 - Produto premium não encontrado")
            return false
        }

        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            Log.d("BillingTest", "3 - Compra ainda não está PURCHASED")
            return false
        }

        return verificationMutex.withLock {

            Log.d("BillingTest", "4 - Entrou no verificationMutex")

            check(auth.currentUser?.uid == expectedUid) {
                "A conta Firebase mudou durante a verificação."
            }

            val accountId = purchase.accountIdentifiers?.obfuscatedAccountId

            if (accountId != obfuscateAccountId(expectedUid)) {
                Log.w("BillingTest", "5 - Conta da compra não corresponde ao usuário")
                return@withLock false
            }

            Log.d("BillingTest", "6 - Todas as verificações passaram")



            firebaseFunctions
                .getHttpsCallable("verifySubscription")
                .call(
                    mapOf(
                        "purchaseToken" to purchase.purchaseToken
                    )
                )
                .await()

            Log.d(
                "BillingTest",
                "Backend respondeu à solicitação de verificação."
            )

            true
        }
    }


    suspend fun restoreSubscriptionPurchases(): SubscriptionRestoreResponse {
        if (!restorationMutex.tryLock()) {
            return SubscriptionRestoreResponse.AlreadyRunning
        }

        try {
            val uid = auth.currentUser?.uid
                ?: return SubscriptionRestoreResponse.NotAuthenticated

            val purchases = queryActiveSubscriptions()

            Log.d("BillingTest", "Lista de compras vazia: ${purchases.isEmpty()}")

            var verificationSubmitted = false
            var hasPendingPurchase = false

            for (purchase in purchases) {

                Log.d("BillingTest", "Todas as compras encontradas: ${purchase.products}")

                check(auth.currentUser?.uid == uid) {
                    "A conta Firebase mudou durante a recuperação."
                }

                if ("premium" !in purchase.products) continue

                val accountId =
                    purchase.accountIdentifiers?.obfuscatedAccountId

                if (accountId != obfuscateAccountId(uid)) {
                    Log.w(
                        "BillingTest",
                        "Compra não pertence à conta atual."
                    )
                    continue
                }

                when (purchase.purchaseState) {

                    Purchase.PurchaseState.PENDING -> {
                        Log.d(
                            "BillingTest",
                            "Compra pendente."
                        )

                        hasPendingPurchase = true
                    }

                    Purchase.PurchaseState.PURCHASED -> {
                        Log.d(
                            "BillingTest",
                            "Enviando compra para verificação."
                        )

                        val submitted = processPurchase(
                            purchase = purchase,
                            expectedUid = uid
                        )

                        if (submitted) {
                            verificationSubmitted = true
                        }
                    }

                    else -> Unit
                }
            }

            return when {
                verificationSubmitted ->
                    SubscriptionRestoreResponse.VerificationSubmitted

                hasPendingPurchase ->
                    SubscriptionRestoreResponse.PurchasePending

                else ->
                    SubscriptionRestoreResponse.NoEligiblePurchase
            }

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {
            Log.e(
                "BillingTest",
                "Falha ao recuperar assinaturas.",
                e
            )

            return SubscriptionRestoreResponse.Failed(e)

        } finally {
            restorationMutex.unlock()
        }
    }


    suspend fun hasSubscriptionFromAnotherAccount(): Boolean? {

        val uid = auth.currentUser?.uid ?: return null

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val result = billingClient.queryPurchasesAsync(params)

        if (
            result.billingResult.responseCode !=
            BillingClient.BillingResponseCode.OK
        ) {
            return null
        }

        val currentAccountId = obfuscateAccountId(uid)

        return result.purchasesList.any { purchase ->

            val purchaseAccountId = purchase.accountIdentifiers?.obfuscatedAccountId

            "premium" in purchase.products &&
                purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                purchaseAccountId != null &&
                purchaseAccountId != currentAccountId
        }
    }



    private fun obfuscateAccountId(uid: String): String {
        val bytes = MessageDigest
            .getInstance("SHA-256")
            .digest(uid.toByteArray(Charsets.UTF_8))

        return bytes.joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }
}
