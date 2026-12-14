package com.sierracode.norte.data.local

import androidx.room.TypeConverter
import com.sierracode.norte.data.local.entity.*
import com.sierracode.norte.data.settings.SalaryFrequency

class Converters {
    @TypeConverter fun stringListToString(value: List<String>): String = value.joinToString("\n")
    @TypeConverter fun stringToStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split('\n')

    @TypeConverter fun docTypeToString(v: DocumentType): String = v.name
    @TypeConverter fun stringToDocType(v: String): DocumentType = DocumentType.valueOf(v)

    @TypeConverter fun docStatusToString(v: DocumentStatus): String = v.name
    @TypeConverter fun stringToDocStatus(v: String): DocumentStatus = DocumentStatus.valueOf(v)

    @TypeConverter fun txTypeToString(v: TransactionType): String = v.name
    @TypeConverter fun stringToTxType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun expCatToString(v: ExpenseCategory): String = v.name
    @TypeConverter fun stringToExpCat(v: String): ExpenseCategory = ExpenseCategory.valueOf(v)

    @TypeConverter fun goalStatusToString(v: GoalStatus): String = v.name
    @TypeConverter fun stringToGoalStatus(v: String): GoalStatus = GoalStatus.valueOf(v)

    @TypeConverter fun goalPriorityToString(v: GoalPriority): String = v.name
    @TypeConverter fun stringToGoalPriority(v: String): GoalPriority = GoalPriority.valueOf(v)

    @TypeConverter fun debtStrategyToString(v: DebtStrategy): String = v.name
    @TypeConverter fun stringToDebtStrategy(v: String): DebtStrategy = DebtStrategy.valueOf(v)

    @TypeConverter fun debtTypeToString(v: DebtType): String = v.name
    @TypeConverter fun stringToDebtType(v: String): DebtType = DebtType.valueOf(v)

    @TypeConverter fun debtStatusToString(v: DebtStatus): String = v.name
    @TypeConverter fun stringToDebtStatus(v: String): DebtStatus = DebtStatus.valueOf(v)

    @TypeConverter
    fun fromTransactionType(t: TransactionType?): String? = t?.name

    @TypeConverter
    fun toTransactionType(s: String?): TransactionType? = s?.let { TransactionType.valueOf(it) }

    @TypeConverter
    fun fromPaymentMethod(p: PaymentMethod?): String? = p?.name

    @TypeConverter
    fun toPaymentMethod(s: String?): PaymentMethod? = s?.let { PaymentMethod.valueOf(it) }

    @TypeConverter fun incomeCategoryToString(v: IncomeCategory): String = v.name
    @TypeConverter fun stringToIncomeCategory(v: String): IncomeCategory = IncomeCategory.valueOf(v)

    @TypeConverter fun salaryFrequencyToString(v: SalaryFrequency): String = v.name
    @TypeConverter fun stringToSalaryFrequency(v: String): SalaryFrequency = SalaryFrequency.valueOf(v)
}