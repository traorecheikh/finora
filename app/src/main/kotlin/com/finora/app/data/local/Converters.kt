package com.finora.app.data.local

import androidx.room.TypeConverter
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name
    @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromCadence(v: Cadence): String = v.key
    @TypeConverter fun toCadence(v: String): Cadence = Cadence.from(v)

    @TypeConverter fun fromBudgetPeriod(v: BudgetPeriod): String = v.key
    @TypeConverter fun toBudgetPeriod(v: String): BudgetPeriod = BudgetPeriod.from(v)

    @TypeConverter fun fromBudgetScope(v: BudgetScope): String = v.key
    @TypeConverter fun toBudgetScope(v: String): BudgetScope = BudgetScope.from(v)

    @TypeConverter fun fromRolloverPolicy(v: RolloverPolicy): String = v.key
    @TypeConverter fun toRolloverPolicy(v: String): RolloverPolicy = RolloverPolicy.from(v)

    @TypeConverter fun fromGoalKind(v: GoalKind): String = v.name
    @TypeConverter fun toGoalKind(v: String): GoalKind = GoalKind.valueOf(v)

    @TypeConverter fun fromDebtDirection(v: DebtDirection): String = v.name
    @TypeConverter fun toDebtDirection(v: String): DebtDirection = DebtDirection.valueOf(v)

    @TypeConverter
    fun fromMap(value: Map<String, String>?): String? = value?.let { Json.encodeToString(it) }

    @TypeConverter
    fun toMap(value: String?): Map<String, String>? = value?.let { Json.decodeFromString(it) }
}
