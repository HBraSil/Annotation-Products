package com.example.anotafacil.domain.repository

import com.example.anotafacil.domain.model.Product
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

interface ProductRepository {
    suspend fun getAllProducts(): Flow<List<Product>>

    suspend fun getProductsWithDefinedPrice(): List<Product>

    suspend fun saveProductChanges(product: Product): Boolean
}