package app.subtrack.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Category as CategoryIcon
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.subtrack.R
import app.subtrack.domain.model.SpendCategory

@Composable
fun SpendCategory.label(): String = stringResource(
    when (this) {
        SpendCategory.GROCERIES -> R.string.spend_cat_groceries
        SpendCategory.CAFES -> R.string.spend_cat_cafes
        SpendCategory.TRANSPORT -> R.string.spend_cat_transport
        SpendCategory.TAXI -> R.string.spend_cat_taxi
        SpendCategory.FUEL -> R.string.spend_cat_fuel
        SpendCategory.SHOPPING -> R.string.spend_cat_shopping
        SpendCategory.MARKETPLACES -> R.string.spend_cat_marketplaces
        SpendCategory.HEALTH -> R.string.spend_cat_health
        SpendCategory.BEAUTY -> R.string.spend_cat_beauty
        SpendCategory.ENTERTAINMENT -> R.string.spend_cat_entertainment
        SpendCategory.SUBSCRIPTIONS -> R.string.spend_cat_subscriptions
        SpendCategory.MOBILE_INTERNET -> R.string.spend_cat_mobile_internet
        SpendCategory.UTILITIES -> R.string.spend_cat_utilities
        SpendCategory.TRAVEL -> R.string.spend_cat_travel
        SpendCategory.EDUCATION -> R.string.spend_cat_education
        SpendCategory.PETS -> R.string.spend_cat_pets
        SpendCategory.HOME -> R.string.spend_cat_home
        SpendCategory.GIFTS -> R.string.spend_cat_gifts
        SpendCategory.TRANSFERS -> R.string.spend_cat_transfers
        SpendCategory.CASH -> R.string.spend_cat_cash
        SpendCategory.FEES -> R.string.spend_cat_fees
        SpendCategory.OTHER -> R.string.spend_cat_other
        SpendCategory.SALARY -> R.string.spend_cat_salary
        SpendCategory.INCOME_TRANSFER -> R.string.spend_cat_income_transfer
        SpendCategory.CASHBACK -> R.string.spend_cat_cashback
        SpendCategory.REFUND -> R.string.spend_cat_refund
        SpendCategory.INCOME_OTHER -> R.string.spend_cat_income_other
    },
)

val SpendCategory.icon: ImageVector
    get() = when (this) {
        SpendCategory.GROCERIES -> Icons.Filled.ShoppingCart
        SpendCategory.CAFES -> Icons.Filled.LocalCafe
        SpendCategory.TRANSPORT -> Icons.Filled.DirectionsBus
        SpendCategory.TAXI -> Icons.Filled.LocalTaxi
        SpendCategory.FUEL -> Icons.Filled.LocalGasStation
        SpendCategory.SHOPPING -> Icons.Filled.ShoppingBag
        SpendCategory.MARKETPLACES -> Icons.Filled.Storefront
        SpendCategory.HEALTH -> Icons.Filled.LocalHospital
        SpendCategory.BEAUTY -> Icons.Filled.Spa
        SpendCategory.ENTERTAINMENT -> Icons.Filled.Theaters
        SpendCategory.SUBSCRIPTIONS -> Icons.Filled.Subscriptions
        SpendCategory.MOBILE_INTERNET -> Icons.Filled.Smartphone
        SpendCategory.UTILITIES -> Icons.Filled.Bolt
        SpendCategory.TRAVEL -> Icons.Filled.Flight
        SpendCategory.EDUCATION -> Icons.Filled.School
        SpendCategory.PETS -> Icons.Filled.Pets
        SpendCategory.HOME -> Icons.Filled.Home
        SpendCategory.GIFTS -> Icons.Filled.CardGiftcard
        SpendCategory.TRANSFERS -> Icons.Filled.SwapHoriz
        SpendCategory.CASH -> Icons.Filled.Atm
        SpendCategory.FEES -> Icons.Filled.AccountBalance
        SpendCategory.OTHER -> Icons.Filled.CategoryIcon
        SpendCategory.SALARY -> Icons.Filled.Payments
        SpendCategory.INCOME_TRANSFER -> Icons.Filled.CallReceived
        SpendCategory.CASHBACK -> Icons.Filled.Savings
        SpendCategory.REFUND -> Icons.Filled.Replay
        SpendCategory.INCOME_OTHER -> Icons.Filled.AddCircle
    }

val SpendCategory.isIncome: Boolean
    get() = when (this) {
        SpendCategory.SALARY, SpendCategory.INCOME_TRANSFER, SpendCategory.CASHBACK,
        SpendCategory.REFUND, SpendCategory.INCOME_OTHER -> true
        else -> false
    }

/** Categories offered in the expense chooser (stable order). */
val expenseCategories: List<SpendCategory> = SpendCategory.entries.filter { !it.isIncome }

/** Categories offered in the income chooser (stable order). */
val incomeCategories: List<SpendCategory> = SpendCategory.entries.filter { it.isIncome }

/** Stable color per category: first three follow the (dynamic) color scheme, the rest are fixed harmonious tones. */
@Composable
fun SpendCategory.color(): Color {
    val s = MaterialTheme.colorScheme
    val palette = remember(s.primary, s.secondary, s.tertiary) {
        listOf(
            s.primary, s.tertiary, s.secondary,
            Color(0xFF4DB6AC), Color(0xFFFFB74D), Color(0xFF7986CB), Color(0xFFE57373),
            Color(0xFF81C784), Color(0xFFBA68C8), Color(0xFF4FC3F7), Color(0xFFF06292),
            Color(0xFFA1887F), Color(0xFFDCE775), Color(0xFF90A4AE), Color(0xFFFF8A65),
            Color(0xFF9575CD), Color(0xFF4DD0E1), Color(0xFFAED581), Color(0xFFFFD54F),
            Color(0xFF7E57C2), Color(0xFF26A69A), Color(0xFF78909C), Color(0xFF66BB6A),
            Color(0xFF29B6F6), Color(0xFFFFA726), Color(0xFFEC407A), Color(0xFF8D6E63),
        )
    }
    return palette[ordinal % palette.size]
}
