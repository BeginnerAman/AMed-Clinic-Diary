package com.amed.clinic.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.amed.clinic.R

enum class AMedTab(
    val route: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    AAJ("tab_aaj", R.string.tab_aaj, R.drawable.ic_lucide_home),
    PATIENTS("tab_patients", R.string.tab_patients, R.drawable.ic_lucide_users),
    DAWA("tab_dawa", R.string.tab_dawa, R.drawable.ic_lucide_pill),
    HISAB("tab_hisab", R.string.tab_hisab, R.drawable.ic_lucide_wallet)
}
