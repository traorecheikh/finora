package com.finora.app.data.local

import androidx.room.TypeConverter
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType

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
}
