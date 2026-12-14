package com.zenspace.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.zenspace.focus.data.local.entity.QuoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuoteDao {
    @Query("SELECT * FROM quotes ORDER BY is_builtin DESC, created_at_ms DESC")
    fun observeAllQuotes(): Flow<List<QuoteEntity>>

    @Query("SELECT * FROM quotes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QuoteEntity?

    @Query("SELECT COUNT(*) FROM quotes")
    suspend fun countQuotes(): Int

    @Insert
    suspend fun insert(quote: QuoteEntity): Long

    @Insert
    suspend fun insertAll(quotes: List<QuoteEntity>)

    @Query("UPDATE quotes SET content = :content WHERE id = :id AND is_builtin = 0")
    suspend fun updateCustomQuote(id: Long, content: String)

    @Query("DELETE FROM quotes WHERE id = :id AND is_builtin = 0")
    suspend fun deleteCustomQuote(id: Long)
}
