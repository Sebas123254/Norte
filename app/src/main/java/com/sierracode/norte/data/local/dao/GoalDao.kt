package com.sierracode.norte.data.local.dao

import androidx.room.*
import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalMovement
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Goal>>

    @Query("SELECT * FROM goals")
    suspend fun getAll(): List<Goal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(goals: List<Goal>)

    @Query("DELETE FROM goals")
    suspend fun deleteAll()

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getById(id: String): Goal?

    @Query("SELECT * FROM goals WHERE id = :id")
    fun observeById(id: String): Flow<Goal?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(g: Goal)

    @Delete
    suspend fun delete(g: Goal)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMovement(m: GoalMovement)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllMovements(movements: List<GoalMovement>)

    @Query("SELECT * FROM goal_movements")
    suspend fun getAllMovements(): List<GoalMovement>

    @Query("SELECT * FROM goal_movements WHERE goalId = :goalId ORDER BY timestamp DESC")
    fun observeMovements(goalId: String): Flow<List<GoalMovement>>

    @Query("SELECT * FROM goal_movements WHERE goalId = :goalId ORDER BY timestamp DESC")
    suspend fun getMovements(goalId: String): List<GoalMovement>

    @Delete
    suspend fun deleteMovement(m: GoalMovement)

    @Query("DELETE FROM goal_movements WHERE goalId = :goalId")
    suspend fun deleteMovementsByGoalId(goalId: String)

    @Query("DELETE FROM goal_movements")
    suspend fun deleteAllMovements()
}
