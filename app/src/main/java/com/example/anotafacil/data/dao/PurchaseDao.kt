package com.example.anotafacil.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.anotafacil.data.entity.CartItemEntity
import com.example.anotafacil.data.entity.PurchaseEntity
import com.example.anotafacil.domain.model.CommissionSaleData
import com.example.anotafacil.domain.model.MonthlySalesData
import com.example.anotafacil.domain.model.PurchaseWithItemsData
import com.example.anotafacil.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.Uuid

@Dao
interface PurchaseDao {
    @Update
    suspend fun updatePurchase(purchase: PurchaseEntity): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPurchase(purchase: PurchaseEntity)

    @Transaction
    @Query("""
        SELECT * FROM purchase
        WHERE customerId = :customerId
        ORDER BY purchaseDate DESC, id DESC
        LIMIT 1
    """)
    fun getLastPurchase(customerId: Uuid?): Flow<PurchaseWithItemsData?>

    @Transaction
    @Query("""
        SELECT * FROM purchase
        WHERE customerId = :customerId
        ORDER BY purchaseDate DESC
    """)
    fun getAllPurchases(customerId: Uuid?): Flow<List<PurchaseWithItemsData>>

    @Query("""
    SELECT
        months.month,
        COALESCE((
            SELECT SUM(p.totalAmount)
            FROM purchase AS p
            LEFT JOIN customer AS c
                ON c.id = p.customerId
            WHERE strftime('%Y-%m', datetime(p.purchaseDate / 1000, 'unixepoch', 'localtime')) = months.month
              AND p.purchaseDate >= :startDate
              AND p.purchaseDate < :endDate
              AND p.ownerId = :ownerId
              AND (:cityId IS NULL OR c.cityId = :cityId)
        ), 0) AS totalSales,
        COALESCE((
            SELECT SUM(pay.amount)
            FROM payment AS pay
            LEFT JOIN customer AS c
                ON c.id = pay.customerId
            WHERE strftime('%Y-%m', datetime(pay.paymentDate / 1000, 'unixepoch', 'localtime')) = months.month
              AND pay.paymentDate >= :startDate
              AND pay.paymentDate < :endDate
              AND c.cityId IN (SELECT id FROM city WHERE ownerId = :ownerId)
              AND (:cityId IS NULL OR c.cityId = :cityId)
        ), 0) AS totalReceived,
        COALESCE((
            SELECT SUM(ci.quantity)
            FROM cart_item AS ci
            INNER JOIN purchase AS p
                ON p.id = ci.purchaseId
            LEFT JOIN customer AS c
                ON c.id = p.customerId
            WHERE strftime('%Y-%m', datetime(p.purchaseDate / 1000, 'unixepoch', 'localtime')) = months.month
              AND p.purchaseDate >= :startDate
              AND p.purchaseDate < :endDate
              AND p.ownerId = :ownerId
              AND (:cityId IS NULL OR c.cityId = :cityId)
        ), 0) AS totalProducts
    FROM (
        SELECT DISTINCT strftime('%Y-%m', datetime(p.purchaseDate / 1000, 'unixepoch', 'localtime')) AS month
        FROM purchase AS p
        LEFT JOIN customer AS c
            ON c.id = p.customerId
        WHERE p.purchaseDate >= :startDate
          AND p.purchaseDate < :endDate
          AND p.ownerId = :ownerId
          AND (:cityId IS NULL OR c.cityId = :cityId)
        UNION
        SELECT DISTINCT strftime('%Y-%m', datetime(pay.paymentDate / 1000, 'unixepoch', 'localtime')) AS month
        FROM payment AS pay
        LEFT JOIN customer AS c
            ON c.id = pay.customerId
        WHERE pay.paymentDate >= :startDate
          AND pay.paymentDate < :endDate
          AND c.cityId IN (SELECT id FROM city WHERE ownerId = :ownerId)
          AND (:cityId IS NULL OR c.cityId = :cityId)
    ) AS months
    ORDER BY months.month ASC
""")
    fun getMonthlySales(
        startDate: Long,
        endDate: Long,
        ownerId: String,
        cityId: Uuid? = null
    ): Flow<List<MonthlySalesData>>

    @Query("""
    UPDATE purchase
    SET syncStatus = :status
    WHERE id = :purchaseId
""")
    suspend fun updateSyncStatus(
        purchaseId: Uuid,
        status: SyncStatus
    ): Int

    @Transaction
    @Query("""
    SELECT * FROM purchase
    WHERE syncStatus = :status
    ORDER BY purchaseDate ASC
""")
    suspend fun getPurchasesBySyncStatus(
        status: SyncStatus
    ): List<PurchaseWithItemsData>

    @Query("""
    SELECT *
    FROM purchase
    WHERE id = :purchaseId
""")
    suspend fun getPurchaseById(
        purchaseId: Uuid
    ): PurchaseEntity?


    @Query("""
    SELECT
        p.sellerId AS sellerId,
        COALESCE(p.sellerName, 'Vendedor') AS sellerName,
        p.customerId AS customerId,
        c.name AS customerName,
        p.purchaseDate AS purchaseDate,
        COALESCE(
            (
                SELECT SUM(ci.quantity)
                FROM cart_item AS ci
                WHERE ci.purchaseId = p.id
            ), 0
        ) AS productCount

    FROM purchase AS p

    INNER JOIN customer AS c
        ON c.id = p.customerId

    WHERE p.ownerId = :ownerId
        AND p.sellerId IS NOT NULL

        AND p.purchaseDate >= :startOfDay
        AND p.purchaseDate < :startOfNextDay

        AND NOT EXISTS (
            SELECT 1
            FROM purchase AS previous
            WHERE previous.ownerId = p.ownerId
                AND previous.customerId = p.customerId
                AND (
                    previous.purchaseDate < p.purchaseDate
                    OR (
                        previous.purchaseDate = p.purchaseDate
                        AND previous.id < p.id
                    )
                )
        )

    ORDER BY p.purchaseDate ASC
""")
    fun getCommissionSales(
        ownerId: String,
        startOfDay: Long,
        startOfNextDay: Long
    ): Flow<List<CommissionSaleData>>

    @Query("DELETE FROM purchase")
    suspend fun deleteAll()


    @Query("DELETE FROM cart_item")
    suspend fun deleteAllCartItems()
}