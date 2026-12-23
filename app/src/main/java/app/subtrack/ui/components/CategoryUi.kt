package app.subtrack.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category as CategoryIcon
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.subtrack.R
import app.subtrack.domain.model.Category

@Composable
fun Category.label(): String = stringResource(
    when (this) {
        Category.VIDEO -> R.string.category_video
        Category.MUSIC -> R.string.category_music
        Category.GAMING -> R.string.category_gaming
        Category.AI -> R.string.category_ai
        Category.SOFTWARE -> R.string.category_software
        Category.CLOUD -> R.string.category_cloud
        Category.NEWS -> R.string.category_news
        Category.READING -> R.string.category_reading
        Category.FITNESS -> R.string.category_fitness
        Category.EDUCATION -> R.string.category_education
        Category.SHOPPING -> R.string.category_shopping
        Category.MOBILE -> R.string.category_mobile
        Category.VPN -> R.string.category_vpn
        Category.OTHER -> R.string.category_other
    },
)

val Category.icon: ImageVector
    get() = when (this) {
        Category.VIDEO -> Icons.Filled.Movie
        Category.MUSIC -> Icons.Filled.MusicNote
        Category.GAMING -> Icons.Filled.SportsEsports
        Category.AI -> Icons.Filled.AutoAwesome
        Category.SOFTWARE -> Icons.Filled.Apps
        Category.CLOUD -> Icons.Filled.Cloud
        Category.NEWS -> Icons.Filled.Newspaper
        Category.READING -> Icons.Filled.MenuBook
        Category.FITNESS -> Icons.Filled.FitnessCenter
        Category.EDUCATION -> Icons.Filled.School
        Category.SHOPPING -> Icons.Filled.ShoppingBag
        Category.MOBILE -> Icons.Filled.PhoneAndroid
        Category.VPN -> Icons.Filled.VpnKey
        Category.OTHER -> Icons.Filled.CategoryIcon
    }
