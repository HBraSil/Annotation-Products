package com.example.anotafacil.data.firestore


internal object FirestoreSchema {
    object Collections {
        const val USERS = "users"
        const val OWNERS = "owners"
        const val OWNER_CODES = "ownerCodes"
        const val SUBSCRIPTION_ENTITLEMENTS = "subscriptionEntitlements"
    }

    object OwnersCollections {
        const val CITIES = "cities"
        const val CUSTOMERS = "customers"
        const val PRODUCTS = "products"
        const val PURCHASES = "purchases"
        const val PAYMENTS = "payments"
    }

    object OwnerCodesFields {
        const val CODES = "codes"
        const val CREATED_AT = "createdAt"
        const val EXPIRES_AT = "expiresAt"
        const val OWNER_ID = "ownerId"
    }


    object UsersFields {
        const val OWNER_ID = "ownerId"
        const val DISCONNECTION_REASON = "disconnectionReason"
        const val EMAIL = "email"
        const val NAME = "name"
    }

    object SubscriptionFields {
        const val HAS_OWNER_ACCESS = "hasPremium"
    }

    object CommonUserFields {
        const val UID = "uid"
        const val EMAIL = "email"
        const val NAME = "name"
    }
}