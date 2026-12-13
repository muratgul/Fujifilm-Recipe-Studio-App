package com.xt5recipe.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {

    @Query("SELECT * FROM recipes ORDER BY isFavorite DESC, updatedAt DESC")
    fun observeUserRecipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecipeEntity?

    @Upsert
    suspend fun upsert(entity: RecipeEntity)

    @Upsert
    suspend fun upsertAll(entities: List<RecipeEntity>)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE recipes SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("SELECT COUNT(*) FROM recipes")
    suspend fun count(): Int
}

@Dao
interface CameraBackupDao {

    @Query("SELECT * FROM camera_backups ORDER BY createdAt DESC")
    fun observeBackups(): Flow<List<CameraBackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backup: CameraBackupEntity)

    @Query("DELETE FROM camera_backups WHERE id = :id")
    suspend fun deleteById(id: String)
}
