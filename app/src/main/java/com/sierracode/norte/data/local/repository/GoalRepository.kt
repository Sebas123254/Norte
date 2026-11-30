package com.sierracode.norte.data.local.repository

import com.sierracode.norte.data.local.AppDatabase
import com.sierracode.norte.data.local.dao.ExpenseDao
import com.sierracode.norte.data.local.dao.GoalDao
import com.sierracode.norte.data.local.entity.Expense
import com.sierracode.norte.data.local.entity.ExpenseCategory
import com.sierracode.norte.data.local.entity.Goal
import com.sierracode.norte.data.local.entity.GoalMovement
import com.sierracode.norte.data.local.entity.GoalStatus
import com.sierracode.norte.data.local.entity.PaymentMethod
import com.sierracode.norte.data.local.entity.TransactionType
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoalRepository @Inject constructor(
    private val dao: GoalDao,
    private val expenseDao: ExpenseDao,
    private val db: AppDatabase
) {
    fun observeAll(): Flow<List<Goal>> = dao.observeAll()

    fun observeById(id: String): Flow<Goal?> = dao.observeById(id)

    fun observeMovements(goalId: String): Flow<List<GoalMovement>> = dao.observeMovements(goalId)

    suspend fun getById(id: String): Goal? = dao.getById(id)

    suspend fun getMovements(goalId: String): List<GoalMovement> = dao.getMovements(goalId)

    suspend fun upsert(g: Goal) = dao.upsert(g)

    suspend fun delete(g: Goal) = dao.delete(g)

    suspend fun deleteWithMovements(goal: Goal): List<GoalMovement> {
        val movements = dao.getMovements(goal.id)
        dao.deleteMovementsByGoalId(goal.id)
        dao.delete(goal)
        return movements
    }

    suspend fun restoreGoalWithMovements(goal: Goal, movements: List<GoalMovement>) {
        dao.upsert(goal)
        movements.forEach { dao.upsertMovement(it) }
    }

    suspend fun addMovement(goalId: String, amountCents: Long, description: String? = null) = db.withTransaction {
        val goal = dao.getById(goalId) ?: return@withTransaction
        val newAmount = maxOf(0L, goal.currentAmountCents + amountCents)
        val newStatus = if ((goal.status == GoalStatus.PENDIENTE) && (newAmount > 0L)) {
            GoalStatus.EN_PROGRESO
        } else {
            goal.status
        }
        dao.upsert(goal.copy(currentAmountCents = newAmount, status = newStatus))
        dao.upsertMovement(
            GoalMovement(
                goalId = goalId,
                amountCents = amountCents,
                description = description?.takeIf { it.isNotBlank() }
                    ?: if (amountCents >= 0) "Abono de ahorro" else "Retiro de ahorro",
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateGoalAmount(goalId: String, amountCents: Long, description: String) {
        addMovement(goalId, amountCents, description)
    }

    suspend fun completeGoalWithExpense(goalId: String, baseCurrency: String = "MXN") = db.withTransaction {
        val goal = dao.getById(goalId) ?: return@withTransaction
        if (goal.status == GoalStatus.COMPLETADO) return@withTransaction
        val expenseAmount = if (goal.targetAmountCents > 0L) goal.targetAmountCents else goal.currentAmountCents
        val expense = Expense(
            amountCents = expenseAmount,
            currency = baseCurrency,
            category = ExpenseCategory.OTROS,
            customCategoryName = "Meta: ${goal.title}",
            merchant = goal.title,
            paymentMethod = PaymentMethod.EFECTIVO,
            notes = "Gasto vinculado a meta cumplida: ${goal.title}",
            dateEpochDay = LocalDate.now().toEpochDay(),
            type = TransactionType.GASTO,
            createdAt = System.currentTimeMillis()
        )
        expenseDao.upsert(expense)
        dao.upsert(
            goal.copy(
                status = GoalStatus.COMPLETADO,
                currentAmountCents = maxOf(goal.currentAmountCents, goal.targetAmountCents)
            )
        )
    }
}
