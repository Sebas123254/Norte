package com.sierracode.norte.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "goal_movements",
    indices = [Index("goalId")]
)
data class GoalMovement(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val goalId: String,
    val amountCents: Long,
    val description: String?,
    val timestamp: Long = System.currentTimeMillis()
)
